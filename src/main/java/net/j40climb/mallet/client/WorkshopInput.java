package net.j40climb.mallet.client;

import net.j40climb.mallet.BrushPackets.Action;
import net.j40climb.mallet.CubeFrame;
import net.j40climb.mallet.MalletPreview;
import net.j40climb.mallet.RectanglePlane;
import net.j40climb.mallet.Tool;
import net.j40climb.mallet.ToolTarget;
import net.j40climb.mallet.client.WorkshopSelection.Selection;
import net.j40climb.mallet.client.WorkshopSelection.SurfacePin;
import net.j40climb.mallet.client.WorkshopTargeting.Aim;
import net.j40climb.mallet.edit.ChiselSettings;
import net.j40climb.mallet.edit.Roof;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Direction;

/** Interpret gestures against the current selection and queue the resulting adjustments. */
final class WorkshopInput {
    private final WorkshopSelection state;

    WorkshopInput(WorkshopSelection state) { this.state = state; }

    MalletControls.MoveCycle move;
    Direction extrusionFace;
    private MalletControls.Pivot pivot;
    private KeyMapping axisKey;
    private boolean axisHeld;
    private MalletControls.Axis axis = MalletControls.Axis.WIDTH;
    private MalletControls.RoofAxis roofAxis = MalletControls.RoofAxis.STYLE;
    private Roof.Style roofStyle = Roof.Style.GABLE;
    boolean waitForRelease;

    void confirm(MalletPreview value, boolean surface) {
        if (state.anchor != null && value.roof() != null) {
            roofStyle = value.roof().style();
            if (roofAxis == MalletControls.RoofAxis.ROTATION && !MalletControls.RoofAxis.rotates(roofStyle)) {
                roofAxis = MalletControls.RoofAxis.ELEVATION;
                state.controls.reset();
            }
        }
        // Narrowing a strip must not flip which side of the original selection the player is on.
        if (surface && value.fillRows() == 0
                && (pivot == null || state.view.visual == null || !value.selected().equals(state.view.visual.selected())))
            pivot = MalletControls.Pivot.of(value.selected(),state.aim.pos());
        if (state.controls.adjusting()) return;
        extrusionFace = surface && !value.arrows().isEmpty()
                ? value.arrows().values().iterator().next() : null;
        if (surface) state.selection.surface().cycle().confirm(value.stop(),value.fillMaxRows());
    }

    void bindAdjustment(KeyMapping axis) {
        axisKey = axis;
    }

    KeyMapping axisKey() { return axisKey; }

    String chiselAxis() { return state.chisel.axis(); }

    MalletControls.Axis axis() { return axis; }

    boolean secondaryAxis() { return axis == MalletControls.Axis.HEIGHT; }

    boolean moving() { return axis == MalletControls.Axis.MOVE; }

    MalletControls.Axis nextAxis() { return axis.next(state.anchor.mode()); }

    MalletControls.RoofAxis roofAxis() { return roofAxis; }

    MalletControls.RoofAxis nextRoofAxis() { return roofAxis.next(roofStyle); }

    Direction arrowDirection(MalletPreview value) {
        // Direct Move draws its own grips. Advanced axis and Paste still need
        // the two arrows rooted at the server-confirmed destination.
        if (value.mode().equals("move") && !state.handles.usingSettings()) return null;
        if (MalletControls.transforms(value.mode()) && move != null) return move.direction();
        return moving() ? state.facing : value.facing();
    }

    boolean cancelAnchor() {
        if (state.handles.back() || state.outline.back()) return true;
        if (state.recenter != null) {
            state.resetAim();
            return true;
        }
        if (state.selection != null) {
            state.discardSelection();
            return true;
        }
        if (!state.adjusting()) return false;
        var editor = state.shapeEditor();
        if (editor != null || state.anchor.mode().equals("move") || state.anchor.mode().equals("roof")) {
            if (editor != null && editor.back()) return true;
            state.selection = state.anchored;
            state.release(Action.RELEASE);
            state.resetAim();
            return true;
        }
        state.release(Action.CANCEL);
        state.resetAim();
        return true;
    }

