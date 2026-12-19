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
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import static net.j40climb.mallet.BuildService.World.positions;
import static net.j40climb.mallet.edit.Plan.*;

/** A draft owns no inventory or world state. Use submits the displayed server plan once. */
final class MalletService {
    private MalletService() {}

    private record Context(String dimension, Tool.Tier tier, String mode, Piece piece) {}
    private record Draft(Context context, Settings size, Direction facing, Map<Point,Cell> original, Roof roof) {}
    private static final List<Direction> ROTATIONS = List.of(Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST);

    private static Point point(BlockPos pos) { return new Point(pos.getX(),pos.getY(),pos.getZ()); }
    private record Evaluation(MalletPreview view, Plan plan, Draft draft, Map<Point,Cell> candidate,
                              Set<Point> stops, Integer playerPlane, Map<Piece,Set<Point>> moveRoofs) {}
    private record Offer(long id, BlockPos hit, Direction face, BlockState support, Direction looking,
                         Item material, PreviewBinding<ItemStack> binding, Vec3 point, Evaluation result, boolean selectedOnly) {
        ItemStack tool() { return binding.stack(); }
    }
    private static final Map<ServerPlayer,Draft> DRAFTS = new WeakHashMap<>();
    private static final Map<ServerPlayer,Session> SESSIONS = new WeakHashMap<>();
    private static final String WAIT = "Wait for the Mallet preview";

    /** A periodic stock refresh may be in flight while the player clicks the displayed plan. */
    private static final class Session {
        Offer offered, displayed, anchor;
        PreviewBinding<ItemStack> owner;
        LineDraft line = LineDraft.EMPTY;
        Offer corner;
        Roof reposition;
        ItemStack lineTool;
        Item lineMaterial;
        Map<Point,Cell> selected = Map.of();
        Map<Point,Cell> effective = Map.of();
        FillStrip strip;
        int rows;
        ExtrudeStop stop = ExtrudeStop.MANUAL;
        List<BlockPos> selectedPositions = List.of();
        int height;
        ItemStack selectionTool;
        String selectionMode;
        Offer firstSurface;
        Direction axis;
        final SurfaceFinder surfaces = new SurfaceFinder();

        void selectRows(int count) {
            rows = count;
            effective = strip == null ? selected : strip.select(selected, rows);
            selectedPositions = positions(effective.keySet());
        }

        void clearSelection() {
            selected = effective = Map.of();
            strip = null;
            rows = 0;
            stop = ExtrudeStop.MANUAL;
            selectedPositions = List.of();
            height = 0;
            selectionTool = null;
            selectionMode = null;
            firstSurface = null;
            axis = null;
            surfaces.clear();
        }

        void clearLine() {
            line = LineDraft.EMPTY;
            lineTool = null;
            lineMaterial = null;
        }

        boolean ownsLine(ServerPlayer player) {
            return lineTool == player.getMainHandItem() && lineMaterial == player.getOffhandItem().getItem();
        }

        long last;
        int tick = -1, count;
        boolean networked;
        boolean allow(int now) {
            if (now != tick) { tick = now; count = 0; }
            return ++count <= 4;
        }
    }

    static void leaveLevel(ServerPlayer player) {
        DRAFTS.remove(player);
        SESSIONS.remove(player);
    }

    static void tick(ServerPlayer player) {
        var session = SESSIONS.get(player);
        if (session == null || session.owner == null || session.owner.stillHeld(player)) return;
        // A hotbar switch releases the selection. Keep only reusable dimensions, just like Release.
        SESSIONS.remove(player);
        var draft = DRAFTS.get(player);
        if (draft != null) finishDraft(player,draft);
    }

    static void reset(ServerPlayer player) {
        DRAFTS.remove(player);
        invalidate(player);
    }

    private static void invalidate(ServerPlayer player) {
        var session = SESSIONS.get(player);
        if (session == null) return;
        session.clearLine();
        session.clearSelection();
        session.corner = null;
        session.reposition = null;
        session.offered = session.displayed = session.anchor = null;
        if (session.networked) BrushNetwork.reply(player,new BrushPackets.Ghost(0,null));
    }

