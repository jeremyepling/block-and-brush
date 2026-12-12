package net.j40climb.mallet;

import java.util.*;
import java.util.function.Predicate;
import net.j40climb.mallet.BrushPackets.Request;
import net.j40climb.mallet.brush.*;
import net.j40climb.mallet.edit.*;
import net.j40climb.mallet.storage.PlayerMaterials;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import static net.j40climb.mallet.edit.Plan.*;

/** All entry points run on the logical server. Sessions never own blocks or inventory. */
final class BrushService {
    private static final Map<ServerPlayer,Session> SESSIONS = new WeakHashMap<>();
    private static long sequence;

    private static final class Session {
        final String dimension;
        final ItemStack brush;
        final long start = ++sequence;
        long revision, seen;
        String next = "";
        Point corner, face;
        Cell cornerCell;
        BrushSelection selection;
        BrushSettings settings;
        Plan plan;

        Session(ServerLevel level, ItemStack brush) {
            this.dimension = level.dimension().identifier().toString();
            this.brush = brush;
        }
    }

    static void clear(ServerPlayer player) {
        if (SESSIONS.remove(player) != null) BrushNetwork.reply(player,null);
    }

    static void click(ServerPlayer player, BlockPos hit, Direction face) {
        handle(player,new Request("click",0,null,hit,face));
    }

    /** A real use-on enters through ToolItem. A middle click must also hit a reachable block. */
    static void packet(ServerPlayer player, Request request) {
        if (request.action().equals("click")) return;
        if (request.target() != null) {
            var hit = player.pick(player.blockInteractionRange(),1.0f,false);
            if (!(hit instanceof net.minecraft.world.phys.BlockHitResult block)
                    || block.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK
                    || !block.getBlockPos().equals(request.target()) || block.getDirection() != request.face()) {
                player.sendSystemMessage(Component.literal("Aim directly at the surface"));
                return;
            }
        }
        handle(player,request);
    }

    private static void handle(ServerPlayer player, Request request) {
        try {
            if (request.action().equals("seen")) {
                Session s = SESSIONS.get(player);
                if (s != null && request.id() == s.revision) s.seen = request.id();
                return;
            }
            BrushNetwork.reply(player,dispatch(player,request));
        } catch (IllegalStateException | IllegalArgumentException error) {
            player.sendSystemMessage(Component.literal(Objects.toString(error.getMessage(),"Invalid brush request")));
            clear(player);
        }
    }

    private final ServerPlayer player;
    private final ServerLevel level;
    private final BuildService.World world;
    private final Engine engine;
    private final ToolItem tool;
    private final Session session;

    private BrushService(ServerPlayer player, ServerLevel level, ToolItem tool, Session session) {
        this.player = player;
        this.level = level;
        this.tool = tool;
        this.session = session;
        world = new BuildService.World(level,player);
        engine = BuildService.engine(level);
    }

    static BrushPreview dispatch(ServerPlayer player, Request request) {
        if (request.action().equals("cancel")) {
            SESSIONS.remove(player);
            return null;
        }
        var tool = ToolItem.held(player);
        if (tool.tool != Tool.BRUSH || !player.isAlive() || player.isSpectator() || !player.getAbilities().mayBuild)
            throw new IllegalStateException("Hold a Paintbrush to paint");
        ServerLevel level = player.level();
        Session s = SESSIONS.get(player);
        if (s == null || !s.dimension.equals(level.dimension().identifier().toString())
                || s.brush != player.getMainHandItem()) {
            s = new Session(level,player.getMainHandItem());
            SESSIONS.put(player,s);
        }
        if (request.id() != 0 && (request.id() < s.start || request.id() > s.revision))
            throw new IllegalStateException("Select the surface again");
        return new BrushService(player,level,tool,s).run(request);
    }