    boolean toggleAnchor() {
        var client = Minecraft.getInstance();
        if (state.handles.grabbing() || state.outline.grabbing()) return true;
        if ((state.extruding() || state.adjusting() && state.shapeEditor() == null)
                && state.target.aimingMallet() && state.handles.attack(client)) return true;
        if (state.adjusting()) {
            var editor = state.shapeEditor();
            if (editor != null) {
                if (state.target.aimingMallet() && editor.active()) editor.attack(Minecraft.getInstance());
                return true;
            }
            // The empty space around a pinned Mallet preview is not a release control.
            if (state.anchor.mode().equals("move") || state.anchor.roofControls()) return true;
            if (state.anchor.adjustable() && state.target.placementRay(Minecraft.getInstance()) == null) return true;
            if (state.corners(state.anchor.mode())) {
                state.selection = state.anchored;
                state.release(Action.RELEASE);
                state.resetAim();
                return true;
            }
            boolean reposition = state.anchor.radiusOnly() || state.anchor.mode().equals("paste");
            if (reposition && !state.previewReady()) return true;
            state.resetAim();
            // Wait for a rendered offer at the clicked center before pinning it again.
            if (reposition && state.target.aimingMallet()) {
                state.recenter = state.aim;
                state.queries.expedite();
            }
            return true;
        }
        if (!state.target.aimingMallet()) return false;
        if (state.outline.attack(client)) return true;
        if (state.previewReady()) {
            state.recenter = null;
            long displayed = state.queries.acknowledge();
            boolean surfaceMode = Tool.usesSurface(state.preview.shape());
            boolean corners = state.corners(state.preview.mode());
            boolean first = corners && state.preview.vertices().isEmpty();
            if (!first && state.preview.mode().equals("cube") && state.preview.extension().isEmpty()) return true;
            if (!first && state.preview.mode().equals("break") && state.preview.extension().size()!=2) return true;
            boolean select = surfaceMode && !first;
            if (surfaceMode && state.choice.box() && !state.preview.selected().isEmpty()) return true;
            if (first || select || state.preview.chisel() != null || !corners && state.preview.shape().equals("line")) {
                if ((select || state.preview.chisel() != null) && state.preview.candidate().isEmpty()) return true;
                SurfacePin pin = null;
                if (select) {
                    if (state.aim.miss()) return true;
                    if (state.preview.selected().isEmpty()) {
                        state.controls.reset();
                        var cycle = new MalletControls.ExtrudeCycle(state.preview.candidate().size());
                        pin = new SurfacePin(displayed,new Aim(state.aim.pos(),state.aim.side(),state.aim.state(),true),cycle);
                        extrusionFace = state.preview.arrows().isEmpty() ? state.aim.side()
                                : state.preview.arrows().values().iterator().next();
                        pivot = MalletControls.Pivot.of(state.preview.candidate(),state.aim.pos());
                    } else pin = state.selection.surface();
                }
                state.queries.action(displayed,select ? Action.SELECT : Action.POINT);
                var plane = first && state.preview.mode().equals("rectangle")
                        ? new RectanglePlane(ToolTarget.cornerCell(state.aim.pos(),state.aim.side(),state.aim.state()),state.aim.side())
                        : null;
                state.selection = new Selection(Minecraft.getInstance().player.getMainHandItem(),state.preview.mode(),pin,plane);
                state.revision.clear();
                state.retarget();
                return true;
            }
            if (MalletControls.transforms(state.preview.mode()) && state.preview.arrows().isEmpty()) return true;
            state.anchored = corners && state.selection != null ? state.selection
                    : new Selection(Minecraft.getInstance().player.getMainHandItem(),state.preview.mode(),null,null);
            if (corners) state.selection = null; // The anchor now owns both points and Escape.
            // Ignore an older periodic refresh in flight when the player pins the displayed revision.
            state.controls.clear();
            state.anchor = new MalletControls.Anchor(displayed,state.preview.mode(),state.preview.shape(),
                    state.preview.mode().equals("roof") || state.preview.roof() != null);
            if (state.anchor.mode().equals("rectangle") && state.anchored.plane() != null)
                state.rectangle.lock(state.anchored.plane(),state.aim.pos());
            if (state.anchor.mode().equals("cube") || state.anchor.mode().equals("break")) {
                var cornersShown = state.preview.extension();
                state.cube.lock(CubeFrame.between(cornersShown.getFirst(),cornersShown.getLast()));
            }
            if (MalletControls.transforms(state.anchor.mode())) {
                move = new MalletControls.MoveCycle(state.preview.arrows().values().iterator().next());
            }
            if (state.preview.roof() != null) roofStyle = state.preview.roof().style();
            state.facing = state.preview.facing();
            pivot = state.anchor.mode().equals("paste")
                    ? MalletControls.Pivot.of(state.preview.footprint(),state.preview.arrows().keySet().iterator().next())
                    : MalletControls.Pivot.of(state.preview.selected(),state.aim.pos());
            state.queries.action(state.anchor.id(),Action.ANCHOR);
            // Pinning can leave the server preview identical while changing its presentation.
            if (state.shapeEditor() != null || MalletControls.transforms(state.anchor.mode())
                    || MalletGhost.roofHover(state.preview,false)) state.view.refreshGhost();
        }
        return true;
    }

    private boolean canAdjust() {
        return state.adjusting() && state.anchor.adjustable();
    }

    private boolean adjustInput() {
        return state.anchor != null && state.target.aimingMallet() && canAdjust();
    }

