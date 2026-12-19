package net.j40climb.mallet;

import java.util.*;
import net.j40climb.mallet.BrushPackets.Request;
import net.j40climb.mallet.brush.*;
import net.j40climb.mallet.brush.StrokePalettes.Draft;
import net.j40climb.mallet.edit.*;
import net.j40climb.mallet.storage.Materials;
import net.j40climb.mallet.storage.PlayerMaterials;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import static net.j40climb.mallet.BuildService.World.positions;
import static net.j40climb.mallet.edit.Plan.*;

/** All entry points run on the logical server. Sessions never own blocks or inventory. */
final class BrushService {
    private static final Map<ServerPlayer,Session> SESSIONS = new WeakHashMap<>();
    private static final Map<ServerPlayer,Integer> LAST_AIM = new WeakHashMap<>();
    private static final Map<ServerLevel,Map<UUID,SurfaceSamples>> SAMPLES = new WeakHashMap<>();
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(BrushService.class);
    private static long sequence;
    private static final Map<ServerPlayer,SurfaceFinder> HOVERS = new WeakHashMap<>();
    // Unsaved tweaks live only with this physical stack. Save Mix also persists across reloads.
    private static final Map<ItemStack,Map<String,BrushSettings>> MIXES = new WeakHashMap<>();

    private static final class Session {
        final String dimension;
        final ItemStack brush;
        final long start = ++sequence;
        long revision, seen;
        Point anchor;
        BrushSelection selection;
        Set<BrushSettings.Shape> shapes = Set.of();
        BrushSettings settings;
        final StrokePalettes palettes = new StrokePalettes();
        boolean automaticMix;
        Plan plan;
        PreviewBinding<ItemStack> binding;

        Session(ServerLevel level, ItemStack brush) {
            this.dimension = level.dimension().identifier().toString();
            this.brush = brush;
        }
    }

    static void tick(ServerPlayer player) {
        var session = SESSIONS.get(player);
        if (session != null && session.binding != null && !session.binding.valid(player,session.revision))
            leaveLevel(player);
    }

    static boolean leaveLevel(ServerPlayer player) {
        LAST_AIM.remove(player);
        HOVERS.remove(player);
        return SESSIONS.remove(player) != null;
    }

    static void clear(ServerPlayer player) {
        if (leaveLevel(player)) BrushNetwork.preview(player,null);
    }

    static void switchMode(ServerPlayer player, String mode) {
        Session s = SESSIONS.get(player);
        if (s == null) { BrushNetwork.preview(player,null); return; }
        if (s.brush != player.getMainHandItem() || !s.dimension.equals(player.level().dimension().identifier().toString())
                || s.selection == null) {
            clear(player);
            return;
        }
        ServerLevel level = player.level();
        var service = new BrushService(player,level,ToolItem.held(player),s);
        service.resolveMode(mode,true);
        BrushNetwork.preview(player,service.preview(false));
    }

    private void remember() {
        var settings = session.settings;
        MIXES.computeIfAbsent(session.brush,key -> new HashMap<>()).put(settings.wheelMode(),settings);
        ToolItem.rememberMode(player,settings.wheelMode());
    }

    private SurfaceSamples samples() {
        return SAMPLES.computeIfAbsent(level,k -> new WeakHashMap<>()).computeIfAbsent(player.getUUID(),
                id -> SurfaceSamples.forPlayer(BuildService.journal(level).path(),id));
    }

    static void forgetSamplesForTest(ServerPlayer player) {
        var history = SAMPLES.get(player.level());
        if (history != null) history.remove(player.getUUID());
    }

    private BrushSettings pinned(String mode) {
        return usable(BrushMemory.locked(session.brush,mode));
    }

    private void setDraft(Draft draft) {
        session.settings = draft.settings().forTargets(session.shapes);
        session.automaticMix = draft.automatic();
        session.palettes.put(session.settings,session.automaticMix);
    }