    static void packet(ServerPlayer player, BrushPackets.Adjust request) {
        tick(player);
        var session = SESSIONS.computeIfAbsent(player,p -> new Session());
        if (request.id() <= session.last) return;
        session.networked = true;
        var anchor = session.anchor;
        if (anchor != null && request.anchor() != anchor.id()) return;
        // A miss after SELECT references the first acknowledged face. Never turn that face into
        // a hover candidate or use client-supplied coordinates to acquire another surface.
        var pin = anchor == null && request.anchor() != 0 ? session.firstSurface : null;
        if (anchor == null && request.anchor() != 0 && (pin == null || request.anchor() != pin.id()
                || !request.target().equals(pin.hit()) || request.face() != pin.face()
                || !validAnchor(player,pin) || !ToolTarget.nearby(player,pin.hit()))) {
            reset(player);
            return;
        }
        if (anchor != null && (!anchor.hit().equals(request.target()) || anchor.face() != request.face()
                || !validAnchor(player,anchor))) {
            reset(player);
            return;
        }
        MalletPreview view = null;
        if (player.getMainHandItem().getItem() instanceof ToolItem item && item.tool == Tool.MALLET
                && session.allow(player.tickCount)) {
            if (anchor != null) {
                view = offer(player,request.id(),anchor.hit(),anchor.face(),request.steps(),anchor.point());
                var initial = anchor.result().draft();
                var updated = session.offered.result().draft();
                if (updated == null || !initial.context().equals(updated.context())
                        || !initial.original().equals(updated.original())) {
                    reset(player);
                    ToolItem.feedback(player,view.message().isEmpty() ? "Piece changed. Adjust again" : view.message());
                    return;
                }
            } else if ((pin != null || !request.steps().isEmpty()) && (!item.mode(player).equals(session.selectionMode)
                    || session.selected.isEmpty() || session.selectionTool != player.getMainHandItem())) {
                // The first click may have failed while wheel input was already queued.
                reset(player);
                return;
            } else if (pin != null) {
                view = offer(player,request.id(),pin.hit(),pin.face(),request.steps(),pin.point(),true);
            } else {
                var ray = ToolTarget.pick(player);
                if (ray != null && ray.getBlockPos().equals(request.target()) && ray.getDirection() == request.face())
                    view = offer(player,request.id(),request.target(),request.face(),request.steps(),ray.getLocation());
            }
        }
        if (view == null && anchor == null) session.offered = session.displayed = null;
        BrushNetwork.reply(player,new BrushPackets.Ghost(request.id(),view));
    }

    private static boolean validAnchor(ServerPlayer player, Offer anchor) {
        var level = player.level();
        var hit = anchor.hit();
        return anchor.binding().valid(player,anchor.id()) && anchor.point() != null
                && player.getOffhandItem().getItem() == anchor.material()
                && level.getWorldBorder().isWithinBounds(hit) && level.hasChunkAt(hit)
                && level.getBlockState(hit) == anchor.support() && level.mayInteract(player,hit);
    }

