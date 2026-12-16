package net.j40climb.mallet.client;

import java.util.*;
import net.j40climb.mallet.BrushNetwork;
import net.j40climb.mallet.BrushPackets.Action;
import net.j40climb.mallet.ChiselService;
import net.j40climb.mallet.MalletPreview;
import net.j40climb.mallet.FaceMotion;
import net.j40climb.mallet.Tool;
import net.j40climb.mallet.ToolTarget;
import net.j40climb.mallet.edit.ChiselSettings;
import net.j40climb.mallet.edit.Roof;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** The renderer reads a completed immutable outline. Only the tick thread sends hover queries. */
public final class WorkshopTarget {
    public record Line(double x1, double y1, double z1, double x2, double y2, double z2, int color) {
        Line(double x1, double y1, double z1, double x2, double y2, double z2) {
            this(x1, y1, z1, x2, y2, z2, WorkshopOutline.PREVIEW);
        }
    }
    private record Aim(BlockPos pos, Direction side, BlockState state, boolean miss) {}
    private static ClientLevel level;
    private static MalletWheelInput.Context owner;
    private static Aim aim;
    private static List<Line> hover = List.of(), locked = List.of();
    private static final OutlineEdges.Cache brushOutline = new OutlineEdges.Cache();
    private static final FirstPoint cursor = new FirstPoint();
    private static final MalletRuler ruler = new MalletRuler();
    private static Set<BlockPos> surface = Set.of(), brushSelection = Set.of();
    private static String brushMode;
    private static List<Line> combined = List.of();
    private static final OutlineEdges.Cache lockedOutline = new OutlineEdges.Cache();

    static int selectedCount() { return brushSelection.size(); }
    static String brushMode() { return brushMode; }
    static boolean aimingAtBlock() {
        // Anchors retain their original aim. The ruler already checks the live crosshair each tick.
        return anchor != null ? ruler.hasHit() : aim != null && !aim.miss;
    }
    private static long serial, pending;
    private static int age, delay;
    private static boolean requested;
    private static final MalletControls controls = new MalletControls();
    private static final ChiselControls chisel = new ChiselControls();
    private static Aim chiselRequest;
    private static MalletPreview preview;
    // The last drawn geometry is visual only. A retarget revokes preview immediately.
    private static MalletPreview visual;
    private static MalletGhost ghost;
    private static final MalletGhost.Mesh mesh = new MalletGhost.Mesh();
    private static ItemStack material = ItemStack.EMPTY;
    private static Direction facing;
    private static Direction moveAxis, extrusionFace;
    private static MalletControls.Pivot pivot;
    static final String AXIS = "key.builders_workshop.axis";
    static final int DEFAULT_AXIS = com.mojang.blaze3d.platform.InputConstants.KEY_GRAVE;
    private static KeyMapping axisKey;
    private static boolean axisHeld;
    private static MalletControls.Axis axis = MalletControls.Axis.WIDTH;
    private static MalletControls.RoofAxis roofAxis = MalletControls.RoofAxis.STYLE;
    private static Roof.Style roofStyle = Roof.Style.GABLE;
    private static ItemStack anchorStack;
    // Queue input immediately after SELECT. Only a fresh server reply can arm Use.
    private record SurfacePin(long id, Aim aim, MalletControls.FillCycle fill) {}
    private record Selection(ItemStack stack, SurfacePin surface) {
        boolean capturesScroll() { return surface != null; }
    }
    private static Selection selection;
    private static Aim recenter;
    private static MalletControls.Anchor anchor;
    private static boolean rendered, waitForRelease;
    private static long unseen, displayed;

    private WorkshopTarget() {}

    public static List<Line> lines() {
        Minecraft mc = Minecraft.getInstance();
        if (owner == null || level != mc.level || !owner.equals(MalletWheelInput.Context.capture(mc.player)))
            return List.of();
        var screen = MalletWheelInput.screen(mc);
        if (screen != null && !(screen instanceof BrushScreen)) return List.of();
        if (locked.isEmpty()) return hover;
        if (screen != null || hover.isEmpty()) return locked;
        if (combined.isEmpty()) {
            var both = new ArrayList<>(locked);
            both.addAll(hover);
            combined = List.copyOf(both);
        }
        return combined;
    }

