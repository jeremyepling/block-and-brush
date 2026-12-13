package net.j40climb.mallet;

import java.util.*;
import java.util.function.Predicate;
import net.j40climb.mallet.BrushPackets.Request;
import net.j40climb.mallet.brush.*;
import net.j40climb.mallet.edit.*;
import net.j40climb.mallet.storage.Materials;
import net.j40climb.mallet.storage.PlayerMaterials;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import static net.j40climb.mallet.edit.Plan.*;

/** All entry points run on the logical server. Sessions never own blocks or inventory. */
final class BrushService {
    private static final Map<ServerPlayer,Session> SESSIONS = new WeakHashMap<>();
    private static final Map<ServerPlayer,Integer> LAST_AIM = new WeakHashMap<>();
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
        boolean automaticMix;
        Plan plan;

        Session(ServerLevel level, ItemStack brush) {
            this.dimension = level.dimension().identifier().toString();
            this.brush = brush;
        }
    }

    static boolean leaveLevel(ServerPlayer player) {
        LAST_AIM.remove(player);
        return SESSIONS.remove(player) != null;
    }

    static void clear(ServerPlayer player) {
        if (leaveLevel(player)) BrushNetwork.preview(player,null);
    }

    static void click(ServerPlayer player, BlockPos hit, Direction face) {
        handle(player,new Request("click",0,null,hit,face));
    }

    static List<BlockPos> outline(ServerPlayer player) {
        Session s = SESSIONS.get(player);
        if (s == null || s.selection == null || !s.next.isEmpty()) return List.of();
        return positions(s.selection);
    }

    private static List<BlockPos> positions(BrushSelection selection) {
        return selection.cells().keySet().stream().map(BrushService::pos).toList();
    }

    /** Hover respects a saved Single mode without creating a session or acknowledging a preview. */
    private static void hover(ServerPlayer player, Request request) {
        if (request.id() <= 0 || request.target() == null || player.isSpectator() || !player.isAlive()
                || !(player.getMainHandItem().getItem() instanceof ToolItem item) || item.tool != Tool.BRUSH) return;
        int now = player.tickCount;
        Integer last = LAST_AIM.get(player);
        if (last != null && now - last < 3 && now >= last) return;
        LAST_AIM.put(player,now);
        var hit = ToolTarget.pick(player);
        if (hit == null || !hit.getBlockPos().equals(request.target()) || hit.getDirection() != request.face()) return;
        ServerLevel level = player.level();
        Session current = SESSIONS.get(player);
        if (current != null && (current.brush != player.getMainHandItem()
                || !current.dimension.equals(level.dimension().identifier().toString()))) current = null;
        if (current != null && current.next.isEmpty() && current.selection != null) return;
        var brush = new BrushService(player,level,item,current);
        List<BlockPos> cells;
        try {
            var p = new Point(request.target().getX(),request.target().getY(),request.target().getZ());
            Direction face = request.face();
            String kind = current == null ? "" : current.next;
            if (kind.equals("rectangle") && current.corner == null) return;
            var selected = brush.resolve(p,new Point(face.getStepX(),face.getStepY(),face.getStepZ()),
                    brush.read(p),kind,item.mode(player,brush.preset()));
            cells = positions(selected);
        } catch (IllegalArgumentException | IllegalStateException invalid) {
            // Unsupported or oversized surfaces have no selectable outline.
            cells = List.of();
        }
        BrushNetwork.reply(player,new BrushPackets.Result(null,request.id(),cells));
    }

    static void packet(ServerPlayer player, Request request) {
        if (request.action().equals("click")) return;
        if (request.action().equals("toggle") && request.target() == null) return;
        Session active = SESSIONS.get(player);
        if ((request.action().equals("confirm") || request.action().equals("apply"))
                && (active == null || request.id() != active.revision || request.target() != null)) return;
        // An existing selection owns the editor even if the crosshair has moved to another face or air.
        if (request.action().equals("open") && active != null && active.selection != null && active.next.isEmpty()
                && active.brush == player.getMainHandItem()) {
            handle(player,new Request("edit",request.id(),null,null,null));
            return;
        }
        if (request.action().equals("open") && request.target() == null) return;
        if (request.action().equals("cancel")) {
            Session current = SESSIONS.get(player);
            if (current == null || request.id() < current.start || request.id() > current.revision) return;
        }
        if (request.action().equals("swatch")) {
            swatch(player, request);
            return;
        }
        if (request.action().equals("hover")) {
            hover(player,request);
            return;
        }
        if (request.target() != null) {
            var block = ToolTarget.pick(player);
            if (block == null || !block.getBlockPos().equals(request.target()) || block.getDirection() != request.face()) {
                ToolItem.feedback(player, "Aim directly at the surface");
                return;
            }
        }
        handle(player,request);
    }

    /** A picker trial only renders. It never replaces the acknowledged plan or changes a preset. */
    private static void swatch(ServerPlayer player, Request request) {
        Session s = SESSIONS.get(player);
        if (s == null || s.revision != request.id() || s.selection == null || !s.next.isEmpty()
                || request.settings() == null || request.target() != null || !player.isAlive() || player.isSpectator()
                || !player.getAbilities().mayBuild || s.brush != player.getMainHandItem()
                || !(s.brush.getItem() instanceof ToolItem item) || item.tool != Tool.BRUSH) return;
        ServerLevel level = player.level();
        if (!s.dimension.equals(level.dimension().identifier().toString())) return;
        var brush = new BrushService(player, level, item, s);
        var blocks = new LinkedHashMap<Point,String>();
        try {
            var candidate = brush.resolveMix(request.settings());
            var trial = brush.plan(candidate);
            if (trial != null) for (var change : trial.changes()) blocks.put(change.point(), change.after().block());
        } catch (IllegalStateException | IllegalArgumentException invalid) {
            return;
        }
        // Echo the requested settings so the client can match the pointer even after automatic resampling.
        var view = new BrushPreview(s.revision, "", request.settings(), blocks, Map.of(), Map.of(),
                player.isCreative(), "", false);
        BrushNetwork.reply(player, new BrushPackets.Result(view, BrushPackets.SWATCH, List.of()));
    }

    private static void handle(ServerPlayer player, Request request) {
        try {
            if (request.action().equals("seen")) {
                Session s = SESSIONS.get(player);
                if (s != null && request.id() == s.revision) s.seen = request.id();
                return;
            }
            BrushNetwork.preview(player,respond(player,request));
        } catch (IllegalStateException | IllegalArgumentException error) {
            // A failed pick (for example an unsupported sample) must not discard the selected surfaces.
            if (!request.action().equals("sample") && !request.action().equals("toggle")) clear(player);
            ToolItem.feedback(player, Objects.toString(error.getMessage(),"Invalid brush request"));
        }
    }

    /** Stock or refund space can change after preview. Reopen the same draft with current balances. */
    static BrushPreview respond(ServerPlayer player, Request request) {
        try {
            return dispatch(player,request);
        } catch (Materials.Shortage shortage) {
            return dispatch(player,new Request("edit",request.id(),null,null,null));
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
            if (!Set.of("sample","click","toggle","open").contains(action))
                throw new IllegalStateException("Invalid aim");
            if ((action.equals("click") || action.equals("open")) && session.selection != null && session.next.isEmpty())
                return preview(true);
            return select(request);
        }
        switch (action) {
            case "rectangle", "piece", "surface", "single", "sample" -> {
                session.next = action;
                session.corner = null;
                String prompt = switch (action) {
                    case "rectangle" -> "Mark the first corner";
                    case "piece" -> "Right-click to select a Mallet build";
                    default -> "Right-click to select · " + action;
                };
                ToolItem.feedback(player, prompt);
                return session.selection == null ? null : selectionOnly();
            }
        }
        if (session.selection == null) throw new IllegalStateException("Select a surface first");
        switch (action) {
            case "apply" -> { return apply(request.id()); }
            case "confirm" -> {
                if (session.seen != request.id()) throw new IllegalStateException("Inspect the latest preview before painting");
                return apply(request.id());
            }
            case "edit" -> {
                session.next = "";
                session.corner = null;
                return preview(true);
            }
            case "update", "keep" -> {
                if (request.settings() != null) {
                    BrushSettings next = resolveMix(request.settings());
                    if (!next.mix().equals(session.settings.mix()) && !resamplesAnchor(request.settings()))
                        session.automaticMix = false;
                    session.settings = next;
                }
                if (action.equals("keep")) {
                    session.automaticMix = false;
                    BrushMemory.save(session.brush,session.settings);
                    ToolItem.rememberMode(player,session.settings.mode());
                    ToolItem.feedback(player, "Saved to this Paintbrush");
                }
            }
            case "reset" -> {
                BrushMemory.save(session.brush,null);
                session.settings = defaults(first(),false);
            }
            case "recall" -> {
                var previous = recall(first());
                if (previous == null) {
                    ToolItem.feedback(player, "No saved treatment for this piece");
                } else {
                    session.automaticMix = false;
                    session.settings = previous;
                }
            }
            default -> throw new IllegalStateException("Unknown Paintbrush action");
        }
        return preview(false);
    }

    private void validate(BrushSettings s) {
        for (String id : s.mix()) {
            if (!Pigments.supports(id, player.isCreative())) throw new IllegalStateException("Unsupported material " + id);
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

    // A Creative preset can travel with the brush or piece into Survival. Leave it
    // stored, but never open an uneditable preview with unavailable materials.
    private BrushSettings usable(BrushSettings stored) {
        if (stored == null || player.isCreative()) return stored;
        return stored.mix().stream().allMatch(Pigments::supports) ? stored : null;
    }

    private BrushSettings recall(Cell c) {
        return c.piece() == null ? null : usable(engine.treatment(c.piece().id()));
    }

    private BrushSettings preset() {
        return usable(BrushMemory.read(player.getMainHandItem()));
    }

    private BrushSettings defaults(Cell c, boolean sample) {
        String mode = tool.mode(player);
        if (sample || mode.equals("sample")) mode = "texture";
        String base = Pigments.base(c.block());
        var offhand = player.getOffhandItem().getItem();
        if (!sample && offhand instanceof BlockItem block) {
            String id = BuiltInRegistries.BLOCK.getKey(block.getBlock()).toString();
            if (Pigments.supports(id, player.isCreative())) base = id;
        }
        boolean singleColor = mode.equals("single") || mode.equals("depth") || mode.equals("paint") && !player.isCreative();
        session.automaticMix = player.isCreative() && !singleColor;
        var mix = singleColor ? List.of(base)
                : Pigments.mix(base, Set.of(), session.selection.cells().size(), player.isCreative());
        return BrushSettings.defaults(mode,mix,level.getGameTime());
    }

    private BrushPreview select(Request request) {
        var hit = request.target();
        if (!level.isInWorldBounds(hit) || !level.hasChunkAt(hit) || !ToolTarget.nearby(player,hit)
                || !level.getWorldBorder().isWithinBounds(hit))
            throw new IllegalStateException("Aim at a nearby loaded block");
        Point p = new Point(hit.getX(),hit.getY(),hit.getZ());
        Direction side = request.face();
        Point face = new Point(side.getStepX(),side.getStepY(),side.getStepZ());
        Cell c = engine.read(world,p);
        if (c.equals(EMPTY)) throw new IllegalStateException("Aim at a building block");
        boolean toggle = request.action().equals("toggle");
        String kind = switch (request.action()) {
            case "click", "open", "toggle" -> session.next;
            default -> request.action();
        };
        var preset = preset();
        String mode = tool.mode(player,preset);
        boolean sample = kind.equals("sample") || !toggle && kind.isEmpty() && mode.equals("sample");
        boolean extending = session.selection != null && toggle && kind.isEmpty();
        if (kind.equals("rectangle") && session.corner == null) {
            session.corner = p;
            session.cornerCell = c;
            session.face = face;
            session.selection = null;
            session.plan = null;
            ToolItem.feedback(player, "Mark the opposite corner on this face");
            return null;
        }
        if (extending && session.selection.cells().containsKey(p)) {
            session.selection = session.selection.deselect(p).orElse(null);
            if (session.selection == null) {
                // Keep the session range for another click already in transit. Retire the
                // old plan immediately so its revision cannot paint the next selection.
                session.plan = null;
                session.settings = null;
                session.seen = 0;
                session.revision = ++sequence;
                return null;
            }
        } else if (!sample || session.selection == null) {
            BrushSelection selected = resolve(p,face,c,kind,mode);
            session.selection = extending ? session.selection.plus(selected) : selected;
        }
        session.next = "";
        session.corner = null;
        if (extending) {
            if (session.automaticMix && player.isCreative())
                session.settings = session.settings.resample(session.selection.cells().size());
        } else {
            session.automaticMix = false;
            var remembered = recall(c);
            if (sample && remembered != null) session.settings = remembered;
            else if (!sample && preset != null && preset.mode().equals(mode)) session.settings = preset;
            else if (!sample && remembered != null && remembered.mode().equals(mode)
                    && player.getOffhandItem().isEmpty()) session.settings = remembered;
            else session.settings = defaults(c,sample);
        }
        return toggle && !sample ? selectionOnly() : preview(true);
    }

    /** Share exactly the same piece, connected-face and rectangle rules between hover and use. */
    private BrushSelection resolve(Point p, Point face, Cell c, String kind, String mode) {
        if (c.equals(EMPTY)) throw new IllegalStateException("Aim at a building block");
        Predicate<Point> visible = q -> !solid(q.offset(face.x(),face.y(),face.z()));
        BrushSelection selected;
        if (kind.equals("rectangle")) {
            if (!face.equals(session.face)) throw new IllegalStateException("Choose the same face");
            if (!session.cornerCell.equals(candidate(session.corner)))
                throw new IllegalStateException("First corner changed. Mark the rectangle again");
            selected = BrushSelection.rectangle(session.corner,p,face,this::candidate,visible);
        } else if (kind.equals("single") || kind.isEmpty() && mode.equals("single")) {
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
        return selected;
    }

    private Cell candidate(Point p) {
        if (!ToolTarget.nearby(player,pos(p))) return null;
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

    // Replacing just the anchor refreshes automatic shades. Other edits make a hand-picked mix.
    private boolean resamplesAnchor(BrushSettings next) {
        var before = session.settings.mix();
        return session.automaticMix && player.isCreative() && before.size() == next.mix().size()
                && !before.getFirst().equals(next.mix().getFirst())
                && before.subList(1, before.size()).equals(next.mix().subList(1, before.size()));
    }

    private BrushSettings resolveMix(BrushSettings next) {
        validate(next);
        return resamplesAnchor(next) ? next.resample(session.selection.cells().size()) : next;
    }

    private Plan plan(BrushSettings settings) {
        var selection = session.selection;
        validate(settings);
        selection.check(this::read);
        var colors = Patterns.paint(selection.cells(),selection.normals(),settings,this::solid,
                this::terrain, p -> loaded(pos(p)) && level.canSeeSky(pos(p)));
        var proposed = DepthPlanner.apply(selection.cells(),selection.normals(),colors,settings,level);
        return Planner.paint(settings.mode(),selection.cells(),proposed).orElse(null);
    }

    private String label() {
        return session.selection.label()+" · "+session.selection.cells().size()+" blocks";
    }

    /** A selection has an outline but no rendered replacement, charge or confirmable plan. */
    private BrushPreview selectionOnly() {
        session.plan = null;
        session.revision = ++sequence;
        return new BrushPreview(session.revision,label(),session.settings,Map.of(),Map.of(),Map.of(),
                player.isCreative(),"",false);
    }

    private BrushPreview preview(boolean open) {
        var materials = PlayerMaterials.resolve(player);
        Map<Point,String> blocks = new LinkedHashMap<>();
        Map<String,Integer> costs = Map.of();
        String message = "";
        session.plan = null;
        try {
            session.plan = plan(session.settings);
            if (session.plan == null) message = "No changes";
            else {
                costs = session.plan.costs();
                for (var c : session.plan.changes()) blocks.put(c.point(),c.after().block());
                tool.tier.check(blocks.size());
                world.validate(session.plan);
                if (!player.isCreative()) materials.check(costs);
            }
        } catch (Materials.Shortage shortage) {
            // Keep the exact plan and seed so freeing a slot doesn't require a new stroke.
            message = shortage.getMessage();
        } catch (IllegalStateException invalid) {
            message = invalid.getMessage();
            session.plan = null;
        }
        session.revision = ++sequence;
        return new BrushPreview(session.revision,label(),session.settings,blocks,costs,
                BrushStock.visible(materials.stock(),costs,player.isCreative(),WorkshopStates.shapes(7)),
                player.isCreative(),message,open);
    }

    private BrushPreview apply(long id) {
        if (session.plan == null || id == 0 || session.revision != id || !session.next.isEmpty())
            throw new IllegalStateException("Inspect the latest preview before painting");
        Plan confirmed = session.plan;
        if (!confirmed.equals(plan(session.settings))) throw new IllegalStateException("The surface changed. Select again");
        tool.tier.check(confirmed.changes().size());
        Map<UUID,BrushSettings> treatments = new HashMap<>();
        for (var change : confirmed.changes()) {
            var piece = change.before().piece();
            if (piece != null) treatments.put(piece.id(),session.settings);
        }
        engine.apply(player.getUUID(),player.isCreative(),world,PlayerMaterials.resolve(player),confirmed,treatments);
        SESSIONS.remove(player);
        return null;
    }
}
