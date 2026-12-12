package net.j40climb.mallet;

import java.util.*;
import net.j40climb.mallet.edit.*;
import net.j40climb.mallet.edit.MalletPlanner.Settings;
import net.j40climb.mallet.storage.PlayerMaterials;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BlockItem;
import static net.j40climb.mallet.edit.Plan.*;

/** A draft owns no inventory or world state. Only ordinary use can submit it to Engine. */
final class MalletService {
    private MalletService() {}

    private record Context(String dimension, Tool.Tier tier, String mode, Piece piece) {}
    private record Draft(Context context, Settings size, Direction facing, Map<Point,Cell> original) {}
    private record Evaluation(MalletPreview view, Plan plan) {}
    private static final Map<ServerPlayer,Draft> DRAFTS = new WeakHashMap<>();
    private static final Map<ServerPlayer,Rate> REQUESTS = new WeakHashMap<>();
    private static final class Rate {
        int tick = -1, count;
        boolean allow(int now) {
            if (now != tick) { tick = now; count = 0; }
            return ++count <= 4;
        }
    }

    static void reset(ServerPlayer player) {
        DRAFTS.remove(player);
        invalidate(player);
    }

    private static void invalidate(ServerPlayer player) {
        if (REQUESTS.containsKey(player)) BrushTransport.reply(player,new BrushPackets.Ghost(0,null));
    }

    static void packet(ServerPlayer player, BrushPackets.Adjust request) {
        if (request.id() <= 0 || request.steps() < -8 || request.steps() > 8
                || !(player.getMainHandItem().getItem() instanceof ToolItem item) || item.tool != Tool.MALLET
                || !REQUESTS.computeIfAbsent(player,p -> new Rate()).allow(player.tickCount)) return;
        var hit = ToolTarget.pick(player);
        if (hit == null || !hit.getBlockPos().equals(request.target()) || hit.getDirection() != request.face()) return;
        var view = preview(player,request.target(),request.face(),request.axis(),request.steps());
        BrushTransport.reply(player,new BrushPackets.Ghost(request.id(),view));
    }

    static MalletPreview preview(ServerPlayer player, BlockPos hit, Direction face, String axis, int steps) {
        try {
            return evaluate(player,hit,face,axis,steps,false).view();
        } catch (IllegalStateException | IllegalArgumentException invalid) {
            String mode = ToolItem.held(player).mode(player);
            return new MalletPreview(mode,mode,player.getDirection(),0,0,0,0,0,0,0,
                    List.of(),List.of(),List.of(hit),Map.of(),Map.of(),player.isCreative(),reason(invalid));
        }
    }

    static String use(ServerPlayer player, BlockPos hit, Direction face) {
        try {
            var result = evaluate(player,hit,face,"hover",0,true);
            if (!result.view().message().isEmpty()) return result.view().message();
            ServerLevel level = player.level();
            BuildService.engine(level).apply(player.getUUID(),player.isCreative(),
                    new BuildService.World(level,player),PlayerMaterials.of(player),result.plan());
            if (result.view().mode().equals("edit")) DRAFTS.remove(player);
            return "OK";
        } catch (IllegalStateException | IllegalArgumentException invalid) {
            return reason(invalid);
        } finally {
            invalidate(player);
        }
    }

