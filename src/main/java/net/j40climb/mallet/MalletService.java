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
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import static net.j40climb.mallet.BuildService.World.positions;
import static net.j40climb.mallet.edit.Plan.*;
import static net.j40climb.mallet.PreviewService.reason;

/** A draft owns no inventory or world state. Use submits the displayed server plan once. */
final class MalletService {
    private MalletService() {}

    private record Context(String dimension, Tool.Tier tier, String mode, Piece piece) {}
    private record Draft(Context context, Settings size, Direction facing, Map<Point,Cell> original, Roof roof, BoxTransform transform, Sketchbook.Clip clip) {}
    private static final List<Direction> ROTATIONS = List.of(Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST);

    private static Point point(BlockPos pos) { return new Point(pos.getX(),pos.getY(),pos.getZ()); }
    private record Evaluation(MalletPreview view, Plan plan, Draft draft, Map<Point,Cell> candidate,
                              Set<Point> stops, Integer playerPlane, Map<Piece,Set<Point>> moveRoofs) {}
    private record Offer(long id, BlockPos hit, Direction face, BlockState support, Direction looking,
                         Item material, PreviewBinding<ItemStack> binding, Vec3 point, Evaluation result, boolean selectedOnly,
                         List<BrushPackets.Step> shapeOffsets) {
        ItemStack tool() { return binding.stack(); }
        boolean materialMatches(ServerPlayer player) {
            return !Tool.usesOffhand(result.view().mode()) || player.getOffhandItem().getItem() == material;
        }
    }
    private static final Map<ServerPlayer,Draft> DRAFTS = new WeakHashMap<>();
    private static final Map<ServerPlayer,Session> SESSIONS = new WeakHashMap<>();
    private static final String WAIT = "Wait for the Mallet preview";

    private record LineSupport(BlockPos pos, BlockState state) {
        boolean valid(ServerPlayer player) {
            var level = player.level();
            return level.isInWorldBounds(pos) && level.getWorldBorder().isWithinBounds(pos)
                    && level.hasChunkAt(pos) && level.mayInteract(player,pos) && level.getBlockState(pos) == state;
        }
    }
    private record Outline(LineDraft path, List<LineSupport> supports) {
        static final Outline EMPTY = new Outline(LineDraft.EMPTY,List.of());

        Outline add(Point target, Tool.Tier tier, Offer shown) {
            var next = new ArrayList<>(supports);
            next.add(new LineSupport(shown.hit(),shown.support()));
            return new Outline(path.add(target,tier),List.copyOf(next));
        }

        Outline drag(ServerPlayer player, LineDraft.Handle grab, Point target, Direction face, boolean air) {
            var moved = path.drag(grab,target);
            if (grab.cell().equals(target)) return new Outline(moved,supports);
            var next = new ArrayList<>(supports);
            var level = player.level();
            for (int i = grab.first(); i <= grab.last(); i++) {
                var cell = BuildService.World.pos(moved.vertices().get(i));
                var pos = air ? cell : cell.relative(face.getOpposite());
                // The other end of a translated segment was not necessarily under the cursor.
                if (!ToolTarget.nearby(player,pos) || !level.isInWorldBounds(pos)
                        || !level.getWorldBorder().isWithinBounds(pos) || !level.hasChunkAt(pos)
                        || !level.mayInteract(player,pos) || air != PlacementCover.open(level.getBlockState(pos)))
                    throw new IllegalStateException("Choose a reachable Outline target");
                next.set(i,new LineSupport(pos,level.getBlockState(pos)));
            }
            return new Outline(moved,List.copyOf(next));
        }

        boolean valid(ServerPlayer player) {
            return supports.stream().allMatch(pin -> pin.valid(player));
        }
    }

    /** A periodic stock refresh may be in flight while the player clicks the displayed plan. */
    private static final class Session {
        final PreviewOffer<Offer> offers = new PreviewOffer<>();
        boolean alternate;
        boolean air;
        Offer anchor;
        PreviewBinding<ItemStack> owner;
        Outline line = Outline.EMPTY;
        final ArrayDeque<Outline> lineHistory = new ArrayDeque<>();
        LineDraft.Handle lineGrab;
        Offer corner;
        Roof reposition;
        ItemStack lineTool;
        Item lineMaterial;
        Map<Point,Cell> selected = Map.of();
        Map<Point,Cell> effective = Map.of();
        FillStrip strip;
        int rows;
        ExtrudeStop stop = ExtrudeStop.DEFAULT;
        List<BlockPos> selectedPositions = List.of();
        int height;
        ItemStack selectionTool;
        String selectionMode;
        Offer firstSurface;
        Direction axis;
        final SurfaceFinder surfaces = new SurfaceFinder();

        List<BlockPos> vertices(String mode) {
            if (corner == null) return positions(line.path().vertices());
            if (Tool.buildsBox(mode)) return List.of(firstCell());
            return List.of(mode.equals("line") ? corner.hit().relative(corner.face()) : corner.hit());
        }

        BlockPos firstCell() {
            return ToolTarget.cornerCell(corner.hit(),corner.face(),corner.support());
        }

        RectanglePlane rectangle() {
            return corner == null ? null : new RectanglePlane(firstCell(),corner.face());
        }

        Offer extrusionOrigin() {
            return alternate ? corner : firstSurface;
        }

