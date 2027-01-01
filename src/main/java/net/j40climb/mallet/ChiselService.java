package net.j40climb.mallet;

import java.util.*;
import net.j40climb.mallet.edit.ChiselPlanner;
import net.j40climb.mallet.edit.ChiselSettings;
import net.j40climb.mallet.edit.ChiselSettings.Mode;
import net.j40climb.mallet.edit.ChiselSettings.Trail;
import net.j40climb.mallet.edit.Plan;
import net.j40climb.mallet.storage.PlayerMaterials;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.ConcretePowderBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import static net.j40climb.mallet.edit.Plan.*;
import static net.j40climb.mallet.PreviewService.reason;
import static net.j40climb.mallet.BuildService.World.pos;

/** The server acquires each point and owns the resulting edit. A draft owns no blocks or materials. */
public final class ChiselService {
    private ChiselService() {}

    private static final Map<ServerPlayer,Session> SESSIONS = new WeakHashMap<>();

    /** Keep the ordinary Block & Brush ray for solid faces. In open air the cursor follows the eyes. */
    static BlockHitResult pick(Player player) { return pick(player,null); }

    public static BlockHitResult pick(Player player, ChiselSettings settings) {
        boolean building = settings != null && !settings.subtract()
                && (settings.mode() != Mode.TRAIL || settings.trail() == Trail.ABOVE);
        var hit = ToolTarget.pick(player,building);
        if (hit != null) return hit;
        var cursor = player.getEyePosition().add(ToolTarget.look(player).scale(8));
        return BlockHitResult.miss(cursor,Direction.UP,BlockPos.containing(cursor));
    }

    private record Pin(BlockPos hit, Direction face, BlockState support, Point point) {
        boolean valid(ServerLevel level, ServerPlayer player) {
            return accessible(level,player,hit) && level.getBlockState(hit) == support;
        }
    }

    /** Raised trails depend on unedited blocks as well as the air being filled. */
    private record Proposal(Plan plan, Map<Point,BlockState> supports) {}
    private record Offer(Pin cursor, MalletPreview preview, Proposal proposal) {}

    private static final class Session {
        final PreviewBinding<ItemStack> owner;
        Item material;
        final String mode;
        final List<Pin> pins = new ArrayList<>();
        final ChiselDraft<Offer> draft = new ChiselDraft<>();
        Pin trailEnd;
        long last;
        int tick = -1, requests;

        Session(ServerPlayer player, long id, String mode) {
            owner = PreviewBinding.capture(player,id);
            this.mode = mode;
        }

        void pin(Pin cursor, Mode mode) {
            if (mode == Mode.FORM) pins.clear();
            if (!pins.isEmpty() && pins.getLast().point().equals(cursor.point())) return;
            if (pins.size() >= ChiselSettings.MAX_POINTS) throw new IllegalStateException("Too many control points");
            pins.add(cursor);
            trailEnd = null;
        }

        void display(long id) {
            var shown = draft.display(id);
            // Remember only the endpoint of a rendered route, never the plan or permission to apply it.
            if (shown != null && shown.preview().chisel().mode() == Mode.TRAIL && shown.cursor() != null
                    && (!shown.preview().footprint().isEmpty() || !shown.preview().removed().isEmpty()))
                trailEnd = shown.cursor();
        }

        boolean allow(int now) {
            if (tick != now) { tick = now; requests = 0; }
            return ++requests <= 4;
        }
    }

    static void leaveLevel(ServerPlayer player) {
        SESSIONS.remove(player);
    }

    static void reset(ServerPlayer player) {
        if (SESSIONS.remove(player) != null) BrushNetwork.reply(player,new BrushPackets.Ghost(0,null));
    }

    public static void tick(ServerPlayer player) {
        var session = SESSIONS.get(player);
        if (session == null) return;
        if (!session.owner.stillHeld(player)) leaveLevel(player);
        else if (session.material != null && session.material != player.getOffhandItem().getItem()
                || !session.mode.equals(ToolItem.held(player).mode(player))) reset(player);
    }

    private static boolean accessible(ServerLevel level, ServerPlayer player, BlockPos pos) {
        return level.isInWorldBounds(pos) && level.getWorldBorder().isWithinBounds(pos)
                && level.hasChunkAt(pos) && level.mayInteract(player,pos);
    }

    private static boolean aimed(BlockHitResult ray, BlockPos hit, Direction face) {
        return ray.getBlockPos().equals(hit) && ray.getDirection() == face;
    }

    static void packet(ServerPlayer player, BrushPackets.Sculpt request) {
        if (request.id() <= 0) return;
        if (!(player.getMainHandItem().getItem() instanceof ToolItem item)
                || item.tool != Tool.CHISEL || !BuildService.canBuild(player)) {
            BrushNetwork.reply(player,new BrushPackets.Ghost(request.id(),null));
            return;
        }
        tick(player);
        var session = SESSIONS.computeIfAbsent(player,p -> new Session(p,request.id(),item.mode(p)));
        if (request.id() <= session.last) {
            BrushNetwork.reply(player,new BrushPackets.Ghost(request.id(),null));
            return;
        }
        session.last = request.id();
        var offer = session.allow(player.tickCount) ? preview(player,session,item,request) : null;
        if (offer == null) session.draft.clear();
        else session.draft.offer(request.id(),offer);
        BrushNetwork.reply(player,new BrushPackets.Ghost(request.id(),offer == null ? null : offer.preview()));
    }