    private static Evaluation evaluate(ServerPlayer player, BlockPos hit, Direction face,
                                       String axis, int steps, boolean applying) {
        ServerLevel level = player.level();
        ToolItem item = ToolItem.held(player);
        if (item.tool != Tool.MALLET || !player.isAlive() || player.isSpectator()
                || !player.getAbilities().mayBuild || !level.hasChunkAt(hit)
                || !ToolTarget.nearby(player,hit) || !level.mayInteract(player,hit))
            throw new IllegalStateException("Building unavailable");
        var world = new BuildService.World(level,player);
        var engine = BuildService.engine(level);
        String mode = item.mode(player);
        boolean edit = mode.equals("edit");
        boolean place = !edit && !mode.equals("opening") && !mode.equals("break");
        BlockPos origin = place ? hit.relative(face) : hit;
        var anchor = new Point(origin.getX(),origin.getY(),origin.getZ());
        Piece piece = edit ? engine.read(world,anchor).piece() : null;
        if (edit && piece == null) throw new IllegalStateException("Aim at a Mallet wall, floor or roof");
        var context = new Context(level.dimension().identifier().toString(),item.tier,mode,piece);
        var draft = DRAFTS.get(player);
        if (draft != null && !draft.context().equals(context)) draft = null;
        Direction facing = player.getDirection();
        Map<Point,Cell> original = new LinkedHashMap<>();
        if (edit) {
            for (var p : engine.members(world,anchor)) original.put(p,engine.read(world,p));
            if (draft != null && !draft.original().equals(original)) {
                DRAFTS.remove(player);
                throw new IllegalStateException("Piece changed. Adjust again");
            }
            // Keep local axes stable after the first adjustment, even when walking around a piece.
            if (draft != null && !draft.size().equals(Settings.DEFAULT)) facing = draft.facing();
        }
        Settings size = draft == null ? Settings.DEFAULT : draft.size();
        String material = null;
        String error = "";
        if (place && player.getOffhandItem().getItem() instanceof BlockItem block) {
            try {
                material = BuildService.material(block.getBlock());
            } catch (IllegalStateException invalid) {
                error = "Choose a supported full block";
            }
        }
        int dx = facing.getStepX(), dz = facing.getStepZ();
        var geometry = MalletPlanner.preview(mode,anchor,dx,dz,material,item.tier,size,
                original.keySet(),p -> engine.read(world,p));
        if (!axis.equals("hover")) {
            size = adjust(geometry.shape(),item.tier,geometry.resolved(),axis,steps,dx,dz,edit);
            geometry = MalletPlanner.preview(mode,anchor,dx,dz,material,item.tier,size,
                    original.keySet(),p -> engine.read(world,p));
        }
        if (!applying) DRAFTS.put(player,new Draft(context,size,facing,Map.copyOf(original)));
        if (error.isEmpty()) error = geometry.error();
        var blocked = new LinkedHashSet<>(geometry.blocked());
        if (geometry.valid()) {
            Plan plan = geometry.requirePlan();
            item.tier.check(plan.changes().size());
            for (var change : plan.changes()) {
                try {
                    world.validateCell(change);
                } catch (IllegalStateException invalid) {
                    blocked.add(change.point());
                    if (error.isEmpty()) error = reason(invalid);
                }
            }
            if (error.isEmpty() && !player.isCreative() && !applying) {
                try {
                    PlayerMaterials.check(player,plan.costs());
                } catch (IllegalStateException invalid) {
                    error = reason(invalid);
                }
            }
        }
        var s = geometry.resolved();
        var stock = PlayerMaterials.stock(player);
        stock.keySet().retainAll(geometry.costs().keySet());
        var view = new MalletPreview(mode,geometry.shape(),facing,s.width(),s.height(),s.length(),s.rise(),
                s.moveX(),s.moveY(),s.moveZ(),positions(geometry.footprint()),positions(geometry.removed()),
                positions(blocked),geometry.costs(),stock,player.isCreative(),error);
        return new Evaluation(view,geometry.plan());
    }

    private static Settings adjust(String shape, Tool.Tier tier, Settings size, String axis, int steps,
                                   int dx, int dz, boolean edit) {
        String field;
        switch (axis) {
            case "width", "preset", "rise" -> field = axis;
            case "height" -> field = shape.equals("floor") || shape.equals("roof") ? "length" : "height";
            case "right", "up", "forward" -> {
                if (!edit) throw new IllegalStateException("Choose Edit first");
                int x = axis.equals("right") ? -dz : dx;
                int z = axis.equals("right") ? dx : dz;
                if (axis.equals("up")) field = "moveY";
                else {
                    field = x != 0 ? "moveX" : "moveZ";
                    steps *= x != 0 ? x : z;
                }
            }
            default -> throw new IllegalArgumentException("Unknown dimension");
        }
        return MalletPlanner.adjust(shape,tier,size,field,steps);
    }

    private static List<BlockPos> positions(Collection<Point> points) {
        return points.stream().map(BuildService.World::pos).toList();
    }

    private static String reason(RuntimeException error) {
        String message = Objects.toString(error.getMessage(),"Invalid placement");
        return message.substring(0,Math.min(512,message.length()));
    }
}