        void clear() {
            clearLine();
            clearSelection();
            corner = null;
            reposition = null;
            offers.clear();
            anchor = null;
        }

        void selectRows(int count) {
            rows = count;
            effective = strip == null ? selected : strip.select(selected, rows);
            selectedPositions = positions(effective.keySet());
        }

        void clearSelection() {
            selected = effective = Map.of();
            strip = null;
            rows = 0;
            stop = ExtrudeStop.DEFAULT;
            selectedPositions = List.of();
            height = 0;
            selectionTool = null;
            selectionMode = null;
            firstSurface = null;
            axis = null;
            surfaces.clear();
        }

        void changeLine(Outline next) {
            if (lineHistory.size() == 32) lineHistory.removeFirst();
            lineHistory.addLast(line);
            line = next;
        }

        void clearLine() {
            line = Outline.EMPTY;
            lineGrab = null;
            lineHistory.clear();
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
        session.clear();
        if (session.networked) BrushNetwork.reply(player,new BrushPackets.Ghost(0,null));
    }

    static void packet(ServerPlayer player, BrushPackets.Adjust request) {
        tick(player);
        var session = SESSIONS.computeIfAbsent(player,p -> new Session());
        if (request.id() <= session.last) {
            if (request.id() > 0) BrushNetwork.reply(player,new BrushPackets.Ghost(request.id(),null));
            return;
        }
        session.networked = true;
        var anchor = session.anchor;
        if ((request.alternate() != session.alternate || request.air() != session.air)
                && (anchor != null || request.anchor() != 0)) {
            reset(player);
            return;
        }
        if (anchor != null && request.anchor() != anchor.id()) {
            BrushNetwork.reply(player,new BrushPackets.Ghost(request.id(),null));
            return;
        }
        // A miss after SELECT references the acknowledged selection hit. Never turn that face into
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
        if (player.getMainHandItem().getItem() instanceof ToolItem item && item.tool.usesMalletPreview()
                && session.allow(player.tickCount)) {
            if (anchor != null) {
                view = offer(player,request.id(),anchor.hit(),anchor.face(),request.steps(),anchor.point(),
                        request.alternate(),false,session.air);
                var initial = anchor.result().draft();
                var updated = session.offers.offered().result().draft();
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
                view = offer(player,request.id(),pin.hit(),pin.face(),request.steps(),pin.point(),request.alternate(),true);
            } else {
                // Only Outline and Circle have a selectable Air method. Box builds resolve each ray independently.
                boolean air = request.air();
                if (!air || !request.alternate() && item.tool == Tool.MALLET && Tool.supportsAirTarget(item.mode(player))) {
                    var ray = ray(player,air);
                    if (ray != null && ray.getBlockPos().equals(request.target()) && ray.getDirection() == request.face())
                        view = offer(player,request.id(),request.target(),request.face(),request.steps(),ray.getLocation(),
                                request.alternate(),false,air);
                }
            }
        }
        if (view == null && anchor == null) session.offers.clear();
        BrushNetwork.reply(player,new BrushPackets.Ghost(request.id(),view));
    }

    private static boolean validAnchor(ServerPlayer player, Offer anchor) {
        var level = player.level();
        var hit = anchor.hit();
        return anchor.binding().valid(player,anchor.id()) && anchor.point() != null
                && anchor.materialMatches(player)
                && level.getWorldBorder().isWithinBounds(hit) && level.hasChunkAt(hit)
                && level.getBlockState(hit) == anchor.support() && level.mayInteract(player,hit);
    }