    static void packet(ServerPlayer player, BrushPackets.Seen request) {
        var session = SESSIONS.get(player);
        if (session == null) return;
        var shown = session.displayed;
        var anchor = session.anchor;
        switch (request.action()) {
            case DISPLAY -> accept(player,request.id());
            case DISCARD -> {
                if (anchor == null && (session.corner != null || !session.line.vertices().isEmpty() || !session.selected.isEmpty())) reset(player);
            }
            case SELECT -> {
                if (anchor != null || shown == null || shown.id() != request.id() || shown.selectedOnly()
                        || !Tool.usesSurface(shown.result().view().mode()) || !validAnchor(player,shown)) return;
                var ray = ToolTarget.pick(player);
                if (ray == null || !ray.getBlockPos().equals(shown.hit()) || ray.getDirection() != shown.face()) return;
                var item = ToolItem.held(player);
                if (item.tool != Tool.MALLET || !item.mode(player).equals(shown.result().view().mode())) return;
                session.offered = session.displayed = null;
                try {
                    ServerLevel level = player.level();
                    var world = new BuildService.World(level,player);
                    var candidate = SurfaceFinder.scan(world,point(shown.hit()),normal(shown.face()));
                    if (!candidate.equals(shown.result().candidate()))
                        throw new IllegalStateException("Surface changed. Select again");
                    var combined = Extrusion.include(session.selected,candidate,item.tier);
                    session.strip = session.strip == null
                            ? FillStrip.start(shown.hit(),shown.face(),ray.getLocation(),player.getDirection(),combined)
                            : session.strip.expanded(combined);
                    session.selected = combined;
                    session.selectRows(session.rows);
                    if (session.axis == null) {
                        session.axis = shown.face();
                        session.firstSurface = shown;
                    }
                    session.selectionTool = shown.tool();
                } catch (IllegalStateException invalid) {
                    ToolItem.feedback(player,reason(invalid));
                }
            }
            case POINT -> {
                if (anchor != null || shown == null || shown.id() != request.id()
                        || !validAnchor(player,shown) || !aimed(player,shown.hit(),shown.face())) return;
                var item = ToolItem.held(player);
                if (item.tool != Tool.MALLET || !item.mode(player).equals(shown.result().view().mode())) return;
                if (Tool.usesCorners(item.mode(player)) && session.corner == null) {
                    session.corner = shown;
                    session.offered = session.displayed = null;
                    return;
                }
                if (!item.mode(player).equals("line")) return;
                session.offered = session.displayed = null;
                var pos = shown.hit().relative(shown.face());
                try {
                    session.line = session.line.add(new Point(pos.getX(),pos.getY(),pos.getZ()),item.tier);
                    session.lineTool = shown.tool();
                    session.lineMaterial = shown.material();
                } catch (IllegalStateException invalid) {
                    ToolItem.feedback(player,reason(invalid));
                }
            }
            case ANCHOR -> {
                if (shown != null && (shown.result().view().mode().equals("line")
                        || Tool.usesSurface(shown.result().view().mode()))) return;
                if (anchor != null) return;
                if (shown == null || shown.id() != request.id() || shown.result().draft() == null
                        || !validAnchor(player,shown)) {
                    reset(player);
                    return;
                }
                if (Tool.usesCorners(shown.result().view().mode())
                        && (session.corner == null || !validAnchor(player,session.corner)
                        || !aimed(player,shown.hit(),shown.face()))) {
                    reset(player);
                    return;
                }
                // A periodic hover may already be in flight. Keep exactly the pose that was drawn.
                session.offered = null;
                session.anchor = shown;
                rememberDraft(player,shown.result().draft());
            }
            case RELEASE, CANCEL -> {
                if (anchor == null || anchor.id() != request.id()) return;
                var draft = request.action() == BrushPackets.Action.RELEASE
                        ? DRAFTS.get(player) : anchor.result().draft();
                if (draft != null) finishDraft(player,draft);
                if (request.action() == BrushPackets.Action.CANCEL) session.corner = null;
                session.reposition = session.corner != null && draft != null ? draft.roof() : null;
                session.anchor = session.displayed = session.offered = null;
            }
            case BUILD -> {
                if (shown == null || shown.id() != request.id()) return;
                if (anchor == null) {
                    if (!shown.selectedOnly() || session.firstSurface == null
                            || !Tool.usesSurface(shown.result().view().mode())) return;
                    String result = use(player,shown.hit(),shown.face());
                    if (!"OK".equals(result)) ToolItem.feedback(player,result);
                    return;
                }
                String result = use(player,anchor.hit(),anchor.face(),anchor);
                if (!"OK".equals(result)) {
                    // Rejection releases the anchor too. Drop pending Move and Edit changes.
                    finishDraft(player,anchor.result().draft());
                    ToolItem.feedback(player,result);
                }
            }
        }
    }

    private static boolean aimed(ServerPlayer player, BlockPos pos, Direction face) {
        var hit = ToolTarget.pick(player);
        return hit != null && hit.getBlockPos().equals(pos) && hit.getDirection() == face;
    }

    /** In-process callers have no network round trip. Use the same one-shot offer and acceptance. */
    static MalletPreview preview(ServerPlayer player, BlockPos hit, Direction face, String axis, int steps) {
        long id = SESSIONS.computeIfAbsent(player,p -> new Session()).last + 1;
        var view = offer(player,id,hit,face,axis.equals("hover") ? List.of() : List.of(new BrushPackets.Step(axis,steps)));
        accept(player,id);
        return view;
    }

    static MalletPreview offer(ServerPlayer player, long id, BlockPos hit, Direction face,
                               List<BrushPackets.Step> steps) {
        return offer(player,id,hit,face,steps,null);
    }

    static MalletPreview offer(ServerPlayer player, long id, BlockPos hit, Direction face,
                                      List<BrushPackets.Step> steps, Vec3 point) {
        return offer(player,id,hit,face,steps,point,false);
    }