    private int axisTaps() {
        int taps = 0;
        while (axisKey.consumeClick()) taps++;
        boolean held = axisHeld;
        axisHeld = axisKey.isDown();
        return held ? 0 : taps;
    }

    void resetAxis() {
        axisTaps();
        axis = MalletControls.Axis.WIDTH;
        roofAxis = MalletControls.RoofAxis.STYLE;
        roofStyle = Roof.Style.GABLE;
        state.controls.reset();
    }

    MalletControls.ExtrudeCycle extrusion() { return state.extruding() ? state.selection.surface().cycle() : null; }

    boolean adjustingRows() {
        return state.extruding() && state.selection.surface().cycle().active() == MalletControls.ExtrudeSetting.ROWS;
    }

    Direction extrusionFace() { return extrusionFace; }

    private void advanceAxis() {
        if (state.handles.grabbing()) return;
        state.handles.advanced();
        if (state.sculpting()) {
            state.chisel.cycle();
            return;
        }
        if (state.extruding()) {
            state.selection.surface().cycle().cycle(state.controls);
            return;
        }
        if (MalletControls.transforms(state.anchor.mode())) {
            move.cycle();
        } else if (state.anchor.roofControls()) roofAxis = nextRoofAxis();
        else axis = nextAxis();
        state.controls.reset();
        state.view.refreshGhost();
    }

    boolean canSwitchSelection() {
        return state.choice.available() && state.selection == null && state.anchor == null
                && BrushClient.selection() == null && !BrushClient.busySelecting();
    }

    private boolean switchSelection() {
        var mc = Minecraft.getInstance();
        if (MalletWheelInput.screen(mc) != null || state.owner == null
                || !state.owner.equals(MalletWheelInput.Context.capture(mc.player))) return false;
        // A pending corner owns Pick as well. Never swap the held stack halfway through a box.
        if (!canSwitchSelection()) return state.choice.available()
                || state.choice.box() && (state.selection != null || state.anchor != null);
        state.choice.cycle();
        state.resetAim();
        state.queries.expedite();
        return true;
    }

    void updateAxis() {
        int taps = axisTaps();
        if (taps == 0) return;
        if (state.sculpting() || state.extruding() || canAdjust() && !state.anchor.singleSetting()) {
            for (int i = 0; i < taps; i++) advanceAxis();
        } else {
            for (int i = 0; i < taps; i++) cycleSelectionOrBrush();
        }
    }

    private boolean cycleSelectionOrBrush() {
        if (BrushClient.selection() == null && switchSelection()) return true;
        return BrushClient.pick(Minecraft.getInstance());
    }

    boolean waitingForPreview() {
        boolean anchored = state.adjusting();
        if (!state.target.aimingMallet()) {
            var mc = Minecraft.getInstance();
            if (!(state.choice.air() || Tool.buildsBox(state.choice.mode()))
                    || state.owner == null || !state.owner.equals(MalletWheelInput.Context.capture(mc.player)))
                return anchored;
            // A blocked projection owns Use. Holding it as the obstruction clears must not build.
            waitForRelease = mc.options.keyUse.isDown();
            return true;
        }
        // Cancelling startUseItem skips vanilla's repeat delay. A held rejected click must not
        // silently turn into a build when the reply arrives on a later frame.
        if (waitForRelease) return true;
        var editor = state.shapeEditor();
        if (state.handles.grabbing() || state.outline.grabbing()
                || editor != null && editor.grabbing() || !state.previewReady() || !MalletControls.canUse(state.preview.mode(), anchored, state.preview.vertices().size(),
                state.preview.selected().size(), state.preview.height(), state.preview.stop(), state.choice.alternate())
                || !state.preview.message().isBlank() && (state.preview.chisel() != null
                        || MalletControls.transforms(state.preview.mode()) || Tool.capturing(state.preview.mode())
                        || state.preview.mode().equals("line") || Tool.buildsBox(state.preview.mode())
                        || state.preview.mode().equals("circle") || Tool.usesSurface(state.preview.mode())
                        || state.preview.mode().equals("roof") || state.preview.mode().equals("break"))) {
            waitForRelease = Minecraft.getInstance().options.keyUse.isDown();
            return true;
        }
        long displayed = state.queries.consume();
        boolean finishBreak = MalletControls.finishBreak(state.preview.mode(), anchored, state.preview.vertices().size());
        boolean selectedOnly = state.aim.miss() && Tool.usesSurface(state.preview.mode());
        if (anchored || finishBreak || selectedOnly || state.choice.air() || state.preview.chisel() != null) {
            if (finishBreak) {
                // Lock and commit the same rendered offer in order. The server rechecks
                // the ray and both supports, and rejects BUILD if ANCHOR failed.
                state.queries.action(displayed, Action.ANCHOR);
                state.selection = null;
            }
            state.queries.action(displayed,Action.BUILD);
            if (state.preview.chisel() != null || selectedOnly || state.choice.air()) state.selection = null;
            waitForRelease = Minecraft.getInstance().options.keyUse.isDown();
            state.forgetAnchor();
            state.resetAim();
            return true;
        }
        // Vanilla owns this Use. Drop earlier refreshes before a second click can reuse the plan.
        state.controls.clear();
        state.preview = null;
        return false;
    }