    /** Only the outline pass can mark a ghost as drawn. A network reply or HUD read is insufficient. */
    public static List<Line> renderLines() {
        var result = lines();
        if (!locked.isEmpty() && !result.isEmpty() && MalletWheelInput.screen(Minecraft.getInstance()) == null)
            BrushClient.rendered();
        // Render-only prediction. Never acknowledge a server offer using a local marker.
        if (!result.isEmpty() && visual != null && aim != null && selection == null && anchor == null
                && visual.vertices().isEmpty() && FirstPoint.supports(visual.mode()) && ghost.faces().isEmpty()) {
            var hit = ToolTarget.pick(Minecraft.getInstance().player);
            if (hit != null && (preview == null || !hit.getBlockPos().equals(aim.pos) || hit.getDirection() != aim.side)) {
                var point = cursor.lines(hit.getBlockPos());
                return hit.getBlockPos().equals(aim.pos) && !measure().runs().isEmpty() ? ruler.overlay(point) : point;
            }
        }
        if (preview != null && !result.isEmpty()) rendered = true;
        // Add centers only after checking the real outline. A measurement alone cannot acknowledge an offer.
        return measure().runs().isEmpty() ? result : ruler.overlay(result);
    }

    /** Suppress the vanilla outline while the first complete Workshop frame is pending. */
    public static boolean suppressVanillaOutline() {
        Minecraft mc = Minecraft.getInstance();
        var current = MalletWheelInput.Context.capture(mc.player);
        return current != null && MalletWheelInput.screen(mc) == null;
    }

    public static boolean brushTargeting() {
        Minecraft mc = Minecraft.getInstance();
        var current = MalletWheelInput.Context.capture(mc.player);
        return current != null && current.item().tool == Tool.BRUSH && MalletWheelInput.screen(mc) == null;
    }

    private static void acknowledge() {
        if (rendered && unseen != 0) {
            BrushNetwork.mallet(unseen,Action.DISPLAY);
            displayed = unseen;
            unseen = 0;
        }
    }

    private static void resetAim() {
        ruler.clear();
        recenter = null;
        chiselRequest = null;
        if (anchor != null) release(MalletControls.usesCorners(anchor.mode()) ? Action.CANCEL : Action.RELEASE);
        aim = null;
        surface = Set.of();
        brushMode = null;
        brushOutline.clear();
        pending = 0;
        hover = combined = List.of();
        age = 0;
        requested = false;
        if (selection != null && selection.capturesScroll()) controls.retargetExtrude();
        else controls.clear();
        withdraw();
        visual = null;
        ghost = null;
        mesh.clear();
    }

    private static void retarget() {
        recenter = null;
        age = delay = 0;
        if (selection != null && selection.capturesScroll()) controls.retargetExtrude();
        else controls.clear();
        withdraw();
    }

    private static void withdraw() {
        // Switching tools, losing aim or starting an adjustment withdraws the previous Use permission.
        var mc = Minecraft.getInstance();
        if (displayed != 0 && mc.level == level && mc.getConnection() != null) BrushNetwork.mallet(0,Action.DISPLAY);
        displayed = 0;
        preview = null;
        unseen = 0;
        rendered = false;
    }

    public static void invalidateMallet() {
        if (owner != null && owner.item().tool != Tool.BRUSH) {
            selection = null;
            forgetAnchor();
            resetAim();
            delay = 0;
        }
    }

    public static MalletPreview preview() {
        return preview == null ? null : visualPreview();
    }

    static MalletPreview visualPreview() {
        return visual != null && visible() ? visual : null;
    }

    static MalletMeasure measure() {
        return owner != null && owner.item().tool == Tool.MALLET && visible() ? ruler.measure() : MalletMeasure.NONE;
    }

    private static boolean visible() {
        Minecraft mc = Minecraft.getInstance();
        return owner != null && level == mc.level && owner.equals(MalletWheelInput.Context.capture(mc.player))
                && MalletWheelInput.screen(mc) == null;
    }

    public static List<MalletGhost.Face> faces() {
        return visualPreview() == null ? List.of() : ghost.faces();
    }

    public static List<MalletGhost.Face> faces(Vec3 camera) {
        return visualPreview() == null ? List.of() : mesh.nearestFirst(camera);
    }