    private static MalletPreview offer(ServerPlayer player, long id, BlockPos hit, Direction face,
                                       List<BrushPackets.Step> steps, Vec3 point, boolean selectedOnly) {
        var session = SESSIONS.computeIfAbsent(player,p -> new Session());
        if (id <= session.last) throw new IllegalArgumentException("Stale Mallet request");
        session.last = id;
        if (!steps.isEmpty() || session.displayed != null
                && (!session.displayed.hit().equals(hit) || session.displayed.face() != face
                    || session.displayed.selectedOnly() != selectedOnly)) session.displayed = null;
        Direction looking = session.anchor == null ? player.getDirection() : session.anchor.looking();
        Evaluation result;
        try {
            result = evaluate(player,hit,face,steps,looking,selectedOnly);
        } catch (IllegalStateException | IllegalArgumentException invalid) {
            String mode = ToolItem.held(player).mode(player);
            var strip = Tool.usesSurface(mode) ? session.strip : null;
            var view = new MalletPreview(mode,mode,strip == null ? looking : FaceMotion.positive(strip.along()),
                    0,session.height,strip == null ? 0 : session.rows,strip == null ? 0 : strip.maxRows(),0,0,0,
                    List.of(),List.of(),List.of(hit),Map.of(),Map.of(),Map.of(),player.isCreative(),reason(invalid),
                    session.corner == null ? positions(session.line.vertices()) : List.of(session.corner.hit()),
                    List.of(),false,session.selectedPositions,List.of(),
                    strip == null ? Map.of() : Map.of(session.firstSurface.hit(),session.axis),null,null,session.stop);
            result = new Evaluation(view,null,null,Map.of(),Set.of(),null,Map.of());
        }
        session.offered = new Offer(id,hit.immutable(),face,player.level().getBlockState(hit),
                looking,player.getOffhandItem().getItem(),PreviewBinding.capture(player,id),point,result,selectedOnly);
        session.owner = session.offered.binding();
        return result.view();
    }

    static boolean accept(ServerPlayer player, long id) {
        var session = SESSIONS.get(player);
        if (session == null) return false;
        if (id == 0) {
            session.displayed = session.offered = null;
            return false;
        }
        if (session.offered == null || session.offered.id() != id) return false;
        session.displayed = session.offered;
        session.offered = null;
        return true;
    }

    static String click(ServerPlayer player, BlockPos hit, Direction face) {
        if (aimed(player,hit,face)) return use(player,hit,face);
        invalidate(player);
        return WAIT;
    }

    static String use(ServerPlayer player, BlockPos hit, Direction face) {
        return use(player,hit,face,null);
    }