    private void resolveMode(String mode, boolean sampleSurface) {
        var cells = session.selection.cells();
        Point anchor = cells.containsKey(session.anchor) ? session.anchor : cells.keySet().iterator().next();
        session.anchor = anchor;
        var source = cells.get(anchor);
        var lock = pinned(mode);
        var fallback = forMode(mode,source,lock,sampleSurface);
        setDraft(session.palettes.resolve(fallback,lock,() -> {
            try {
                return samples().find(anchor,session.selection.normals().get(anchor),mode,source.block());
            } catch (RuntimeException error) {
                LOG.warn("Skipping unreadable Paintbrush history",error);
                return null;
            }
        },sampleSurface ? source.block() : null,cells.size(),player.isCreative()));
    }

    private void saveSample(Map<Point,String> painted) {
        var settings = session.settings;
        String mode = settings.wheelMode();
        if (pinned(mode) != null) return;
        try {
            samples().remember(session.selection.filtered(settings.shape()),mode,new SurfaceSamples.Sample(settings.mix(),session.automaticMix),painted);
        } catch (RuntimeException error) {
            // A failed history write must never turn a committed edit into a failed request.
            LOG.warn("Could not save Paintbrush history",error);
        }
    }

    private Draft forMode(String mode, Cell source, BrushSettings lock, boolean sampleSurface) {
        var recent = usable(MIXES.getOrDefault(session.brush,Map.of()).get(mode));
        if (recent != null) return new Draft(recent,false);
        var saved = usable(BrushMemory.read(session.brush,mode));
        if (saved != null) return new Draft(saved,false);
        if (lock != null) return new Draft(lock,false);
        if (sampleSurface)
            return new Draft(BrushSettings.defaults(mode,List.of(sampleId(mode,source.block())),level.getGameTime()),false);
        var remembered = recall(source);
        if (remembered != null && remembered.wheelMode().equals(mode) && player.getOffhandItem().isEmpty())
            return new Draft(remembered,false);
        return defaults(source,mode,false);
    }

    static void click(ServerPlayer player, BlockPos hit, Direction face) {
        handle(player,new Request("click",0,null,hit,face));
    }

    static List<BlockPos> outline(ServerPlayer player) {
        Session s = SESSIONS.get(player);
        if (s == null || s.selection == null) return List.of();
        return positions(s.selection.cells().keySet());
    }

    /** A hover never creates a selection or acknowledges an edit. */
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