    private static Offer preview(ServerPlayer player, Session session, ToolItem item, BrushPackets.Sculpt request) {
        ServerLevel level = player.level();
        var mode = Mode.valueOf(session.mode.toUpperCase(Locale.ROOT));
        var settings = request.settings().mode() == mode ? request.settings() : ChiselSettings.defaults(mode);
        var ray = pick(player,settings);
        var hit = ray.getBlockPos();
        var displayed = session.draft.displayed();
        if (displayed != null && !settings.equals(displayed.preview().chisel())) session.draft.withdrawDisplay();
        session.material = settings.usesOffhand() ? player.getOffhandItem().getItem() : null;
        boolean air = ray.getType() == HitResult.Type.MISS;
        boolean fixed = ChiselDraft.fixed(mode,session.pins);
        boolean matched = aimed(ray,request.target(),request.face()) && accessible(level,player,hit);
        boolean trailMiss = mode == Mode.TRAIL && (air || !matched && !session.pins.isEmpty());
        if (!matched && !fixed && !trailMiss) return null;
        boolean adjacent = mode == Mode.BRANCH || mode == Mode.FORM && !settings.subtract();
        var center = !air && adjacent ? hit.relative(ray.getDirection()) : hit;
        var cursor = matched && !trailMiss && accessible(level,player,center)
                ? new Pin(hit,ray.getDirection(),level.getBlockState(hit),
                        new Point(center.getX(),center.getY(),center.getZ())) : null;
        var world = new BuildService.World(level,player);
        var placing = new LinkedHashMap<Point,String>();
        var removed = new ArrayList<BlockPos>();
        List<BlockPos> blocked = List.of();
        Map<String,Integer> costs = Map.of(), stock = Map.of();
        Proposal proposal = null;
        String error = "";
        try {
            var endpoint = cursor;
            if (trailMiss) {
                if (session.trailEnd != null && session.trailEnd.valid(level,player)) endpoint = session.trailEnd;
            } else if (!fixed && cursor == null) throw new IllegalStateException("Point outside the build area");
            var candidate = plan(world,session,item.tier,endpoint,settings);
            var quote = PreviewService.prepare(world,item,new PreviewService.Proposal(candidate.plan()));
            for (var change : quote.plan().changes()) {
                if (change.after().equals(EMPTY) || change.after().block().startsWith(PLANT)) removed.add(pos(change.point()));
                else placing.put(change.point(),change.after().block());
            }
            blocked = BuildService.World.positions(quote.blocked());
            costs = quote.costs();
            stock = quote.stock();
            error = quote.message();
            proposal = new Proposal(quote.plan(),candidate.supports());
        } catch (IllegalStateException | IllegalArgumentException invalid) {
            error = reason(invalid);
        }
        if (trailMiss) error = "Aim at the ground to pin or finish";
        var view = new MalletPreview(session.mode,session.mode,player.getDirection(),settings.width(),settings.height(),
                settings.depth(),0,0,0,0,placing.keySet().stream().map(BuildService.World::pos).toList(),
                removed,blocked,placing,costs,stock,ToolItem.creativeBuilding(player),error,
                session.pins.stream().map(pin -> pos(pin.point())).toList(),List.of(),false,List.of(),
                cursor == null ? List.of() : List.of(center),Map.of(),null,settings);
        return new Offer(cursor,view,error.isBlank() ? proposal : null);
    }

    static void packet(ServerPlayer player, BrushPackets.Seen request) {
        tick(player);
        var session = SESSIONS.get(player);
        if (session == null) return;
        switch (request.action()) {
            case DISCARD -> reset(player);
            case DISPLAY -> session.display(request.id());
            case POINT, BUILD -> {
                var shown = session.draft.take(request.id());
                if (shown == null) return;
                ServerLevel level = player.level();
                var cursor = shown.cursor();
                var settings = shown.preview().chisel();
                if (request.action() == BrushPackets.Action.POINT || !ChiselDraft.fixed(settings.mode(),session.pins)) {
                    var ray = pick(player,settings);
                    if (cursor == null || !cursor.valid(level,player) || !aimed(ray,cursor.hit(),cursor.face())
                            || !accessible(level,player,pos(cursor.point()))
                            || settings.mode() == Mode.TRAIL && ray.getType() == HitResult.Type.MISS) return;
                }
                try {
                    if (request.action() == BrushPackets.Action.POINT) {
                        session.pin(cursor,settings.mode());
                        return;
                    }
                    if (shown.proposal() == null) throw new IllegalStateException(shown.preview().message());
                    var world = new BuildService.World(level,player);
                    // Re-evaluate skipped cells and the terrain supporting a raised trail as well as the edits.
                    var tier = ToolItem.held(player).tier;
                    boolean creative = ToolItem.creativeBuilding(player);
                    var current = plan(world,session,tier,cursor,settings);
                    if (!shown.proposal().supports().equals(current.supports())
                            || !shown.proposal().plan().equals(world.resolveConnections(current.plan())))
                        throw new IllegalStateException("Shape changed. Preview again");
                    PreviewService.checkSize(Tool.CHISEL,tier,creative,shown.proposal().plan().changes().size());
                    BuildService.engine(level).apply(player.getUUID(),creative,world,
                            PlayerMaterials.resolve(player),shown.proposal().plan());
                    reset(player);
                } catch (IllegalStateException | IllegalArgumentException invalid) {
                    ToolItem.feedback(player,reason(invalid));
                    BrushNetwork.reply(player,new BrushPackets.Ghost(0,null));
                }
            }
            default -> { }
        }
    }