    static void packet(ServerPlayer player, BrushPackets.Seen request) {
        var session = SESSIONS.get(player);
        if (session == null) return;
        var shown = session.offers.displayed();
        var anchor = session.anchor;
        switch (request.action()) {
            case DISPLAY -> accept(player,request.id());
            case DISCARD -> {
                if (anchor == null && (session.corner != null || !session.line.path().vertices().isEmpty() || !session.selected.isEmpty())) reset(player);
            }
            case SELECT -> {
                if (anchor != null || shown == null || shown.id() != request.id() || shown.selectedOnly()
                        || !Tool.usesSurface(shown.result().view().mode()) || !validAnchor(player,shown)) return;
                var ray = ToolTarget.pick(player);
                if (ray == null || !ray.getBlockPos().equals(shown.hit()) || ray.getDirection() != shown.face()) return;
                var item = ToolItem.held(player);
                if (!item.tool.usesMalletPreview() || !item.mode(player).equals(shown.result().view().mode())) return;
                if (session.alternate && (session.corner == null || !session.selected.isEmpty()
                        || !validAnchor(player,session.corner))) return;
                session.offers.clear();
                try {
                    ServerLevel level = player.level();
                    var world = new BuildService.World(level,player);
                    var candidate = session.alternate ? boxSources(world,session.corner,shown.hit())
                            : SurfaceFinder.scan(world,point(shown.hit()),normal(shown.face()));
                    if (candidate.isEmpty() || !candidate.equals(shown.result().candidate()))
                        throw new IllegalStateException("Selection changed. Select again");
                    var combined = Extrusion.include(session.selected,candidate,item.tier);
                    var first = session.alternate ? session.corner : shown;
                    session.strip = session.strip == null
                            ? FillStrip.start(first.hit(),first.face(),session.alternate ? first.point() : ray.getLocation(),
                                    session.alternate ? first.looking() : player.getDirection(),combined)
                            : session.strip.expanded(combined);
                    session.selected = combined;
                    session.selectRows(session.rows);
                    if (session.axis == null) {
                        session.axis = first.face();
                        session.firstSurface = shown;
                    }
                    session.selectionTool = shown.tool();
                } catch (IllegalStateException invalid) {
                    ToolItem.feedback(player,reason(invalid));
                }
            }
            case POINT -> {
                if (anchor != null || shown == null || shown.id() != request.id()
                        || !validAnchor(player,shown) || !aimed(player,shown.hit(),shown.face(),session.air)) return;
                var item = ToolItem.held(player);
                if (!item.tool.usesMalletPreview() || !item.mode(player).equals(shown.result().view().mode())) return;
                if (Tool.usesCorners(item.mode(player),session.alternate)) {
                    if (session.corner != null) return;
                    session.corner = shown;
                    session.offers.clear();
                    return;
                }
                if (!item.mode(player).equals("line") || session.lineGrab != null) return;
                session.offers.clear();
                var pos = session.air ? shown.hit() : shown.hit().relative(shown.face());
                try {
                    session.changeLine(session.line.add(point(pos),item.tier,shown));
                    session.lineTool = shown.tool();
                    session.lineMaterial = shown.material();
                } catch (IllegalStateException invalid) {
                    ToolItem.feedback(player,reason(invalid));
                }
            }
            case LINE_GRAB, LINE_DROP, LINE_CANCEL, LINE_BACK -> {
                if (anchor != null || session.alternate || !session.ownsLine(player)
                        || !(player.getMainHandItem().getItem() instanceof ToolItem item)
                        || item.tool != Tool.MALLET || !item.mode(player).equals("line")) return;
                if (request.action() == BrushPackets.Action.LINE_CANCEL) {
                    session.lineGrab = null;
                    session.offers.clear();
                    return;
                }
                if (request.action() == BrushPackets.Action.LINE_BACK) {
                    if (session.lineGrab != null) return;
                    session.offers.clear();
                    session.line = session.lineHistory.isEmpty() ? Outline.EMPTY : session.lineHistory.removeLast();
                    if (session.line == Outline.EMPTY) reset(player);
                    return;
                }
                boolean start = request.action() == BrushPackets.Action.LINE_GRAB;
                if (start != (session.lineGrab == null)) return;
                session.offers.clear();
                if (shown == null || shown.id() != request.id() || !shown.result().view().mode().equals("line")
                        || !validAnchor(player,shown) || !aimed(player,shown.hit(),shown.face(),session.air)) {
                    session.lineGrab = null;
                    return;
                }
                var cell = point(session.air ? shown.hit() : shown.hit().relative(shown.face()));
                if (start) {
                    session.lineGrab = session.line.path().pick(cell);
                    return;
                }
                var grab = session.lineGrab;
                session.lineGrab = null;
                try {
                    if (cell.equals(grab.cell())) {
                        // A click on an existing segment without movement still adds a point.
                        if (!grab.vertex()) session.changeLine(session.line.add(cell,item.tier,shown));
                    } else if (shown.result().draft() != null && session.line.valid(player)) {
                        var edited = session.line.drag(player,grab,cell,shown.face(),session.air);
                        if (shown.result().view().vertices().equals(positions(edited.path().vertices())))
                            session.changeLine(edited);
                    }
                } catch (IllegalStateException invalid) {
                    ToolItem.feedback(player,reason(invalid));
                }
            }
            case ANCHOR -> {
                if (shown != null && (shown.result().view().mode().equals("line") && !session.alternate
                        || Tool.usesSurface(shown.result().view().mode()))) return;
                if (anchor != null) return;
                if (shown == null || shown.id() != request.id() || shown.result().draft() == null
                        || !validAnchor(player,shown)) {
                    reset(player);
                    return;
                }
                String mode = shown.result().view().mode();
                if (Tool.usesCorners(mode,session.alternate)
                        && (session.corner == null || !validAnchor(player,session.corner)
                        || !aimed(player,shown.hit(),shown.face()))) {
                    reset(player);
                    return;
                }
                if (session.air && !aimed(player,shown.hit(),shown.face(),true)) {
                    reset(player);
                    return;
                }
                // A periodic hover may already be in flight. Keep exactly the pose that was drawn.
                session.offers.withdrawOffer();
                session.anchor = shown;
                rememberDraft(player,shown.result().draft());
            }
            case RELEASE, CANCEL -> {
                if (anchor == null || anchor.id() != request.id()) return;
                var draft = request.action() == BrushPackets.Action.RELEASE
                        ? DRAFTS.get(player) : anchor.result().draft();
                if (draft != null) finishDraft(player,draft);
                if (request.action() == BrushPackets.Action.CANCEL) {
                    session.corner = null;
                }
                session.reposition = session.corner != null && draft != null ? draft.roof() : null;
                session.anchor = null;
                session.offers.clear();
            }
            case BUILD -> {
                if (shown == null || shown.id() != request.id()) return;
                if (anchor == null) {
                    if (session.air) {
                        if (!shown.result().view().mode().equals("line")) return;
                    } else if (!shown.selectedOnly() || session.firstSurface == null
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
        return aimed(player,pos,face,false);
    }

    private static boolean aimed(ServerPlayer player, BlockPos pos, Direction face, boolean air) {
        var hit = ray(player,air);
        return hit != null && hit.getBlockPos().equals(pos) && hit.getDirection() == face;
    }

    private static BlockHitResult ray(ServerPlayer player, boolean air) {
        if (air) return ToolTarget.air(player);
        if (player.getMainHandItem().getItem() instanceof ToolItem item && item.tool == Tool.MALLET) {
            String mode = item.mode(player);
            var session = SESSIONS.get(player);
            if (Tool.buildsBox(mode))
                return ToolTarget.corner(player,mode.equals("rectangle"),
                        mode.equals("rectangle") && session != null ? session.rectangle() : null);
        }
        return ToolTarget.pick(player);
    }

    private static Map<Point,Cell> boxSources(BuildService.World world, Offer first, BlockPos end) {
        return SelectionBox.between(point(first.hit()),point(end)).front(normal(first.face()),
                world::destination);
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

    static MalletPreview offer(ServerPlayer player, long id, BlockPos hit, Direction face,
                               List<BrushPackets.Step> steps, boolean alternate) {
        var ray = ToolTarget.pick(player);
        Vec3 point = ray != null && ray.getBlockPos().equals(hit) && ray.getDirection() == face ? ray.getLocation() : null;
        return offer(player,id,hit,face,steps,point,alternate);
    }

    static MalletPreview offer(ServerPlayer player, long id, BlockPos hit, Direction face,
                               List<BrushPackets.Step> steps, Vec3 point, boolean alternate) {
        return offer(player,id,hit,face,steps,point,alternate,false);
    }

    private static MalletPreview offer(ServerPlayer player, long id, BlockPos hit, Direction face,
                                       List<BrushPackets.Step> steps, Vec3 point, boolean alternate, boolean selectedOnly) {
        return offer(player,id,hit,face,steps,point,alternate,selectedOnly,false);
    }

    private static MalletPreview offer(ServerPlayer player, long id, BlockPos hit, Direction face,
                                       List<BrushPackets.Step> steps, Vec3 point, boolean alternate, boolean selectedOnly, boolean air) {
        var session = SESSIONS.computeIfAbsent(player,p -> new Session());
        if (id <= session.last) throw new IllegalArgumentException("Stale Mallet request");
        session.last = id;
        if (session.alternate != alternate || session.air != air) {
            session.clear();
            DRAFTS.remove(player);
            session.alternate = alternate;
            session.air = air;
        }
        // A pinned shape refresh repeats absolute handle offsets. A matching refresh
        // must leave the drawn plan usable until its replacement is rendered.
        var displayed = session.offers.displayed();
        boolean box = session.anchor != null && (Tool.buildsBox(session.anchor.result().view().mode())
                || session.anchor.result().view().mode().equals("break"));
        boolean changed = box ? displayed != null && !steps.equals(displayed.shapeOffsets()) : !steps.isEmpty();
        if (changed || displayed != null && (!displayed.hit().equals(hit) || displayed.face() != face
                || displayed.selectedOnly() != selectedOnly)) session.offers.withdrawDisplay();
        Direction looking = session.anchor == null ? player.getDirection() : session.anchor.looking();
        Evaluation result;
        try {
            result = evaluate(player,hit,face,steps,looking,selectedOnly);
        } catch (IllegalStateException | IllegalArgumentException invalid) {
            String mode = ToolItem.held(player).mode(player);
            var strip = Tool.usesSurface(mode) ? session.strip : null;
            var view = new MalletPreview(mode,mode,strip == null ? looking : FaceMotion.positive(strip.along()),
                    0,session.height,strip == null ? 0 : session.rows,strip == null ? 0 : strip.maxRows(),0,0,0,
                    List.of(),List.of(),List.of(hit),Map.of(),Map.of(),Map.of(),ToolItem.creativeBuilding(player),reason(invalid),
                    session.vertices(mode),
                    List.of(),false,session.selectedPositions,List.of(),
                    strip == null ? Map.of() : Map.of(session.extrusionOrigin().hit(),session.axis),null,null,session.stop);
            result = new Evaluation(view,null,null,Map.of(),Set.of(),null,Map.of());
        }
        session.offers.offer(id,new Offer(id,hit.immutable(),face,player.level().getBlockState(hit),
                looking,player.getOffhandItem().getItem(),PreviewBinding.capture(player,id),point,result,selectedOnly,
                box ? List.copyOf(steps) : List.of()));
        session.owner = session.offers.offered().binding();
        return result.view();
    }

    static boolean accept(ServerPlayer player, long id) {
        var session = SESSIONS.get(player);
        if (session == null) return false;
        return session.offers.display(id) != null;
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
            var shown = session == null ? null : session.offers.displayed();
            if (shown == null || session.anchor != anchor || !shown.hit().equals(hit) || shown.face() != face) return WAIT;
            if (session.air && anchor == null && !aimed(player,hit,face,true)) return WAIT;
            if (shown.selectedOnly()) {
                if (session.firstSurface == null || !validAnchor(player,session.firstSurface)) return WAIT;
            } else if (anchor == null ? player.getDirection() != shown.looking() : !validAnchor(player,anchor)) return WAIT;
            session.offers.take(shown.id());
            var result = shown.result();
            if (!result.view().message().isEmpty()) return result.view().message();
            var draft = result.draft();
            String mode = result.view().mode();
            if (anchor == null && (Tool.SKETCHBOOK.modes.contains(mode) || Tool.buildsBox(mode) || mode.equals("circle") || mode.equals("roof") || mode.equals("move")
                    || session.alternate && mode.equals("line"))) return WAIT;
            if (Tool.usesCorners(mode,session.alternate) && !Tool.usesSurface(mode)
                    && (session.corner != null || anchor != null)
                    && (anchor == null || session.corner == null || !validAnchor(player,session.corner))) return WAIT;
            if (draft == null || result.plan() == null && !Tool.capturing(mode)) return WAIT;
            if (mode.equals("line") && !session.alternate && (session.lineGrab != null
                    || session.line.path().vertices().isEmpty() || !session.ownsLine(player) || !session.line.valid(player)
                    || !result.view().vertices().equals(positions(session.line.path().vertices())))) return WAIT;
            if (Tool.usesSurface(mode) && (session.selected.isEmpty()
                    || session.selectionTool != player.getMainHandItem() || session.height != result.view().height()
                    || session.stop != result.view().stop() || !session.effective.equals(draft.original())
                    || session.rows != result.view().fillRows() || session.axis == null
                    || !result.view().arrows().equals(Map.of(session.extrusionOrigin().hit(),session.axis)))) return WAIT;
            ServerLevel level = player.level();
            var item = ToolItem.held(player);
            var context = draft.context();
            if (!item.tool.usesMalletPreview() || item.tier != context.tier() || !item.mode(player).equals(context.mode())
                    || !shown.binding().valid(player,shown.id())
                    || !shown.materialMatches(player)
                    || !level.hasChunkAt(hit) || (session.anchor == null && !ToolTarget.nearby(player,hit)) || !level.mayInteract(player,hit)
                    || level.getBlockState(hit) != shown.support()) return WAIT;
            var engine = BuildService.engine(level);
            var world = new BuildService.World(level,player);
            if (session.alternate && Tool.usesSurface(context.mode())
                    && (!validAnchor(player,session.corner) || !validAnchor(player,session.firstSurface)
                    || !session.selected.equals(boxSources(world,session.corner,session.firstSurface.hit()))))
                throw new IllegalStateException("Box changed. Select again");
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
            if (Tool.capturing(mode)) {
                var first = point(session.corner.hit());
                var last = point(hit);
                if (!draft.original().equals(captureCells(world,first,last)))
                    throw new IllegalStateException("Selection changed. Select again");
                Sketchbook.take(player,new Blueprint(first,last,draft.original()),mode.equals("cut"),result.moveRoofs());
                return "OK";
            }
            if (draft.clip() != null) {
                if (draft.clip() != Sketchbook.current(player)) return WAIT;
                checkCut(world,draft.clip());
            }
            var sources = Tool.usesSurface(context.mode()) || context.mode().equals("move")
                    || draft.clip() != null && draft.clip().cutting()
                    ? draft.original() : Map.<Point,Cell>of();
            // Changed destinations and selected sources are checked by the engine. A stop is read-only.
            if (result.playerPlane() != null
                    && result.playerPlane() != ExtrudeStop.playerPlane(session.axis,player.getBoundingBox()))
                throw new IllegalStateException("Player moved. Select again");
            for (var stop : result.stops()) {
                if (world.space(stop) != Extrusion.Space.SOLID)
                    throw new IllegalStateException("Fill boundary changed. Select again");
            }
            engine.applySelected(player.getUUID(),ToolItem.creativeBuilding(player),world,PlayerMaterials.resolve(player),
                    result.plan(),sources);
            if (draft.clip() != null && draft.clip().cutting()) {
                Sketchbook.clear(player);
                ToolItem.setMode(player,"cut");
            }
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
        if (Tool.SKETCHBOOK.modes.contains(draft.context().mode()) || draft.context().piece() != null || draft.context().mode().equals("move") || draft.context().mode().equals("line")
                || draft.context().mode().equals("roof") || Tool.buildsBox(draft.context().mode()) || Tool.usesSurface(draft.context().mode())) DRAFTS.remove(player);
        else rememberDraft(player,new Draft(draft.context(),draft.size().withoutMove(),draft.facing(),Map.of(),null,BoxTransform.IDENTITY,null));
    }

    private static Map<Point,Cell> captureCells(BuildService.World world, Point first, Point last) {
        var engine = BuildService.engine(world.level());
        return SelectionBox.between(first,last).cells(p -> {
            var pos = BuildService.World.pos(p);
            var player = world.player();
            if (!world.level().hasChunkAt(pos) || !world.level().getWorldBorder().isWithinBounds(pos)
                    || !world.level().mayInteract(player,pos)
                    || player.blockActionRestricted(world.level(),pos,player.gameMode.getGameModeForPlayer()))
                throw new IllegalStateException("Cannot capture protected or unloaded blocks");
            return engine.read(world,p);
        });
    }

    private static void checkCut(BuildService.World world, Sketchbook.Clip clip) {
        if (!clip.cutting()) return;
        var pattern = clip.pattern();
        if (!captureCells(world,pattern.first(),pattern.second()).equals(pattern.cells()))
            throw new IllegalStateException("Cut source changed. Select again");
        for (var roof : clip.roofs().entrySet()) {
            if (!BuildService.engine(world.level()).memberCells(world,roof.getKey()).keySet().equals(roof.getValue()))
                throw new IllegalStateException("Cut roof changed. Select again");
        }
    }

    private static Evaluation evaluate(ServerPlayer player, BlockPos hit, Direction face,
                                       List<BrushPackets.Step> steps, Direction looking, boolean selectedOnly) {
        ServerLevel level = player.level();
        ToolItem item = ToolItem.held(player);
        var session = SESSIONS.get(player);
        if (!item.tool.usesMalletPreview() || !BuildService.canBuild(player) || !level.hasChunkAt(hit)
                || (session.anchor == null && !ToolTarget.nearby(player,hit)) || !level.mayInteract(player,hit))
            throw new IllegalStateException("Building unavailable");
        var engine = BuildService.engine(level);
        String mode = item.mode(player);
        if (session.alternate && !Tool.supportsBoxSelection(mode))
            throw new IllegalArgumentException("This mode has no alternate selection");
        boolean line = mode.equals("line");
        boolean circle = mode.equals("circle");
        boolean cutting = mode.equals("break");
        boolean moving = mode.equals("move");
        boolean paste = mode.equals("paste");
        boolean capture = Tool.capturing(mode);
        Sketchbook.Clip clip = paste ? Sketchbook.current(player) : null;
        BoxTransform transform = BoxTransform.IDENTITY;
        boolean roofing = mode.equals("roof");
        var world = new BuildService.World(level,player);
        var moveRoofs = new HashMap<Piece,Set<Point>>();
        if (!Tool.usesCorners(mode,session.alternate)) session.corner = null;
        if (session.corner != null && !validAnchor(player,session.corner))
            throw new IllegalStateException("First corner changed. Press Escape to cancel");
        if (!line || !session.ownsLine(player)) session.clearLine();
        var path = session.line.path();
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
        boolean place = !capture && !moving && !surface && !edit && !mode.equals("opening") && !mode.equals("break");
        BlockPos origin = mode.equals("rectangle") && session.corner != null ? hit
                : Tool.buildsBox(mode) ? ToolTarget.cornerCell(hit,face,level.getBlockState(hit))
                : place && !session.air ? hit.relative(face) : hit;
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
        if (!moving && !paste && !edit && !placingRoof && !line && !circle && !surface && draft != null && draft.facing() != facing)
            size = size.reorient(draft.facing().getStepX(),draft.facing().getStepZ(),dx,dz);
        String material = null;
        String error = "";
        if (place && !paste && player.getOffhandItem().getItem() instanceof BlockItem block) {
            try {
                material = BuildService.material(block.getBlock());
            } catch (IllegalStateException invalid) {
                error = reason(invalid);
            }
        }
        MalletPlanner.Preview geometry;
        List<BlockPos> guide = List.of();
        boolean solidCube = false;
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
            int x = placingRoof && session.anchor != null ? size.moveX() : 0;
            int z = placingRoof && session.anchor != null ? size.moveZ() : 0;
            for (var step : steps) {
                if (placingRoof && session.anchor != null && step.axis().equals("endX"))
                    x = Math.clamp(x+step.steps(),-30,30);
                else if (placingRoof && session.anchor != null && step.axis().equals("endZ"))
                    z = Math.clamp(z+step.steps(),-30,30);
                else roof = roof.adjust(step.axis(),step.steps(),first,second.offset(x,0,z));
            }
            second = second.offset(x,0,z);
            facing = ROTATIONS.get(roof.rotation());
            geometry = placingRoof ? roof.preview(first,second,material,item.tier,world::blocksPlacement)
                    : RoofEdit.preview(piece,original,roof,world::blocksPlacement);
            size = geometry.resolved();
            if (placingRoof) {
                size = new Settings(size.width(),size.height(),size.length(),size.rise(),x,0,z);
                guide = List.of(session.corner.hit(),hit.offset(x,0,z));
            }
        } else if (capture) {
            if (session.corner != null) {
                var first = point(session.corner.hit());
                var bounds = SelectionBox.between(first,anchor);
                original = captureCells(world,first,anchor);
                if (original.isEmpty()) throw new IllegalStateException("Select at least one block");
                for (var cell : original.values()) {
                    if (cell.piece() != null && cell.piece().roof() != null)
                        moveRoofs.computeIfAbsent(cell.piece(),key -> engine.memberCells(world,key).keySet());
                }
                size = new Settings(bounds.width(),bounds.height(),bounds.length(),0,0,0,0);
            }
            geometry = new MalletPlanner.Preview(mode,size,original.keySet(),Set.of(),Set.of(),
                    Map.of(),Map.of(),null,"");
        } else if (moving || paste) {
            if (moving && session.corner == null) {
                geometry = new MalletPlanner.Preview(mode,Settings.DEFAULT,Set.of(),Set.of(),Set.of(),
                        Map.of(),Map.of(),null,"");
            } else {
                if (session.anchor == null || draft == null) size = Settings.DEFAULT;
                else transform = draft.transform();
                for (var step : steps) {
                    switch (step.axis()) {
                        case "moveX", "moveY", "moveZ" ->
                                size = MalletPlanner.adjust("move",item.tier,size,step.axis(),step.steps());
                        case "turn" -> transform = new BoxTransform(transform.turns()+step.steps(),transform.flip());
                        case "flip" -> transform = new BoxTransform(transform.turns(),Math.floorMod(transform.flip()+step.steps(),4));
                        default -> throw new IllegalArgumentException("Unknown move axis");
                    }
                }
                Point first, last;
                var offset = new Point(size.moveX(),size.moveY(),size.moveZ());
                if (paste) {
                    checkCut(world,clip);
                    first = clip.pattern().first();
                    last = clip.pattern().second();
                    var min = SelectionBox.between(first,last).min();
                    offset = offset.offset(anchor.x()-min.x(),anchor.y()-min.y(),anchor.z()-min.z());
                    arrows = Map.of(origin,face);
                } else {
                    first = point(session.corner.hit());
                    last = anchor;
                    arrows = Map.of(session.corner.hit(),session.corner.face());
                }
                var orient = BoxOrientation.forTransform(transform);
                var box = paste && !clip.cutting()
                        ? MalletPlanner.pasteBox(first,last,clip.pattern().cells(),offset,
                                world::destination,transform,orient)
                        : MalletPlanner.moveBox(first,last,offset,p -> engine.read(world,p),world::destination,
                                key -> moveRoofs.computeIfAbsent(key,k -> engine.memberCells(world,k).keySet()),
                                transform,orient);
                original = box.sources();
                guide = positions(box.replacements());
                geometry = box.preview();
                // Paste offsets in the HUD are relative to the target, never to the original world.
                var dims = geometry.resolved();
                size = new Settings(dims.width(),dims.height(),dims.length(),transform.turns()+4*transform.flip(),
                        size.moveX(),size.moveY(),size.moveZ());
            }
        } else if (cutting && session.corner != null) {
            var start = session.corner.hit();
            if (session.anchor == null && !steps.isEmpty()) throw new IllegalArgumentException("Pin the selection first");
            var adjusted = CubeFrame.between(start,hit).adjusted(steps);
            if (adjusted.solid()) throw new IllegalArgumentException("Break has no fill setting");
            var bounds = adjusted.frame();
            guide = List.of(bounds.low(),bounds.high());
            geometry = MalletPlanner.box(point(bounds.low()),point(bounds.high()),item.tier,p -> engine.read(world,p));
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
            if (session.alternate) {
                if (session.corner == null) guide = List.of(hit);
                else if (session.selected.isEmpty()) candidate = boxSources(world,session.corner,hit);
            } else if (!selectedOnly) {
                try {
                    candidate = session.surfaces.hover(world,point(hit),normal(face),player.tickCount);
                } catch (IllegalStateException invalid) {
                    // An oversized neighbor must not disable the existing selection.
                    if (session.selected.isEmpty()) error = reason(invalid);
                }
            }
            var first = session.extrusionOrigin();
            var axis = session.axis != null ? session.axis : first == null ? face : first.face();
            if (session.axis != null || !candidate.isEmpty())
                arrows = Map.of(first == null ? hit : first.hit(),axis);
            if (session.stop.manualDistance()) {
                geometry = Extrusion.placement(session.effective,normal(axis),session.height,world::blocksPlacement);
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
            int x = session.anchor == null ? 0 : size.moveX();
            int z = session.anchor == null ? 0 : size.moveZ();
            for (var step : steps) {
                switch (step.axis()) {
                    case "radius" -> radius = Math.clamp((long)radius + step.steps(),1,CirclePlanner.MAX_RADIUS);
                    case "circleX" -> x = Math.clamp(x+step.steps(),-30,30);
                    case "circleZ" -> z = Math.clamp(z+step.steps(),-30,30);
                    default -> throw new IllegalArgumentException("Invalid Circle handle");
                }
            }
            geometry = CirclePlanner.build(anchor.offset(x,0,z),radius,material,item.tier,world::blocksPlacement);
            size = new Settings(radius,1,1,0,x,0,z);
            guide = List.of(origin.offset(x,0,z).immutable());
        } else if (Tool.buildsBox(mode)) {
            boolean rectangle = mode.equals("rectangle");
            var first = session.corner == null ? origin : session.firstCell();
            var end = origin;
            if (rectangle && session.anchor != null) {
                var plane = session.rectangle();
                var frame = RectangleFrame.between(plane,origin).adjusted(steps);
                boolean highU = first.get(plane.u()) > origin.get(plane.u());
                boolean highV = first.get(plane.v()) > origin.get(plane.v());
                first = frame.corner(highU,highV);
                end = frame.corner(!highU,!highV);
            } else if (!rectangle && session.anchor != null) {
                var adjusted = CubeFrame.between(first,origin).adjusted(steps);
                solidCube = adjusted.solid();
                end = adjusted.frame().corner(first,origin,true);
                first = adjusted.frame().corner(first,origin,false);
            } else if (!steps.isEmpty()) {
                throw new IllegalArgumentException("Lock both corners before adjusting");
            }
            var box = SelectionBox.between(point(first),point(end));
            geometry = rectangle ? MalletPlanner.rectangle(box,material,item.tier,world::blocksPlacement)
                    : MalletPlanner.cube(box,solidCube,material,item.tier,world::blocksPlacement);
            size = geometry.resolved();
            guide = first.equals(end) ? List.of(first) : List.of(first,end);
        } else if (line && session.alternate) {
            var first = session.corner;
            var start = first == null ? anchor : point(first.hit().relative(first.face()));
            geometry = MalletPlanner.outline(SelectionBox.between(start,anchor),material,item.tier,world::blocksPlacement);
            size = geometry.resolved();
        } else if (line) {
            if (!session.line.valid(player)) throw new IllegalStateException("Outline support changed. Press Escape to back up");
            if (session.lineGrab != null)
                path = session.line.drag(player,session.lineGrab,anchor,face,session.air).path();
            closing = path.closes(anchor);
            geometry = PathPlanner.build(path.base(anchor,item.tier),1,material,item.tier,world::blocksPlacement);
        } else {
            // Resolve dimensions and the final adjusted shape against one server-thread snapshot.
            var cells = new HashMap<>(original);
            java.util.function.Function<Point,Cell> read = point ->
                    cells.computeIfAbsent(point,world::destination);
            geometry = MalletPlanner.preview(mode,anchor,dx,dz,material,item.tier,size,original.keySet(),read,world::blocksPlacement);
            if (!steps.isEmpty()) {
                size = geometry.resolved();
                for (var step : steps)
                    size = adjust(geometry.shape(),item.tier,size,step.axis(),step.steps(),looking,edit);
                geometry = MalletPlanner.preview(mode,anchor,dx,dz,material,item.tier,size,original.keySet(),read,world::blocksPlacement);
            }
        }
        // Retain only the exact source cells used by this offer for the commit check.
        var next = new Draft(context,size,facing,surface ? session.effective : Map.copyOf(original),roof,transform,clip);
        rememberDraft(player,next);
        if (error.isEmpty()) error = geometry.error();
        Plan plan = geometry.plan();
        boolean construction = item.tool == Tool.MALLET && !moving && !cutting && !geometry.placements().isEmpty();
        if (plan != null && !construction) plan = PlacementCover.capture(world,plan);
        // Only the historical wall, floor and edit fixtures still create legacy shape records.
        if (plan != null && (Tool.MALLET.modes.contains(mode) || paste)) plan = plan.roofsOnly();
        var quote = PreviewService.prepare(world,item,
                new PreviewService.Proposal(plan,geometry.blocked(),geometry.costs(),error,construction));
        Map<Point,String> placements = geometry.placements();
        var removed = new LinkedHashSet<>(geometry.removed());
        if (construction && plan != null) {
            // Display only accepted destinations. A cleared plant mate is a removal,
            // but connection changes and retained roof tags are not new placements.
            placements = new LinkedHashMap<>();
            if (quote.plan() == null) removed.clear();
            else for (var change : quote.plan().changes()) {
                if (change.after().equals(EMPTY) || change.after().block().startsWith(PLANT))
                    removed.add(change.point());
                else if (geometry.placements().containsKey(change.point())
                        && !change.before().block().equals(change.after().block()))
                    placements.put(change.point(),change.after().block());
            }
        } else if (quote.plan() != null && quote.plan() != geometry.plan()) {
            // Include any reshaped neighbors without losing the planner's obstructed destinations.
            placements = new LinkedHashMap<>(placements);
            for (var change : quote.plan().changes()) {
                if (change.after().equals(EMPTY) || change.after().block().startsWith(PLANT))
                    removed.add(change.point());
                else placements.put(change.point(),change.after().block());
            }
        }
        var s = moving || paste || circle || placingRoof ? size : geometry.resolved();
        // The first Move target is a selection hint. Its extension list is reserved for displaced blocks.
        var selection = (moving || capture) && session.corner == null ? List.of(hit)
                : moving || capture || paste ? positions(original.keySet()) : session.selectedPositions;
        // Keep Roof as the authoritative tool mode. The client uses the edit gesture for saved pieces.
        // Outline's footprint merges shared corners and retraced blocks. Measure the live segment separately.
        int length = line && !session.alternate ? path.segmentBlocks(anchor) : s.length();
        int rise = solidCube ? 1 : s.rise();
        // Already selected rows cannot be added again, even when the strip hides them.
        List<BlockPos> hover = candidate.isEmpty() ? List.of()
                : session.alternate ? positions(candidate.keySet()) : session.surfaces.positionsExcept(session.selected);
        if (session.strip != null) {
            facing = FaceMotion.positive(session.strip.along());
            length = session.rows;
            rise = session.strip.maxRows();
        }
        var view = new MalletPreview(edit ? "edit" : mode,paste ? "paste" : geometry.shape(),facing,s.width(),
                surface ? session.height : s.height(),length,rise,
                s.moveX(),s.moveY(),s.moveZ(),positions(geometry.footprint()),positions(removed),
                positions(quote.blocked()),placements,quote.costs(),quote.stock(),ToolItem.creativeBuilding(player),quote.message(),
                Tool.buildsBox(mode) && session.corner != null ? List.of(guide.getFirst()) :
                        line && !session.alternate ? positions(path.vertices()) : session.vertices(mode),
                guide,closing,selection,hover,arrows,roof,null,surface ? session.stop : ExtrudeStop.MANUAL);
        return new Evaluation(view,quote.plan(),next,candidate,stops,playerPlane,Map.copyOf(moveRoofs));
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
}