    public static void receive(long id, MalletPreview value) {
        boolean aimed = aimingMallet();
        // Even after a miss, retire height changes that the server processed before the ray moved.
        if (!controls.complete(id, value != null) || !aimed) return;
        if (value == null) {
            // The server still has an older ray or was busy. Only retry a rejected batch.
            withdraw();
            delay = 1;
            return;
        }
        if (value.chisel() != null) {
            if (!aim.equals(chiselRequest)) {
                if (value.vertices().isEmpty() || !value.chisel().mode().fixedVolume()) {
                    retarget();
                    return;
                }
                value = value.withoutCandidate();
            }
            chisel.accept(value.chisel());
        }
        boolean surfaceMode = Tool.usesSurface(value.shape());
        boolean confirmed = surfaceMode ? !value.selected().isEmpty() : anchor == null && !value.vertices().isEmpty();
        if (surfaceMode && confirmed && (selection == null || selection.surface == null)) {
            discardSelection();
            return;
        }
        selection = confirmed ? new Selection(Minecraft.getInstance().player.getMainHandItem(),
                surfaceMode ? selection.surface : null) : null;
        if (confirmed && surfaceMode && selection.surface.fill != null)
            selection.surface.fill.confirm(value.fillMaxRows());
        if (anchor != null && value.roof() != null) {
            roofStyle = value.roof().style();
            if (roofAxis == MalletControls.RoofAxis.ROTATION && !MalletControls.RoofAxis.rotates(roofStyle)) {
                roofAxis = MalletControls.RoofAxis.ELEVATION;
                controls.reset();
            }
        }
        // Narrowing a strip must not flip which side of the original selection the player is on.
        if (confirmed && surfaceMode && value.fillRows() == 0
                && (pivot == null || visual == null || !value.selected().equals(visual.selected())))
            pivot = MalletControls.Pivot.of(value.selected(),aim.pos);
        if (controls.adjusting()) {
            // Show progress during continuous scrolling, without granting Use on an intermediate offer.
            if (surfaceMode && !value.equals(visual)) {
                visual = value;
                refreshGhost(value);
            }
            return;
        }
        extrusionFace = confirmed && surfaceMode && !value.arrows().isEmpty()
                ? value.arrows().values().iterator().next() : null;
        if (!value.equals(preview)) {
            preview = visual = value;
            rendered = false;
            refreshGhost();
        } else if (MalletGhost.airGuide(value)) {
            // Air is local context, so it can change without changing the server's cut plan.
            refreshGhost();
        }
        unseen = id;
    }

    static void bindAdjustment(KeyMapping axis) {
        axisKey = axis;
    }

    static KeyMapping axisKey() { return axisKey; }

    static String chiselAxis() { return chisel.axis(); }

    static MalletControls.Axis axis() { return axis; }

    static boolean secondaryAxis() { return axis == MalletControls.Axis.HEIGHT; }

    static boolean moving() { return axis == MalletControls.Axis.MOVE; }

    static MalletControls.Axis nextAxis() { return axis.next(anchor.mode()); }

    static MalletControls.RoofAxis roofAxis() { return roofAxis; }

    static MalletControls.RoofAxis nextRoofAxis() { return roofAxis.next(roofStyle); }

    static Direction arrowDirection(MalletPreview value) {
        if (value.mode().equals("move") && moveAxis != null) return moveAxis;
        return moving() ? facing : value.facing();
    }

    private static void refreshGhost() {
        if (preview != null) refreshGhost(preview);
    }

    private static void refreshGhost(MalletPreview value) {
        if (value.mode().equals("extrude") || ruler.measure().height() != null) ruler.project(level, value);
        ghost = MalletGhost.build(value, arrowDirection(value), mesh, anchor != null);
        hover = ghost.lines().isEmpty() && !aim.miss ? blockLines(aim) : ghost.lines();
    }

    static boolean adjusting() {
        if (anchor == null) return false;
        var mc = Minecraft.getInstance();
        return owner != null && level == mc.level && owner.equals(MalletWheelInput.Context.capture(mc.player))
                && anchorStack == mc.player.getMainHandItem() && MalletWheelInput.screen(mc) == null;
    }

    private static void forgetAnchor() {
        anchor = null;
        displayed = 0;
        anchorStack = null;
        moveAxis = null;
        resetAxis();
    }

    private static void release(Action action) {
        var mc = Minecraft.getInstance();
        if (mc.level == level && mc.getConnection() != null) BrushNetwork.mallet(anchor.id(),action);
        forgetAnchor();
        delay = 0;
    }