        List<BlockPos> cells;
        String mode = "";
        try {
            var brush = new BrushService(player,level,item,current);
            var p = new Point(request.target().getX(),request.target().getY(),request.target().getZ());
            Direction face = request.face();
            if (current != null && current.selection != null && current.selection.cells().containsKey(p)) return;
            mode = current != null && current.settings != null ? current.settings.wheelMode() : item.mode(player,brush.preset());
            var normal = new Point(face.getStepX(),face.getStepY(),face.getStepZ());
            // Defer stroke groups and normals to the click. Hover needs only the outline.
            var finder = HOVERS.computeIfAbsent(player,key -> new SurfaceFinder());
            finder.hover(brush.world,p,normal,now);
            cells = finder.positions();
        } catch (JournalAccess.Unavailable error) {
            if (error.firstAttempt) ToolItem.feedback(player,error.getMessage());
            cells = List.of();
        } catch (IllegalArgumentException | IllegalStateException invalid) {
            // Unsupported or oversized surfaces have no selectable outline.
            cells = List.of();
        }
        BrushNetwork.reply(player,new BrushPackets.Result(null,request.id(),cells,mode));
    }

    // A rejected click must retire the pending input while retaining any earlier selection.
    private static void restore(ServerPlayer player) {
        var s = SESSIONS.get(player);
        if (s == null || s.selection == null || s.brush != player.getMainHandItem()
                || !s.dimension.equals(player.level().dimension().identifier().toString())) {
            BrushNetwork.preview(player,null);
            return;
        }
        ServerLevel level = player.level();
        var service = new BrushService(player,level,ToolItem.held(player),s);
        BrushNetwork.preview(player,service.preview(false));
    }

    static void packet(ServerPlayer player, Request request) {
        if (request.action().equals("click")) return;
        if (request.action().equals("toggle") && request.target() == null) return;
        Session active = SESSIONS.get(player);
        if ((request.action().equals("confirm") || request.action().equals("apply"))
                && (active == null || request.id() != active.revision || request.target() != null)) {
            restore(player);
            return;
        }
        // An existing selection owns the editor even if the crosshair has moved to another face or air.
        if (request.action().equals("open") && active != null && active.selection != null
                && active.brush == player.getMainHandItem()) {
            handle(player,new Request("edit",request.id(),null,null,null));
            return;
        }
        if (request.action().equals("open") && request.target() == null) return;
        if (request.action().equals("cancel")) {
            Session current = SESSIONS.get(player);
            if (current == null || request.id() < current.start || request.id() > current.revision) {
                if (current == null) BrushNetwork.preview(player,null);
                return;
            }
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
                restore(player);
                ToolItem.feedback(player, "Aim directly at the surface");
                return;
            }
        }
        handle(player,request);
    }

    /** A picker trial only renders. It never replaces the acknowledged plan or changes a preset. */
    private static void swatch(ServerPlayer player, Request request) {
        Session s = SESSIONS.get(player);
        if (s == null || s.revision != request.id() || s.selection == null
                || request.settings() == null || request.target() != null || !player.isAlive() || player.isSpectator()
                || !player.getAbilities().mayBuild || s.brush != player.getMainHandItem()
                || !(s.brush.getItem() instanceof ToolItem item) || item.tool != Tool.BRUSH) return;
        ServerLevel level = player.level();
        if (!s.dimension.equals(level.dimension().identifier().toString())) return;
        var blocks = new LinkedHashMap<Point,String>();
        try {
            var brush = new BrushService(player, level, item, s);
            var candidate = brush.editDraft(request.settings(),false).settings();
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
            if (request.action().equals("sample") || request.action().equals("toggle")) restore(player);
            else clear(player);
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
        world = BuildService.World.brush(level,player);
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
            if ((action.equals("click") || action.equals("open")) && session.selection != null)
                return preview(true);
            return select(request);
        }
        if (session.selection == null) throw new IllegalStateException("Select a surface first");
        switch (action) {
            case "apply" -> { return apply(request.id()); }
            case "confirm" -> {
                if (session.seen != request.id()) throw new IllegalStateException("Inspect the latest preview before painting");
                return apply(request.id());
            }
            case "edit" -> { return preview(true); }
            case "load" -> {
                // Bypass the last-used mix, automatic sample and surface history on explicit recall.
                String mode = session.settings.wheelMode();
                var saved = usable(BrushMemory.read(session.brush,mode));
                if (request.id() != session.revision || saved == null) return preview(false);
                validate(saved);
                setDraft(new Draft(saved,false));
                refreshLock(mode);
            }
            case "lock", "unlock" -> {
                if (request.id() != session.revision) throw new IllegalStateException("Refresh the palette first");
                BrushMemory.lock(session.brush,session.settings,action.equals("lock"));
                player.inventoryMenu.broadcastChanges();
                setDraft(new Draft(session.settings,false));
            }
            case "update", "keep", "remix" -> {
                if (request.settings() != null) {
                    var requested = request.settings();
                    var before = session.settings;
                    String mode = requested.wheelMode();
                    boolean switching = !mode.equals(before.wheelMode());
                    var lock = pinned(mode);
                    if (switching && (lock != null || requested.samePalette(before))) {
                        // The style picker sends the old mode's swatches. Resolve the destination first.
                        resolveMode(mode,true);
                        setDraft(editDraft(session.settings.withStyle(requested),false));
                    } else {
                        var draft = editDraft(requested,action.equals("remix"));
                        setDraft(draft);
                        if (lock != null && !session.settings.samePalette(before)) refreshLock(mode);
                    }
                    ToolItem.rememberMode(player,mode);
                }
                if (action.equals("keep")) {
                    setDraft(new Draft(session.settings,false));
                    BrushMemory.save(session.brush,session.settings);
                    player.inventoryMenu.broadcastChanges();
                    remember();
                    ToolItem.feedback(player, "Saved to this Paintbrush");
                }
            }
            case "reset" -> {
                String mode = session.settings.wheelMode();
                BrushMemory.reset(session.brush,mode);
                player.inventoryMenu.broadcastChanges();
                var recent = MIXES.get(session.brush);
                if (recent != null) recent.remove(mode);
                setDraft(defaults(first(),mode,false));
            }
            default -> throw new IllegalStateException("Unknown Paintbrush action");
        }
        return preview(false);
    }

    private void refreshLock(String mode) {
        if (pinned(mode) == null) return;
        BrushMemory.lock(session.brush,session.settings,true);
        player.inventoryMenu.broadcastChanges();
        setDraft(new Draft(session.settings,false));
    }

    private void validate(BrushSettings s) {
        for (String id : s.mix()) {
            if (!Pigments.paintable(id, player.isCreative())) throw new IllegalStateException("Unsupported material " + id);
            if (!WorkshopStates.validSwatch(id))
                throw new IllegalStateException("Unavailable material " + id);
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
        if (stored == null) return null;
        return stored.mix().stream().allMatch(id -> Pigments.paintable(id,player.isCreative())
                && WorkshopStates.validSwatch(id)) ? stored : null;
    }

    private BrushSettings recall(Cell c) {
        return c.piece() == null || c.piece().role() != Role.ROOF ? null : usable(engine.treatment(c.piece().id()));
    }

    private BrushSettings preset() {
        return usable(BrushMemory.read(player.getMainHandItem()));
    }

    private static String sampleId(String mode, String block) {
        return mode.equals("depth") ? Pigments.base(block) : Pigments.swatch(block);
    }

    private Draft defaults(Cell c, String mode, boolean sample) {
        String base = sampleId(mode,c.block());
        var offhand = player.getOffhandItem().getItem();
        if (!sample && offhand instanceof BlockItem block) {
            String id = BuiltInRegistries.BLOCK.getKey(block.getBlock()).toString();
            if (Pigments.paintable(id, player.isCreative())) base = sampleId(mode,id);
        }
        var settings = BrushSettings.defaults(mode,List.of(base),level.getGameTime());
        return settings.wheelMode().equals("texture")
                ? new Draft(settings.resample(session.selection.cells().size(),player.isCreative()),true)
                : new Draft(settings,false);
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
        String mode = tool.mode(player,preset());
        boolean sample = request.action().equals("sample");
        boolean extending = session.selection != null && toggle;
        if (extending && session.selection.cells().containsKey(p)) {
            session.selection = session.selection.deselect(p).orElse(null);
            if (session.selection == null) {
                // Keep the session range for another click already in transit. Retire the
                // old plan immediately so its revision cannot paint the next selection.
                session.plan = null;
                session.settings = null;
                session.palettes.clear();
                session.anchor = null;
                session.automaticMix = false;
                session.seen = 0;
                session.revision = ++sequence;
                return null;
            }
        } else if (!sample || session.selection == null) {
            var selected = BrushSelection.surface(SurfaceFinder.scan(world,p,face),face);
            session.selection = extending ? session.selection.plus(selected) : selected;
        }
        session.shapes = session.selection.shapes();
        if (extending) setDraft(new Draft(session.settings, session.automaticMix));
        if (sample) {
            // Sampling another face changes the treatment, never the selected wall's anchor.
            if (session.anchor == null) session.anchor = p;
            var remembered = recall(c);
            setDraft(remembered != null ? new Draft(remembered,false) : defaults(c,"texture",true));
            ToolItem.rememberMode(player,session.settings.wheelMode());
        } else if (!extending) {
            session.anchor = p;
            session.palettes.clear();
            resolveMode(mode,toggle);
        }
        return preview(request.action().equals("open") || request.action().equals("click"));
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

    private Draft editDraft(BrushSettings next, boolean remix) {
        validate(next);
        if (!session.settings.wheelMode().equals(next.wheelMode())) return new Draft(next,false);
        return new Draft(session.settings,session.automaticMix).edit(next,
                session.selection.cells().size(),player.isCreative(),remix);
    }

    private Plan plan(BrushSettings settings) {
        var selection = session.selection;
        validate(settings);
        selection.checkReach(p -> ToolTarget.nearby(player,pos(p)));
        selection.check(this::read);
        selection = selection.filtered(settings.shape());
        var colors = Patterns.paint(selection.cells(),selection.normals(),settings,this::solid,
                this::terrain, p -> loaded(pos(p)) && level.canSeeSky(pos(p)));
        var proposed = DepthPlanner.apply(selection.cells(),selection.normals(),colors,settings,level);
        return Planner.paint(settings.mode(),selection.cells(),proposed).map(Plan::roofsOnly).orElse(null);
    }

    private String label() {
        return session.selection.label()+" · "+session.selection.cells().size()+" blocks";
    }

    private BrushPreview preview(boolean open) {
        var materials = PlayerMaterials.resolve(player);
        Map<Point,String> blocks = new LinkedHashMap<>();
        Map<String,Integer> costs = Map.of();
        String message = "";
        var blocked = new HashSet<Point>();
        session.plan = null;
        try {
            session.plan = plan(session.settings);
            if (session.plan == null) message = "No changes";
            else {
                costs = session.plan.costs();
                for (var c : session.plan.changes()) blocks.put(c.point(),c.after().block());
                if (!player.isCreative()) tool.tier.check(blocks.size());
                world.validateReach(session.plan);
                if (BuildService.World.changesFenceFamily(session.plan)) world.validateConnections(session.plan);
                for (var change : session.plan.changes()) {
                    try {
                        world.validateCell(change);
                    } catch (IllegalStateException error) {
                        blocked.add(change.point());
                        if (message.isEmpty()) message = Objects.toString(error.getMessage(),"Blocked");
                    }
                }
                if (!blocked.isEmpty()) throw new IllegalStateException(message);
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
        session.binding = PreviewBinding.capture(player,session.revision);
        var selection = session.selection;
        var anchor = selection.cells().entrySet().stream()
                .filter(e -> Pigments.matches(e.getValue().block(), session.settings.shape()))
                .findFirst().orElseGet(() -> selection.cells().entrySet().iterator().next());
        return new BrushPreview(session.revision,label(),session.settings,blocks,costs,
                BrushStock.visible(materials.stock(),costs,player.isCreative(),WorkshopStates.shapes(7)),
                player.isCreative(),message,open,blocked,pinned(session.settings.wheelMode()) != null,
                session.shapes,usable(BrushMemory.read(session.brush,session.settings.wheelMode())) != null,
                DepthPlanner.direction(selection.normals().get(anchor.getKey())), anchor.getValue().block());
    }

    private BrushPreview apply(long id) {
        if (session.plan == null || id == 0 || session.revision != id)
            throw new IllegalStateException("Inspect the latest preview before painting");
        if (session.binding == null || !session.binding.valid(player,id))
            throw new IllegalStateException("Tool or game mode changed. Preview again");
        Plan confirmed = session.plan;
        if (!confirmed.equals(plan(session.settings))) throw new IllegalStateException("The surface changed. Select again");
        if (!player.isCreative()) tool.tier.check(confirmed.changes().size());
        Map<UUID,BrushSettings> treatments = new HashMap<>();
        for (var change : confirmed.changes()) {
            var piece = change.after().piece();
            if (piece != null && piece.role() == Role.ROOF) treatments.put(piece.id(),session.settings);
        }
        engine.apply(player.getUUID(),player.isCreative(),world,PlayerMaterials.resolve(player),confirmed,treatments);
        var painted = new HashMap<Point,String>();
        for (var change : confirmed.changes()) painted.put(change.point(),change.after().block());
        saveSample(painted);
        remember();
        SESSIONS.remove(player);
        return null;
    }
}