    private BrushPreview run(Request request) {
        String action = request.action();
        if (request.target() != null) {
            if (!Set.of("sample","add","click").contains(action)) throw new IllegalStateException("Invalid aim");
            if (action.equals("click") && session.selection != null && session.next.isEmpty())
                return apply(session.seen);
            return select(request);
        }
        switch (action) {
            case "rectangle", "piece", "surface", "single", "add", "sample" -> {
                session.next = action;
                session.corner = null;
                String prompt = switch (action) {
                    case "rectangle" -> "Mark the first corner";
                    case "add" -> "Select another surface";
                    default -> "Right-click to select · " + action;
                };
                player.sendSystemMessage(Component.literal(prompt));
                return session.selection == null ? null : preview(false);
            }
        }
        if (session.selection == null) throw new IllegalStateException("Select a surface first");
        switch (action) {
            case "apply" -> { return apply(request.id()); }
            case "edit" -> {
                session.next = "";
                session.corner = null;
                return preview(true);
            }
            case "update", "keep" -> {
                if (request.settings() != null) {
                    validate(request.settings());
                    session.settings = request.settings();
                }
                if (action.equals("keep")) {
                    BrushMemory.save(session.brush,session.settings);
                    ToolItem.rememberMode(player,session.settings.mode());
                    player.sendSystemMessage(Component.literal("Saved to this Paintbrush"));
                }
            }
            case "reset" -> {
                BrushMemory.save(session.brush,null);
                session.settings = defaults(first(),false);
            }
            case "recall" -> {
                var previous = recall(first());
                if (previous == null) {
                    player.sendSystemMessage(Component.literal("No saved treatment for this piece"));
                } else session.settings = previous;
            }
            default -> throw new IllegalStateException("Unknown Paintbrush action");
        }
        return preview(false);
    }

    private static void validate(BrushSettings s) {
        for (String id : s.mix()) {
            if (!Pigments.supports(id)) throw new IllegalStateException("Unsupported material " + id);
            WorkshopStates.decode(id);
        }
        checkOverride(s.stairs(),1);
        checkOverride(s.walls(),2);
        checkOverride(s.slabs(),4);
    }

    private static void checkOverride(String id, int kind) {
        if (!id.isEmpty() && WorkshopStates.shape(id,kind) == null)
            throw new IllegalStateException("Unsupported depth material " + id);
    }

    private Cell first() { return session.selection.cells().values().iterator().next(); }

    private BrushSettings recall(Cell c) {
        return c.piece() == null ? null : engine.treatment(c.piece().id());
    }

    private BrushSettings defaults(Cell c, boolean sample) {
        String mode = tool.mode(player);
        if (sample || mode.equals("sample")) mode = "texture";
        String base = Pigments.base(c.block());
        var offhand = player.getOffhandItem().getItem();
        if (!sample && offhand instanceof BlockItem block) {
            String id = BuiltInRegistries.BLOCK.getKey(block.getBlock()).toString();
            if (Pigments.supports(id)) base = id;
        }
        var mix = switch (mode) {
            case "paint","single","depth" -> List.of(base);
            default -> Pigments.mix(base,Set.of(),session.selection.cells().size());
        };
        return BrushSettings.defaults(mode,mix,level.getGameTime());
    }

    private BrushPreview select(Request request) {
        var hit = request.target();
        if (!level.isInWorldBounds(hit) || !level.hasChunkAt(hit) || hit.distSqr(player.blockPosition()) > 32*32
                || !level.getWorldBorder().isWithinBounds(hit))
            throw new IllegalStateException("Aim at a nearby loaded block");
        Point p = new Point(hit.getX(),hit.getY(),hit.getZ());
        Direction side = request.face();
        Point face = new Point(side.getStepX(),side.getStepY(),side.getStepZ());
        Cell c = engine.read(world,p);
        if (c.equals(EMPTY)) throw new IllegalStateException("Aim at a building block");
        String kind = request.action().equals("click") ? session.next : request.action();
        boolean sample = kind.equals("sample") || kind.isEmpty() && tool.mode(player).equals("sample");
        boolean adding = kind.equals("add") && session.selection != null;
        Predicate<Point> visible = q -> !solid(q.offset(face.x(),face.y(),face.z()));
        BrushSelection selected;
        if (kind.equals("rectangle")) {
            if (session.corner == null) {
                session.corner = p;
                session.cornerCell = c;
                session.face = face;
                session.selection = null;
                session.plan = null;
                player.sendSystemMessage(Component.literal("Mark the opposite corner on this face"));
                return null;
            }
            if (!face.equals(session.face)) throw new IllegalStateException("Choose the same face");
            if (!session.cornerCell.equals(candidate(session.corner)))
                throw new IllegalStateException("First corner changed. Mark the rectangle again");
            selected = BrushSelection.rectangle(session.corner,p,face,this::candidate,visible);
        } else if (kind.equals("single") || kind.isEmpty() && tool.mode(player).equals("single")) {
            selected = BrushSelection.of(List.of(p),face,this::read,"Single");
        } else if (c.piece() != null && !kind.equals("surface")) {
            String name = c.piece().role().name().toLowerCase(Locale.ROOT);
            var members = engine.members(world,p);
            Point normal = BrushSelection.pieceNormal(c.piece().role(),members,face,
                    new Point(Integer.compare(player.blockPosition().getX(),p.x()),0,
                            Integer.compare(player.blockPosition().getZ(),p.z())));
            selected = BrushSelection.of(members,normal,this::read,
                    Character.toUpperCase(name.charAt(0))+name.substring(1));
        } else {
            selected = BrushSelection.surface(p,face,this::candidate,visible);
        }
        session.next = "";
        session.corner = null;
        session.selection = adding ? session.selection.plus(selected) : selected;
        if (!adding) {
            var remembered = recall(c);
            var preset = BrushMemory.read(session.brush);
            String mode = tool.mode(player);
            if (sample && remembered != null) session.settings = remembered;
            else if (!sample && preset != null && preset.mode().equals(mode)) session.settings = preset;
            else if (!sample && remembered != null && remembered.mode().equals(mode)
                    && player.getOffhandItem().isEmpty()) session.settings = remembered;
            else session.settings = defaults(c,sample);
        }
        return preview(true);
    }