    private static void discardSelection() {
        var mc = Minecraft.getInstance();
        if (mc.level == level && mc.getConnection() != null) BrushNetwork.mallet(0,Action.DISCARD);
        selection = null;
        chisel.reset();
        displayed = 0;
        delay = 0;
        resetAim();
    }

    public static boolean cancelAnchor() {
        if (recenter != null) {
            resetAim();
            return true;
        }
        if (selection != null) {
            discardSelection();
            return true;
        }
        if (!adjusting()) return false;
        release(Action.CANCEL);
        resetAim();
        return true;
    }

    public static boolean toggleAnchor() {
        if (adjusting()) {
            if (anchor.adjustable() && ToolTarget.pick(Minecraft.getInstance().player) == null) return true;
            if (MalletControls.usesCorners(anchor.mode())) {
                selection = new Selection(anchorStack,null);
                release(Action.RELEASE);
                resetAim();
                return true;
            }
            boolean reposition = anchor.radiusOnly();
            if (reposition && !previewReady()) return true;
            resetAim();
            // Wait for a rendered offer at the clicked center before pinning it again.
            if (reposition && aimingMallet()) {
                recenter = aim;
                delay = 0;
            }
            return true;
        }
        if (!aimingMallet()) return false;
        if (previewReady()) {
            recenter = null;
            acknowledge();
            boolean surfaceMode = Tool.usesSurface(preview.shape());
            boolean corners = MalletControls.usesCorners(preview.mode());
            if (surfaceMode || preview.chisel() != null || preview.shape().equals("line")
                    || corners && preview.vertices().isEmpty()) {
                if ((surfaceMode || preview.chisel() != null) && preview.candidate().isEmpty()) return true;
                SurfacePin pin = null;
                if (surfaceMode) {
                    if (aim.miss) return true;
                    if (preview.selected().isEmpty()) {
                        var fill = preview.mode().equals("fill")
                                ? new MalletControls.FillCycle(aim.side, preview.candidate().size()) : null;
                        pin = new SurfacePin(displayed,new Aim(aim.pos,aim.side,aim.state,true),fill);
                        extrusionFace = aim.side;
                        pivot = MalletControls.Pivot.of(preview.candidate(),aim.pos);
                    } else pin = selection.surface;
                }
                BrushNetwork.mallet(displayed,surfaceMode ? Action.SELECT : Action.POINT);
                selection = new Selection(Minecraft.getInstance().player.getMainHandItem(), pin);
                displayed = 0;
                retarget();
                return true;
            }
            if (preview.mode().equals("move") && preview.arrows().isEmpty()) return true;
            if (corners) selection = null; // The anchor now owns both points and Escape.
            // Ignore an older periodic refresh in flight when the player pins the displayed revision.
            controls.clear();
            anchor = new MalletControls.Anchor(displayed,preview.mode(),preview.shape(),
                    preview.mode().equals("roof") || preview.roof() != null);
            if (anchor.mode().equals("move")) {
                moveAxis = preview.arrows().values().iterator().next();
            }
            if (preview.roof() != null) roofStyle = preview.roof().style();
            facing = preview.facing();
            pivot = MalletControls.Pivot.of(preview.selected(),aim.pos);
            anchorStack = Minecraft.getInstance().player.getMainHandItem();
            BrushNetwork.mallet(anchor.id(),Action.ANCHOR);
            // Pinning can leave the server preview identical while changing its presentation.
            if (anchor.mode().equals("move") || MalletGhost.roofHover(preview,false)) refreshGhost();
        }
        return true;
    }

    private static boolean canAdjust() {
        return adjusting() && anchor.adjustable();
    }

    private static boolean adjustInput() {
        return anchor != null && aimingMallet() && canAdjust();
    }

    private static int axisTaps() {
        int taps = 0;
        while (axisKey.consumeClick()) taps++;
        boolean held = axisHeld;
        axisHeld = axisKey.isDown();
        return held ? 0 : taps;
    }

    private static void resetAxis() {
        axisTaps();
        axis = MalletControls.Axis.WIDTH;
        roofAxis = MalletControls.RoofAxis.STYLE;
        roofStyle = Roof.Style.GABLE;
        controls.reset();
    }

    private static boolean extruding() {
        return selection != null && selection.capturesScroll() && extrusionFace != null;
    }