    boolean cycleAxis() {
        if (!state.sculpting() && !state.extruding() && (!adjustInput() || state.anchor.singleSetting()))
            return cycleSelectionOrBrush();
        updateAxis();
        advanceAxis();
        return true;
    }

    String activeAxis(String shape) {
        if (state.anchor.roofControls()) return roofAxis.action;
        //? if >=26.1 {
        var mc = Minecraft.getInstance();
        return axis.action(shape, state.anchor.mode().equals("edit"), mc.hasControlDown(), mc.hasAltDown());
        //?} else {
        /*return axis.action(shape, state.anchor.mode().equals("edit"),
                net.minecraft.client.gui.screens.Screen.hasControlDown(), net.minecraft.client.gui.screens.Screen.hasAltDown());
        *///?}
    }

    private double movement(Direction positive, double delta) {
        var player = Minecraft.getInstance().player;
        return pivot.scroll(positive,delta,player.getX(),player.getZ());
    }

    Direction.Axis motionAxis() {
        if (state.extruding()) return extrusionFace.getAxis();
        if (move != null && move.direction() != null) return move.direction().getAxis();
        if (state.anchor != null && state.anchor.roofControls() && roofAxis == MalletControls.RoofAxis.ELEVATION)
            return Direction.Axis.Y;
        return null;
    }

    private void consumeAxisInputs() {
        // Wheel and Pick Block may arrive in the same tick, before vanilla handles the binding.
        updateAxis();
        while (Minecraft.getInstance().options.keyPickItem.consumeClick()) advanceAxis();
    }

    boolean scroll(double delta) {
        if (delta == 0) return false;
        if (state.outline.scroll(Minecraft.getInstance(),delta)) return true;
        var editor = state.shapeEditor();
        if (editor != null && state.adjusting()) {
            var mc = Minecraft.getInstance();
            if (state.target.aimingMallet() && editor.active() && (!mc.options.keyShift.isDown()
                    || state.anchor.mode().equals("cube"))) editor.scroll(mc,delta);
            return true;
        }
        if (state.selection != null && (state.sculpting() || state.selection.capturesScroll())) {
            var mc = Minecraft.getInstance();
            if (MalletWheelInput.screen(mc) != null) return false;
            // Validate ownership immediately. The tick resolves the ray once for the whole burst.
            if (state.level != mc.level || state.owner == null || !state.owner.equals(MalletWheelInput.Context.capture(mc.player))
                    || mc.player.getMainHandItem() != state.selection.stack()) {
                state.discardSelection();
                return false;
            }
            if (state.sculpting()) {
                consumeAxisInputs();
                if (state.chisel.scroll(delta)) {
                    // A route may have rendered since the last tick. Save its endpoint before withdrawing Use.
                    if (state.chisel.settings().mode() == ChiselSettings.Mode.TRAIL) state.queries.acknowledge();
                    // A previous reply must never overwrite newer settings, even on the same ray.
                    state.controls.clear();
                    state.withdraw();
                }
                return true;
            }
            if (!state.extruding()) return true;
            consumeAxisInputs();
            if (state.handles.scroll(mc,delta)) return true;
            extrusionFace = state.selection.surface().cycle().scroll(state.controls,extrusionFace,delta,movement(extrusionFace,delta));
            if (state.controls.adjusting() && state.preview != null) state.withdraw();
            return true;
        }
        if (!adjustInput()) return false;
        if (!state.anchor.radiusOnly()) consumeAxisInputs();
        if (state.handles.scroll(Minecraft.getInstance(),delta)) return true;
        if (state.anchor.radiusOnly()) return enqueue("radius", delta);
        if (MalletControls.transforms(state.anchor.mode())) {
            var positive = move.direction();
            state.controls.translate(move.active().action,positive == null ? delta : movement(positive,delta));
            if (state.controls.adjusting() && state.preview != null) state.withdraw();
            return true;
        }
        String field = activeAxis(state.anchor.shape());
        return enqueue(field,switch (field) {
            case "up", "elevation" -> movement(Direction.UP,delta);
            case "forward" -> movement(state.facing,delta);
            case "right" -> movement(state.facing.getClockWise(),delta);
            default -> delta;
        });
    }

    private boolean enqueue(String axis, double delta) {
        if (axis.isEmpty()) return false;
        state.controls.enqueue(axis, delta);
        if (state.controls.adjusting() && state.preview != null) state.withdraw();
        return true;
    }
}