    private static Proposal plan(BuildService.World world, Session session, Tool.Tier tier,
                             Pin cursor, ChiselSettings settings) {
        var level = world.level();
        var player = world.player();
        boolean creative = ToolItem.creativeBuilding(player);
        for (var pin : session.pins) {
            if (!pin.valid(level,player)) throw new IllegalStateException("Point changed. Press Escape to start again");
        }
        var mode = settings.mode();
        var points = ChiselDraft.controls(mode,session.pins.stream().map(Pin::point).toList(),
                cursor == null ? null : cursor.point());
        if ((mode == Mode.BRANCH || mode == Mode.TRAIL) && points.size() < 2)
            throw new IllegalStateException(session.pins.isEmpty() ? "Left-click a start point" : "Aim at an endpoint");
        var materials = ChiselMaterials.of(player,settings);
        var engine = BuildService.engine(level);
        var changes = new ArrayList<Change>();
        var supports = new HashMap<Point, BlockState>();
        boolean remove = settings.subtract() || mode == Mode.TRAIL && settings.trail() == Trail.CARVE;
        var voxels = ChiselPlanner.plan(settings,points);
        var accent = settings.mix() && !remove ? WorkshopStates.block(Plan.item(materials.accent())) : null;
        // Only a falling accent needs a second choice. Support may come from this
        // same volume, even when its lower voxel has not yet been visited.
        var filling = new HashSet<Point>();
        if (accent instanceof FallingBlock)
            for (var v : voxels) if (!world.blocksPlacement(v.point())) filling.add(v.point());
        String stable = null;
        for (var voxel : voxels) {
            Point p = voxel.point();
            if (mode == Mode.TRAIL) {
                p = terrain(world,p,settings.trail());
                if (p == null) continue;
            } else {
                // Grow around existing structures. A Foliage cut never eats a branch or natural leaves.
                if (remove ? !world.occupied(p) : world.blocksPlacement(p)) continue;
                if (remove && mode == Mode.FOLIAGE) {
                    var state = level.getBlockState(pos(p));
                    if (!(state.getBlock() instanceof LeavesBlock) || !state.getValue(LeavesBlock.PERSISTENT)
                            || !state.getFluidState().isEmpty()) continue;
                }
            }
            var before = remove ? engine.read(world,p) : world.destination(p);
            String block = remove ? AIR : materials.block(voxel);
            if (accent instanceof FallingBlock && !block.equals(materials.base())) {
                boolean supported = filling.contains(p.offset(0,-1,0))
                        || !FallingBlock.isFree(level.getBlockState(pos(p).below()));
                if (accent instanceof ConcretePowderBlock)
                    for (var side : Direction.values())
                        if (!level.getBlockState(pos(p).relative(side)).getFluidState().isEmpty()) supported = false;
                if (!supported) {
                    if (stable == null) stable = materials.stableAccent(creative);
                    block = stable;
                }
            }
            if (!remove && block.equals(AIR) || before.block().equals(block)) continue;
            if (mode == Mode.TRAIL && settings.trail() == Trail.ABOVE)
                supports.put(p, level.getBlockState(pos(p).below()));
            changes.add(new Change(p,before,remove ? EMPTY : new Cell(block,null)));
            PreviewService.checkSize(Tool.CHISEL,tier,creative,changes.size());
        }
        return new Proposal(PlacementCover.capture(world,new Plan(session.mode,changes)),Map.copyOf(supports));
    }

    /** Walk from the interpolated height to the first exposed surface. Never tunnel past a roof or plant. */
    private static Point terrain(BuildService.World world, Point hint, Trail trail) {
        var level = world.level();
        java.util.function.Predicate<Point> solid = trail == Trail.ABOVE ? world::blocksPlacement : world::occupied;
        int step = solid.test(hint) ? 1 : -1;
        for (int i = 0; i <= 5; i++) {
            Point ground = hint.offset(0,i * step,0);
            if (!solid.test(ground)) continue;
            Point above = ground.offset(0,1,0);
            if (solid.test(above)) continue;
            var state = level.getBlockState(pos(ground));
            if (!ChiselMaterials.terrain(state)) return null;
            if (trail != Trail.ABOVE) return ground;
            // A covered dirt path would turn to dirt outside the transaction.
            return state.is(Blocks.DIRT_PATH) ? null : above;
        }
        return null;
    }
}