    static boolean adjustingRows() {
        return extruding() && selection.surface.fill != null && selection.surface.fill.rows();
    }

    static Direction fillDirection() { return extrusionFace; }

    private static boolean sculpting() {
        return selection != null && owner != null && owner.item().tool == Tool.CHISEL;
    }

    private static void advanceAxis() {
        if (sculpting()) {
            chisel.cycle();
            return;
        }
        if (extruding()) {
            if (selection.surface.fill != null && selection.surface.fill.enterRows(extrusionFace)) {
                controls.reset();
                return;
            }
            // Predict the next face immediately so wheel input in this tick uses the new axis.
            var next = FaceMotion.next(extrusionFace);
            extrusionFace = next == Direction.UP || movement(next,1) < 0 ? next : next.getOpposite();
            controls.chooseFace(extrusionFace);
            if (preview != null) withdraw();
            return;
        }
        if (anchor.mode().equals("move")) {
            moveAxis = FaceMotion.next(moveAxis);
        } else if (anchor.roofControls()) roofAxis = nextRoofAxis();
        else axis = nextAxis();
        controls.reset();
        refreshGhost();
    }

    private static void updateAxis() {
        int taps = axisTaps();
        if (sculpting() || extruding() || canAdjust() && !anchor.radiusOnly()) for (int i = 0; i < taps; i++) advanceAxis();
        else if (BrushClient.selection() != null)
            for (int i = 0; i < taps; i++) BrushClient.pick(Minecraft.getInstance());
    }

    /** Input may arrive after the ray changed and before the next client tick. */
    private static boolean aimingMallet() {
        Minecraft mc = Minecraft.getInstance();
        var next = MalletWheelInput.Context.capture(mc.player);
        if (next == null || next.item().tool == Tool.BRUSH || MalletWheelInput.screen(mc) != null) return false;
        updateAim(mc, next);
        return aim != null;
    }

    static boolean previewReady() {
        return rendered && !controls.adjusting() && preview() != null;
    }

    public static boolean waitingForPreview() {
        boolean anchored = adjusting();
        if (!aimingMallet()) return anchored;
        // Cancelling startUseItem skips vanilla's repeat delay. A held rejected click must not
        // silently turn into a build when the reply arrives on a later frame.
        if (waitForRelease) return true;
        if (!previewReady() || !MalletControls.canUse(preview.mode(), anchored, preview.vertices().size(),
                preview.selected().size(), preview.height())
                || !preview.message().isBlank() && (preview.chisel() != null
                        || preview.mode().equals("move") || preview.mode().equals("line")
                        || preview.mode().equals("circle") || Tool.usesSurface(preview.mode())
                        || preview.mode().equals("roof") || preview.mode().equals("break"))) {
            waitForRelease = Minecraft.getInstance().options.keyUse.isDown();
            return true;
        }
        acknowledge();
        boolean finishBreak = MalletControls.finishBreak(preview.mode(), anchored, preview.vertices().size());
        boolean selectedOnly = aim.miss && Tool.usesSurface(preview.mode());
        if (anchored || finishBreak || selectedOnly || preview.chisel() != null) {
            if (finishBreak) {
                // Lock and commit the same rendered offer in order. The server rechecks
                // the ray and both supports, and rejects BUILD if ANCHOR failed.
                BrushNetwork.mallet(displayed, Action.ANCHOR);
                selection = null;
            }
            BrushNetwork.mallet(displayed,Action.BUILD);
            if (preview.chisel() != null || selectedOnly) selection = null;
            waitForRelease = Minecraft.getInstance().options.keyUse.isDown();
            forgetAnchor();
            resetAim();
            return true;
        }
        return false;
    }

    public static boolean cycleAxis() {
        if (!sculpting() && !extruding() && (!adjustInput() || anchor.radiusOnly())) return false;
        updateAxis();
        advanceAxis();
        return true;
    }

    static String activeAxis(String shape) {
        if (anchor.roofControls()) return roofAxis.action;
        //? if >=26.1 {
        var mc = Minecraft.getInstance();
        return axis.action(shape, anchor.mode().equals("edit"), mc.hasControlDown(), mc.hasAltDown());
        //?} else {
        /*return axis.action(shape, anchor.mode().equals("edit"),
                net.minecraft.client.gui.screens.Screen.hasControlDown(), net.minecraft.client.gui.screens.Screen.hasAltDown());
        *///?}
    }