    private static String use(ServerPlayer player, BlockPos hit, Direction face, Offer anchor) {
        try {
            var session = SESSIONS.get(player);
            var shown = session == null ? null : session.displayed;
            if (shown == null || session.anchor != anchor || !shown.hit().equals(hit) || shown.face() != face) return WAIT;
            if (shown.selectedOnly()) {
                if (session.firstSurface == null || !validAnchor(player,session.firstSurface)) return WAIT;
            } else if (anchor == null ? player.getDirection() != shown.looking() : !validAnchor(player,anchor)) return WAIT;
            session.displayed = session.offered = null;
            var result = shown.result();
            if (!result.view().message().isEmpty()) return result.view().message();
            var draft = result.draft();
            if ((result.view().mode().equals("roof") || result.view().mode().equals("move")) && anchor == null) return WAIT;
            if (Tool.usesCorners(result.view().mode()) && (session.corner != null || anchor != null)
                    && (anchor == null || session.corner == null || !validAnchor(player,session.corner))) return WAIT;
            if (result.view().mode().equals("circle") && anchor == null) return WAIT;
            if (result.plan() == null || draft == null) return WAIT;
            if (result.view().mode().equals("line") && (session.line.vertices().isEmpty() || !session.ownsLine(player)
                    || !result.view().vertices().equals(positions(session.line.vertices())))) return WAIT;
            if (Tool.usesSurface(result.view().mode()) && (session.selected.isEmpty()
                    || session.selectionTool != player.getMainHandItem() || session.height != result.view().height()
                    || session.stop != result.view().stop() || !session.effective.equals(draft.original())
                    || session.rows != result.view().fillRows() || session.axis == null
                    || !result.view().arrows().equals(Map.of(session.firstSurface.hit(),session.axis)))) return WAIT;
            ServerLevel level = player.level();
            var item = ToolItem.held(player);
            var context = draft.context();
            if (item.tool != Tool.MALLET || item.tier != context.tier() || !item.mode(player).equals(context.mode())
                    || !shown.binding().valid(player,shown.id())
                    || player.getOffhandItem().getItem() != shown.material()
                    || !level.hasChunkAt(hit) || (session.anchor == null && !ToolTarget.nearby(player,hit)) || !level.mayInteract(player,hit)
                    || level.getBlockState(hit) != shown.support()) return WAIT;
            var engine = BuildService.engine(level);
            var world = new BuildService.World(level,player);
            if (context.piece() != null) {
                // Engine checks changed cells. Also check surviving members and holes used to infer the edit.
                if (!draft.original().equals(engine.memberCells(world,context.piece())))
                    throw new IllegalStateException("Piece changed. Adjust again");
            }
            // Whole roofs keep their identity when moved. A restored hole outside the box
            // can turn a whole roof into a fragment without changing any selected cell.
            for (var roof : result.moveRoofs().entrySet()) {
                if (!roof.getValue().equals(engine.memberCells(world,roof.getKey()).keySet()))
                    throw new IllegalStateException("Roof changed. Select again");
            }
            var sources = Tool.usesSurface(context.mode()) || context.mode().equals("move")
                    ? draft.original() : Map.<Point,Cell>of();
            // Changed destinations and selected sources are checked by the engine. A stop is read-only.
            if (result.playerPlane() != null
                    && result.playerPlane() != ExtrudeStop.playerPlane(session.axis,player.getBoundingBox()))
                throw new IllegalStateException("Player moved. Select again");
            for (var stop : result.stops()) {
                if (world.space(stop) != Extrusion.Space.SOLID)
                    throw new IllegalStateException("Fill boundary changed. Select again");
            }
            engine.applySelected(player.getUUID(),player.isCreative(),world,PlayerMaterials.resolve(player),
                    result.plan(),sources);
            finishDraft(player,draft);
            return "OK";
        } catch (IllegalStateException | IllegalArgumentException invalid) {
            return reason(invalid);
        } finally {
            invalidate(player);
        }
    }

    private static void rememberDraft(ServerPlayer player, Draft draft) {
        // Break dimensions belong to the two hits in the current offer, never to a later hover.
        if (draft.context().mode().equals("break")) DRAFTS.remove(player);
        else DRAFTS.put(player,draft);
    }

    private static void finishDraft(ServerPlayer player, Draft draft) {
        if (draft.context().piece() != null || draft.context().mode().equals("move") || draft.context().mode().equals("line")
                || draft.context().mode().equals("roof") || Tool.usesSurface(draft.context().mode())) DRAFTS.remove(player);
        else rememberDraft(player,new Draft(draft.context(),draft.size().withoutMove(),draft.facing(),Map.of(),null));
    }