    private Cell candidate(Point p) {
        if (pos(p).distSqr(player.blockPosition()) > 32*32) return null;
        try { return read(p); }
        catch (IllegalStateException unsupported) { return null; }
    }

    private Cell read(Point p) { return engine.read(world,p); }
    private static BlockPos pos(Point p) { return new BlockPos(p.x(),p.y(),p.z()); }
    private boolean loaded(BlockPos p) { return level.isInWorldBounds(p) && level.hasChunkAt(p); }
    private boolean solid(Point p) {
        var at = pos(p);
        return loaded(at) && !level.getBlockState(at).getCollisionShape(level,at).isEmpty();
    }
    private boolean terrain(Point p) {
        var at = pos(p);
        if (!loaded(at)) return false;
        Block b = level.getBlockState(at).getBlock();
        return b == Blocks.DIRT || b == Blocks.GRASS_BLOCK || b == Blocks.STONE || b == Blocks.GRAVEL
                || b == Blocks.SAND || b == Blocks.COARSE_DIRT || b == Blocks.PODZOL || b == Blocks.MOSS_BLOCK
                || b == Blocks.DIRT_PATH || b == Blocks.MUD || b == Blocks.MYCELIUM || b == Blocks.ROOTED_DIRT;
    }

    private Plan plan() {
        var selection = session.selection;
        var settings = session.settings;
        validate(settings);
        selection.check(this::read);
        var colors = Patterns.paint(selection.cells(),selection.normals(),settings,this::solid,
                this::terrain, p -> loaded(pos(p)) && level.canSeeSky(pos(p)));
        var proposed = DepthPlanner.apply(selection.cells(),selection.normals(),colors,settings,level);
        return Planner.paint(settings.mode(),selection.cells(),proposed).orElse(null);
    }

    private BrushPreview preview(boolean open) {
        Map<Point,String> blocks = new LinkedHashMap<>();
        Map<String,Integer> costs = Map.of();
        String message = "";
        session.plan = null;
        try {
            session.plan = plan();
            if (session.plan == null) message = "No changes";
            else {
                costs = session.plan.costs();
                for (var c : session.plan.changes()) blocks.put(c.point(),c.after().block());
                tool.tier.check(blocks.size());
                for (var c : session.plan.changes()) world.validate(c);
            }
        } catch (IllegalStateException invalid) {
            message = invalid.getMessage();
            session.plan = null;
        }
        session.revision = ++sequence;
        String label = session.selection.label()+" · "+session.selection.cells().size()+" blocks";
        return new BrushPreview(session.revision,label,session.settings,blocks,costs,
                PlayerMaterials.stock(player),player.isCreative(),message,open);
    }

    private BrushPreview apply(long id) {
        if (session.plan == null || id == 0 || session.revision != id || !session.next.isEmpty())
            throw new IllegalStateException("Inspect the latest preview before painting");
        Plan confirmed = session.plan;
        if (!confirmed.equals(plan())) throw new IllegalStateException("The surface changed. Select again");
        tool.tier.check(confirmed.changes().size());
        Map<UUID,BrushSettings> treatments = new HashMap<>();
        for (var change : confirmed.changes()) {
            var piece = change.before().piece();
            if (piece != null) treatments.put(piece.id(),session.settings);
        }
        engine.apply(player.getUUID(),player.isCreative(),world,PlayerMaterials.of(player),confirmed,treatments);
        SESSIONS.remove(player);
        return null;
    }
}