    private static double movement(Direction positive, double delta) {
        var player = Minecraft.getInstance().player;
        return pivot.scroll(positive,delta,player.getX(),player.getZ());
    }

    static Direction.Axis motionAxis() {
        if (extruding()) return extrusionFace.getAxis();
        if (moveAxis != null) return moveAxis.getAxis();
        if (anchor != null && anchor.roofControls() && roofAxis == MalletControls.RoofAxis.ELEVATION)
            return Direction.Axis.Y;
        return null;
    }

    private static void consumeAxisInputs() {
        // Wheel and Pick Block may arrive in the same tick, before vanilla handles the binding.
        updateAxis();
        while (Minecraft.getInstance().options.keyPickItem.consumeClick()) advanceAxis();
    }

    public static boolean scroll(double delta) {
        if (delta == 0) return false;
        if (selection != null && (sculpting() || selection.capturesScroll())) {
            var mc = Minecraft.getInstance();
            if (MalletWheelInput.screen(mc) != null) return false;
            // Validate ownership immediately. The tick resolves the ray once for the whole burst.
            if (level != mc.level || owner == null || !owner.equals(MalletWheelInput.Context.capture(mc.player))
                    || mc.player.getMainHandItem() != selection.stack()) {
                discardSelection();
                return false;
            }
            if (sculpting()) {
                consumeAxisInputs();
                if (chisel.scroll(delta)) {
                    // A route may have rendered since the last tick. Save its endpoint before withdrawing Use.
                    if (chisel.settings().mode() == ChiselSettings.Mode.TRAIL) acknowledge();
                    // A previous reply must never overwrite newer settings, even on the same ray.
                    controls.clear();
                    withdraw();
                }
                return true;
            }
            if (!extruding()) return true;
            consumeAxisInputs();
            if (adjustingRows()) controls.translate("rows",delta);
            else if (selection.surface.fill != null)
                extrusionFace = controls.fillDirection(extrusionFace,movement(extrusionFace,delta));
            else controls.extrude(movement(extrusionFace,delta));
            if (controls.adjusting() && preview != null) withdraw();
            return true;
        }
        if (!adjustInput()) return false;
        if (anchor.radiusOnly()) return enqueue("radius", delta);
        consumeAxisInputs();
        if (anchor.mode().equals("move")) {
            var positive = FaceMotion.positive(moveAxis.getAxis());
            controls.translate("move" + positive.getAxis().name(),movement(positive,delta));
            if (controls.adjusting() && preview != null) withdraw();
            return true;
        }
        String field = activeAxis(anchor.shape());
        return enqueue(field,switch (field) {
            case "up", "elevation" -> movement(Direction.UP,delta);
            case "forward" -> movement(facing,delta);
            case "right" -> movement(facing.getClockWise(),delta);
            default -> delta;
        });
    }

    private static boolean enqueue(String axis, double delta) {
        if (axis.isEmpty()) return false;
        controls.enqueue(axis, delta);
        if (controls.adjusting() && preview != null) withdraw();
        return true;
    }

    public static void lock(List<BlockPos> blocks) {
        var mc = Minecraft.getInstance();
        if (selection != null) discardSelection();
        resetAim();
        level = mc.level;
        owner = MalletWheelInput.Context.capture(mc.player);
        brushSelection = OutlineEdges.snapshot(blocks);
        var lines = new ArrayList<Line>();
        var selectionView = BrushClient.selection();
        if (selectionView == null || selectionView.blocked().isEmpty()) {
            lockedOutline.trace(lines,brushSelection,WorkshopOutline.PREVIEW);
        } else {
            var blocked = new HashSet<BlockPos>();
            for (var p : selectionView.blocked()) blocked.add(new BlockPos(p.x(),p.y(),p.z()));
            var valid = new HashSet<>(brushSelection);
            valid.removeAll(blocked);
            lockedOutline.trace(lines,valid,WorkshopOutline.PREVIEW);
            OutlineEdges.trace(lines,blocked,MalletGhost.BLOCKED);
        }
        locked = List.copyOf(lines);
        BrushClient.outline(blocks.isEmpty());
    }