    private static Evaluation evaluate(ServerPlayer player, BlockPos hit, Direction face,
                                       List<BrushPackets.Step> steps, Direction looking, boolean selectedOnly) {
        ServerLevel level = player.level();
        ToolItem item = ToolItem.held(player);
        var session = SESSIONS.get(player);
        if (item.tool != Tool.MALLET || !player.isAlive() || player.isSpectator()
                || !player.getAbilities().mayBuild || !level.hasChunkAt(hit)
                || (session.anchor == null && !ToolTarget.nearby(player,hit)) || !level.mayInteract(player,hit))
            throw new IllegalStateException("Building unavailable");
        var engine = BuildService.engine(level);
        String mode = item.mode(player);
        boolean line = mode.equals("line");
        boolean circle = mode.equals("circle");
        boolean cutting = mode.equals("break");
        boolean moving = mode.equals("move");
        boolean roofing = mode.equals("roof");
        var world = new BuildService.World(level,player);
        var moveRoofs = new HashMap<Piece,Set<Point>>();
        if (!Tool.usesCorners(mode)) session.corner = null;
        if (session.corner != null && !validAnchor(player,session.corner))
            throw new IllegalStateException("First corner changed. Press Escape to cancel");
        if (!line || !session.ownsLine(player)) session.clearLine();
        boolean surface = Tool.usesSurface(mode);
        Set<Point> stops = Set.of();
        Integer playerPlane = null;
        if (!surface || session.selectionTool != player.getMainHandItem() || !mode.equals(session.selectionMode))
            session.clearSelection();
        if (surface) {
            session.selectionTool = player.getMainHandItem();
            session.selectionMode = mode;
        }
        Map<Point,Cell> candidate = Map.of();
        // A second corner always belongs to the new roof, even when it lands on an older roof.
        Piece savedRoof = roofing && session.corner == null ? engine.roofAt(world,point(hit)) : null;
        boolean edit = savedRoof != null || mode.equals("edit");
        boolean placingRoof = roofing && savedRoof == null;
        boolean place = !moving && !surface && !edit && !mode.equals("opening") && !mode.equals("break");
        BlockPos origin = place ? hit.relative(face) : hit;
        var anchor = new Point(origin.getX(),origin.getY(),origin.getZ());
        Piece piece = mode.equals("edit") ? engine.read(world,anchor).piece() : savedRoof;
        if (edit && piece == null) throw new IllegalStateException("Aim at a Mallet wall, floor or roof");
        var context = new Context(level.dimension().identifier().toString(),item.tier,mode,piece);
        var draft = DRAFTS.get(player);
        if (draft != null && !draft.context().equals(context)) draft = null;
        Direction facing = looking;
        Map<Point,Cell> original = piece != null ? engine.memberCells(world,piece) : session.selected;
        if (piece != null) {
            if (draft != null && !draft.original().equals(original)) {
                DRAFTS.remove(player);
                throw new IllegalStateException("Piece changed. Adjust again");
            }
            // Keep local axes stable after the first adjustment, even when walking around a piece.
            if (draft != null && !draft.size().equals(Settings.DEFAULT)) facing = draft.facing();
        }
        Settings size = draft == null ? Settings.DEFAULT : draft.size();
        int dx = facing.getStepX(), dz = facing.getStepZ();
        if (!moving && !edit && !line && !circle && !surface && draft != null && draft.facing() != facing)
            size = size.reorient(draft.facing().getStepX(),draft.facing().getStepZ(),dx,dz);
        String material = null;
        String error = "";
        if (place && player.getOffhandItem().getItem() instanceof BlockItem block) {
            try {
                material = BuildService.material(block.getBlock());
            } catch (IllegalStateException invalid) {
                error = reason(invalid);
            }
        }
        MalletPlanner.Preview geometry;
        List<BlockPos> guide = List.of();
        boolean closing = false;
        Roof roof = null;
        Map<BlockPos,Direction> arrows = Map.of();
        if (placingRoof && session.corner == null) {
            // Before the first corner, mark the support only. No build offer exists yet.
            geometry = new MalletPlanner.Preview("roof",Settings.DEFAULT,Set.of(),Set.of(),Set.of(),
                    Map.of(),Map.of(),null,"");
            guide = List.of(hit);
        } else if (placingRoof || piece != null && piece.roof() != null) {
            Point first = placingRoof ? point(session.corner.hit()) : piece.roof().first();
            Point second = placingRoof ? point(hit) : piece.roof().second();
            if (session.anchor != null && draft != null && draft.roof() != null) roof = draft.roof();
            else if (!placingRoof) roof = piece.roof().roof();
            else if (session.reposition != null) roof = session.reposition;
            else roof = Roof.defaults(first,second,ROTATIONS.indexOf(session.corner.looking()));
            for (var step : steps) roof = roof.adjust(step.axis(),step.steps(),first,second);
            facing = ROTATIONS.get(roof.rotation());
            geometry = placingRoof ? roof.preview(first,second,material,item.tier,world::occupied)
                    : RoofEdit.preview(piece,original,roof,world::occupied);
            size = geometry.resolved();
            if (placingRoof) guide = List.of(session.corner.hit(),hit);
        } else if (moving) {
            if (session.corner == null) {
                geometry = new MalletPlanner.Preview(mode,Settings.DEFAULT,Set.of(),Set.of(),Set.of(),
                        Map.of(),Map.of(),null,"");
            } else {
                var first = session.corner;
                // Offset belongs to this locked box only. Retargeting starts at zero.
                if (session.anchor == null) size = Settings.DEFAULT;
                for (var step : steps) {
                    switch (step.axis()) {
                        case "moveX", "moveY", "moveZ" ->
                                size = MalletPlanner.adjust(mode,item.tier,size,step.axis(),step.steps());
                        default -> throw new IllegalArgumentException("Unknown move axis");
                    }
                }
                var offset = new Point(size.moveX(),size.moveY(),size.moveZ());
                var box = MalletPlanner.moveBox(point(first.hit()),anchor,offset,
                        p -> engine.read(world,p),pieceKey -> moveRoofs.computeIfAbsent(pieceKey,
                                key -> engine.memberCells(world,key).keySet()));
                original = box.sources();
                guide = positions(box.replacements());
                geometry = box.preview();
                arrows = Map.of(first.hit(),first.face());
            }
            size = geometry.resolved();
        } else if (cutting && session.corner != null) {
            var start = session.corner.hit();
            geometry = MalletPlanner.box(new Point(start.getX(),start.getY(),start.getZ()),anchor,
                    item.tier,p -> engine.read(world,p));
            size = geometry.resolved();
        } else if (surface) {
            if (!steps.isEmpty()) {
                if (session.selected.isEmpty() || session.axis == null)
                    throw new IllegalArgumentException("Select a surface first");
                var adjustment = session.strip.adjust(new FaceMotion(session.axis,session.height),
                        session.rows,session.stop,steps,level.getHeight());
                if (adjustment.rows() != session.rows) session.selectRows(adjustment.rows());
                session.axis = adjustment.motion().face();
                session.height = adjustment.motion().distance();
                session.stop = adjustment.stop();
            }
            if (!selectedOnly) {
                try {
                    candidate = session.surfaces.hover(world,point(hit),normal(face),player.tickCount);
                } catch (IllegalStateException invalid) {
                    // An oversized neighbor must not disable the existing selection.
                    if (session.selected.isEmpty()) error = reason(invalid);
                }
            }
            var axis = session.axis == null ? face : session.axis;
            if (session.axis != null || !candidate.isEmpty())
                arrows = Map.of(session.firstSurface == null ? hit : session.firstSurface.hit(),axis);
            if (session.stop == ExtrudeStop.MANUAL) {
                geometry = Extrusion.placement(session.effective,normal(axis),session.height,world::occupied);
            } else {
                if (session.stop == ExtrudeStop.PLAYER)
                    playerPlane = ExtrudeStop.playerPlane(axis,player.getBoundingBox());
                // A player plane can bound open sky above the surface heightmap.
                var fill = Extrusion.fill(session.effective,normal(axis),
                        playerPlane == null ? p -> world.fillSpace(p,axis) : world::space,playerPlane);
                geometry = fill.preview();
                guide = positions(fill.open());
                stops = fill.stops();
            }
            size = geometry.resolved();
        } else if (circle) {
            int radius = draft == null ? 2 : draft.size().width();
            for (var step : steps) {
                if (!step.axis().equals("radius")) throw new IllegalArgumentException("Scroll for radius");
                radius = Math.clamp((long)radius + step.steps(),1,CirclePlanner.MAX_RADIUS);
            }
            geometry = CirclePlanner.build(anchor,radius,material,item.tier,world::occupied);
            size = geometry.resolved();
            guide = List.of(origin.immutable());
        } else if (line) {
            var path = session.line;
            closing = path.closes(anchor);
            geometry = PathPlanner.build(path.base(anchor,item.tier),1,material,item.tier,world::occupied);
        } else {
            // Resolve dimensions and the final adjusted shape against one server-thread snapshot.
            var cells = new HashMap<>(original);
            java.util.function.Function<Point,Cell> read = point ->
                    cells.computeIfAbsent(point,p -> engine.read(world,p));
            geometry = MalletPlanner.preview(mode,anchor,dx,dz,material,item.tier,size,original.keySet(),read,world::occupied);
            if (!steps.isEmpty()) {
                size = geometry.resolved();
                for (var step : steps)
                    size = adjust(geometry.shape(),item.tier,size,step.axis(),step.steps(),looking,edit);
                geometry = MalletPlanner.preview(mode,anchor,dx,dz,material,item.tier,size,original.keySet(),read,world::occupied);
            }
        }
        // Retain only the exact source cells used by this offer for the commit check.
        var next = new Draft(context,size,facing,surface ? session.effective : Map.copyOf(original),roof);
        rememberDraft(player,next);
        if (error.isEmpty()) error = geometry.error();
        var blocked = new LinkedHashSet<>(geometry.blocked());
        Plan plan = geometry.plan();
        Map<Point,String> placements = geometry.placements();
        // A selection hint has neither a plan nor any item counts to display.
        var materials = plan == null && geometry.costs().isEmpty() ? null : PlayerMaterials.resolve(player);
        if (plan != null) {
            // Only the historical wall, floor and edit fixtures still create legacy shape records.
            if (Tool.MALLET.modes.contains(mode)) plan = plan.roofsOnly();
            var resolved = world.resolveConnections(plan);
            if (resolved != plan) {
                // Neighbor links affect the ghost and history, but never the item quote.
                placements = new LinkedHashMap<>(placements);
                for (var change : resolved.changes()) {
                    if (!change.after().equals(EMPTY)) placements.put(change.point(),change.after().block());
                }
                plan = resolved;
            }
            checkSize(plan.changes().size());
            for (var change : plan.changes()) {
                try {
                    world.validateCell(change,true);
                } catch (IllegalStateException invalid) {
                    blocked.add(change.point());
                    if (error.isEmpty()) error = reason(invalid);
                }
            }
            if (error.isEmpty()) {
                try {
                    world.validateReach(plan);
                    if (!player.isCreative()) materials.check(geometry.costs());
                } catch (IllegalStateException invalid) {
                    error = reason(invalid);
                }
            }
        }
        var s = geometry.resolved();
        Map<String,Integer> stock = Map.of();
        if (materials != null) {
            stock = new HashMap<>(materials.stock());
            stock.keySet().retainAll(geometry.costs().keySet());
        }
        // The first Move target is a selection hint. Its extension list is reserved for displaced blocks.
        var selection = moving && session.corner == null ? List.of(hit)
                : moving ? positions(original.keySet()) : session.selectedPositions;
        // Keep Roof as the authoritative tool mode. The client uses the edit gesture for saved pieces.
        // Outline's footprint merges shared corners and retraced blocks. Measure the live segment separately.
        int length = line ? session.line.segmentBlocks(anchor) : s.length();
        int rise = s.rise();
        // Already selected rows cannot be added again, even when the strip hides them.
        List<BlockPos> hover = candidate.isEmpty() ? List.of() : session.surfaces.positionsExcept(session.selected);
        if (session.strip != null) {
            facing = FaceMotion.positive(session.strip.along());
            length = session.rows;
            rise = session.strip.maxRows();
        }
        var view = new MalletPreview(edit ? "edit" : mode,geometry.shape(),facing,s.width(),
                surface ? session.height : s.height(),length,rise,
                s.moveX(),s.moveY(),s.moveZ(),positions(geometry.footprint()),positions(geometry.removed()),
                positions(blocked),placements,geometry.costs(),stock,player.isCreative(),error,
                session.corner == null ? positions(session.line.vertices()) : List.of(session.corner.hit()),
                guide,closing,selection,hover,arrows,roof,null,surface ? session.stop : ExtrudeStop.MANUAL);
        return new Evaluation(view,plan,next,candidate,stops,playerPlane,Map.copyOf(moveRoofs));
    }