    public static void receive(long id, List<BlockPos> blocks, String mode) {
        if (pending != id || aim == null) return;
        pending = 0;
        brushMode = mode;
        surface = OutlineEdges.snapshot(blocks);
        combined = List.of();
        if (locked.isEmpty()) hover = linesFor(surface);
        else {
            var extra = new HashSet<>(surface);
            extra.removeAll(brushSelection);
            var lines = new ArrayList<Line>();
            brushOutline.trace(lines,extra,WheelPalette.HONEY);
            hover = List.copyOf(lines);
        }
    }

    private static void updateAim(Minecraft mc, MalletWheelInput.Context next) {
        if (selection != null && (level != mc.level || next == null || !next.equals(owner)
                || mc.player.getMainHandItem() != selection.stack()
                || !selection.capturesScroll() && mc.player.getOffhandItem().getItem() != material.getItem()))
            discardSelection();
        if (next == null || !next.equals(owner) || mc.level != level) {
            // The server already withdrew the old level's offer. Never send its withdrawal in the new level.
            if (level != mc.level) forgetAnchor();
            level = mc.level;
            owner = next;
            chisel.reset();
            locked = List.of();
            lockedOutline.clear();
            brushSelection = Set.of();
            resetAim();
        }
        if (owner == null || level == null) return;
        if (anchor != null) {
            if (adjusting() && ItemStack.matches(material,mc.player.getOffhandItem())
                    && level.hasChunkAt(aim.pos) && level.getBlockState(aim.pos) == aim.state) return;
            resetAim();
        }
        var hit = owner.item().tool == Tool.CHISEL ? ChiselService.pick(mc.player) : ToolTarget.pick(mc.player);
        if (MalletWheelInput.screen(mc) == null && selection != null) {
            if (hit == null && selection.surface != null) {
                if (aim != selection.surface.aim || !ItemStack.matches(material,mc.player.getOffhandItem())) {
                    retarget();
                    aim = selection.surface.aim;
                    material = mc.player.getOffhandItem().copy();
                    ruler.tick(level,null,visual);
                    if (visual != null && !visual.candidate().isEmpty()) {
                        visual = visual.withoutCandidate();
                        refreshGhost(visual);
                    }
                }
                return;
            }
            // A pinned Trail has no new endpoint in air. Do not restart its request on each camera turn.
            if (hit != null && hit.getType() == HitResult.Type.MISS && aim != null
                    && owner.item().tool == Tool.CHISEL && chisel.settings().mode() == ChiselSettings.Mode.TRAIL
                    && ItemStack.matches(material,mc.player.getOffhandItem())) {
                if (aim.miss) return;
                acknowledge(); // Preserve the last rendered ground endpoint before withdrawing it.
            }
        }
        if (hit == null && visual != null && !MalletGhost.leftRoof(visual,null)
                && owner.item().tool == Tool.MALLET
                && MalletWheelInput.screen(mc) == null && ItemStack.matches(material, mc.player.getOffhandItem())) {
            // Keep the rendered snapshot, never its build permission. Reacquiring even
            // the same block must request and render a fresh server offer.
            if (aim != null) {
                retarget();
                aim = null;
            }
            return;
        }
        if (hit == null || MalletWheelInput.screen(mc) != null) {
            resetAim();
            return;
        }
        var pos = hit.getBlockPos();
        var current = new Aim(pos,hit.getDirection(),level.getBlockState(pos),hit.getType() == HitResult.Type.MISS);
        boolean mallet = owner.item().tool != Tool.BRUSH;
        var offhand = mc.player.getOffhandItem();
        if (!current.equals(aim) || mallet && (mc.player.getDirection() != facing || !ItemStack.matches(material, offhand))) {
            if (sculpting() && chisel.settings().mode().fixedVolume() && ItemStack.matches(material,offhand)) {
                // The pins own the volume. Keep its pending adjustment, but never offer the old
                // cursor as the new point. Ask for a fresh cursor on the next available tick.
                if (visual != null && !visual.candidate().isEmpty()) {
                    visual = visual.withoutCandidate();
                    if (preview != null) preview = visual;
                    refreshGhost(visual);
                }
                aim = current;
                facing = mc.player.getDirection();
                age = 10;
                delay = 0;
                return;
            }
            if (!mallet && brushSelection.contains(pos)) {
                pending = 0;
                combined = hover = List.of();
                surface = Set.of();
                aim = current;
                return;
            }
            if (!mallet && surface.contains(pos) && aim != null && current.side == aim.side) {
                // Crossing a seam doesn't change the confirmed outline. Keep refreshing it
                // in the background, and resolve a different face or changed block promptly.
                pending = 0;
                if (current.side != aim.side || current.pos.equals(aim.pos) && current.state != aim.state) {
                    requested = false;
                    age = 0;
                }
                aim = current;
                return;
            }
            // A saved roof hover belongs only to the pointed piece. Keep it across seams.
            if (mallet && visual != null && !MalletGhost.leftRoof(visual,pos)
                    && ItemStack.matches(material,offhand)) retarget();
            else resetAim();
            aim = current;
            if (mallet) {
                // No provisional border. The server reply supplies both lines and material faces.
                material = offhand.copy();
                facing = mc.player.getDirection();
            }
        }
    }

    static void tick(Minecraft mc) {
        if (!mc.options.keyUse.isDown()) waitForRelease = false;
        updateAim(mc, MalletWheelInput.Context.capture(mc.player));
        updateAxis();
        if (owner != null && owner.item().tool == Tool.MALLET && level != null && MalletWheelInput.screen(mc) == null) {
            // A pinned edit keeps its original aim. The ruler still follows the crosshair.
            var pos = aim == null || aim.miss ? null : aim.pos;
            if (anchor != null) {
                var hit = ToolTarget.pick(mc.player);
                pos = hit == null ? null : hit.getBlockPos();
            }
            ruler.tick(level, pos, visual);
        }
        if (aim == null) return;
        if (delay > 0) delay--;
        age++;
        if (owner.item().tool != Tool.BRUSH) {
            acknowledge();
            if (recenter != null && recenter.equals(aim) && previewReady()) {
                recenter = null;
                if (preview.shape().equals("circle")) toggleAnchor();
            }
            // No hover may replace a pending adjustment. A stream of detents costs at most one batch per tick.
            boolean scrolling = selection != null && selection.capturesScroll() && controls.adjusting();
            if (!controls.pending() && (controls.adjusting() ? !scrolling || delay == 0
                    : delay == 0 && (preview == null || rendered && age >= 10))) {
                long id = ++serial;
                var steps = controls.begin(id);
                if (owner.item().tool == Tool.CHISEL) {
                    chiselRequest = aim;
                    BrushNetwork.chisel(id,aim.pos,aim.side,chisel.settings());
                } else BrushNetwork.mallet(id,aim.pos,aim.side,steps,
                        anchor != null ? anchor.id() : aim.miss ? selection.surface.id : 0);
                // Coalesce a fast wheel into at most ten geometry rebuilds per second.
                delay = !scrolling && selection != null && selection.capturesScroll() ? 1 : 2;
                age = 0;
            }
        } else if (!brushSelection.contains(aim.pos) && delay == 0 && age >= (!requested ? 2 : pending != 0 ? 7 : 22)) {
            requested = true;
            if (pending == 0) pending = ++serial;
            delay = 3;
            age = 0;
            BrushNetwork.target("hover",pending,aim.pos,aim.side);
        }
    }

    private static List<Line> blockLines(Aim hit) {
        var p = hit.pos;
        var shape = hit.state.getShape(level,p);
        if (shape.isEmpty()) return List.of();
        var result = new ArrayList<Line>();
        int color = owner != null && owner.item().tool != Tool.BRUSH ? MalletGhost.BORDER : WorkshopOutline.PREVIEW;
        shape.forAllEdges((x,y,z,u,v,w) -> result.add(new Line(
                p.getX()+expand(x),p.getY()+expand(y),p.getZ()+expand(z),
                p.getX()+expand(u),p.getY()+expand(v),p.getZ()+expand(w),color)));
        return List.copyOf(result);
    }

    private static double expand(double v) { return v + (v - .5) * (2 * OutlineEdges.PAD); }

    private static List<Line> linesFor(Set<BlockPos> blocks) {
        if (blocks.isEmpty()) return List.of();
        if (blocks.size() == 1 && level != null) {
            var pos = blocks.iterator().next();
            var state = level.getBlockState(pos);
            if (!state.getShape(level,pos).isEmpty()) return blockLines(new Aim(pos,Direction.UP,state,false));
        }
        var result = new ArrayList<Line>();
        brushOutline.trace(result,blocks,WorkshopOutline.PREVIEW);
        return List.copyOf(result);
    }
}