    private static Point normal(Direction face) {
        return new Point(face.getStepX(),face.getStepY(),face.getStepZ());
    }

    private static Settings adjust(String shape, Tool.Tier tier, Settings size, String axis, int steps,
                                   Direction looking, boolean edit) {
        String field;
        switch (axis) {
            case "width", "preset" -> field = axis;
            case "rise" -> field = shape.equals("roof") ? "rise" : "width";
            case "height" -> field = shape.equals("floor") || shape.equals("roof") ? "length" : "height";
            case "up" -> {
                if (!edit) throw new IllegalStateException("Choose Edit first");
                field = "moveY";
            }
            case "right", "forward" -> {
                boolean forward = axis.equals("forward");
                if (!edit && !(forward && MalletPlanner.canMove(shape)))
                    throw new IllegalStateException("Choose Edit first");
                // An anchored edit keeps its original axes even when the player turns.
                Direction direction = forward ? looking : looking.getClockWise();
                field = direction.getStepX() != 0 ? "moveX" : "moveZ";
                steps *= direction.getStepX() + direction.getStepZ();
            }
            default -> throw new IllegalArgumentException("Unknown dimension");
        }
        return MalletPlanner.adjust(shape,tier,size,field,steps);
    }

    private static String reason(RuntimeException error) {
        String message = Objects.toString(error.getMessage(),"Invalid placement");
        return message.substring(0,Math.min(512,message.length()));
    }
}
