package net.j40climb.mallet.client;

import java.util.*;
import net.j40climb.mallet.MalletPreview;
import net.j40climb.mallet.Tool;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/** Shared entry points for loader hooks, rendering and the HUD. */
public final class WorkshopTarget {
    public record Line(double x1, double y1, double z1, double x2, double y2, double z2, int color) {
        Line(double x1, double y1, double z1, double x2, double y2, double z2) {
            this(x1, y1, z1, x2, y2, z2, WorkshopOutline.PREVIEW);
        }
    }

    static final String AXIS = "key.block_and_brush.axis";
    static final int DEFAULT_AXIS = com.mojang.blaze3d.platform.InputConstants.KEY_GRAVE;
    // Keep the original key ID so existing comparison keybindings carry over to Cube.
    static final String RECTANGLE = "key.block_and_brush.rectangle_gesture";
    static final int DEFAULT_RECTANGLE = com.mojang.blaze3d.platform.InputConstants.KEY_M;
    private static final WorkshopSelection state = new WorkshopSelection();
    private static KeyMapping comparison;

    private WorkshopTarget() {}

    static void tick(Minecraft mc) {
        if (!mc.options.keyUse.isDown()) state.input.waitForRelease = false;
        state.target.updateAim(mc, MalletWheelInput.Context.capture(mc.player));
        // Keyboard presses are handled once by the key event. Drain repeats here,
        // and use the queued clicks only if the player bound a mouse button.
        while (comparison != null && comparison.consumeClick()) {
            var editor = comparisonEditor();
            if (editor != null && comparison.saveString().startsWith("key.mouse.")) editor.cycle(mc);
        }
        state.rectangle.tick(mc);
        state.cube.tick(mc);
        state.handles.tick(mc);
        state.outline.tick(mc);
        state.input.updateAxis();
        state.view.tick(mc);
        state.queries.tick();
    }

    /** Suppress the vanilla outline while the first complete Block & Brush frame is pending. */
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

    static int selectedCount() { return state.view.brushSelection.size(); }
    static String brushMode() {
        return state.queries.brushMode == null || state.queries.brushMode.isEmpty() ? state.choice.mode() : state.queries.brushMode;
    }

    public static void modeChanged(String mode) { state.modeChanged(mode); }
    static boolean boxSelection() { return state.choice.box(); }
    static boolean alternateSelection() { return state.choice.alternate(); }
    static String selectionLabel() { return state.choice.label(); }
    static boolean canSwitchSelection() { return state.input.canSwitchSelection(); }

    static String boxDimensions(BlockPos start) {
        if (state.aim == null || state.aim.miss()) return "";
        var end = state.aim.pos();
        return (Math.abs(start.getX() - end.getX()) + 1) + "×" + (Math.abs(start.getY() - end.getY()) + 1)
                + "×" + (Math.abs(start.getZ() - end.getZ()) + 1);
    }

    static void refreshBox() {
        state.view.clearHover();
        state.queries.clearAim();
        state.queries.expedite();
    }

    static boolean aimingAtBlock() { return state.target.aimingAtBlock(); }

    public static List<Line> lines() { return state.view.lines(); }
    public static List<Line> renderLines() { return state.view.renderLines(); }
    public static MalletPreview preview() { return state.view.preview(); }
    static MalletPreview visualPreview() { return state.view.visualPreview(); }
    static MalletMeasure measure() { return state.view.measure(); }
    public static List<MalletGhost.Face> faces() { return state.view.faces(); }
    public static List<MalletGhost.Face> faces(Vec3 camera) { return state.view.faces(camera); }

    public static void receive(long id, MalletPreview value) { state.queries.receive(id,value); }
    public static void receive(long id, List<BlockPos> blocks, String mode) { state.queries.receive(id,blocks,mode); }

    public static void invalidateMallet() { state.invalidateMallet(); }
    static boolean adjusting() { return state.adjusting(); }
    static boolean previewReady() { return state.previewReady(); }
    public static void lock(List<BlockPos> blocks) { state.lock(blocks); }

    static void bindAdjustment(KeyMapping axis) { state.input.bindAdjustment(axis); }
    static void bindRectangle(KeyMapping key) { comparison = key; }
    static KeyMapping comparisonKey() { return comparison; }
    static ShapeEditor<?,?> comparisonEditor() {
        return switch (state.choice.mode()) {
            case "rectangle" -> state.rectangle;
            case "cube", "break" -> state.cube;
            default -> null;
        };
    }
    static String rectangleGesture() { return state.rectangle.gesture(); }
    static RectangleEditor rectangle() { return state.rectangle; }
    static CubeEditor cube() { return state.cube; }
    static ShapeEditor<?,?> shapeEditor() { return state.shapeEditor(); }
    static boolean advancedSettings() { return state.handles.usingSettings(); }
    static ShapeEditor.Hint dragHint(Minecraft mc) {
        var editor = state.shapeEditor();
        if (editor != null) return editor.dragHint(mc);
        var handle = state.handles.hint(mc);
        return handle != null ? handle : state.outline.hint(mc);
    }
    static Direction.Axis rectangleNormal() {
        var pin = state.anchored != null ? state.anchored : state.selection;
        return pin == null || pin.plane() == null ? Direction.Axis.Y : pin.plane().normal();
    }
    static KeyMapping axisKey() { return state.input.axisKey(); }
    static String chiselAxis() { return state.input.chiselAxis(); }
    static MalletControls.Axis axis() { return state.input.axis(); }
    static boolean secondaryAxis() { return state.input.secondaryAxis(); }
    static boolean moving() { return state.input.moving(); }
    static MalletControls.Axis nextAxis() { return state.input.nextAxis(); }
    static MalletControls.RoofAxis roofAxis() { return state.input.roofAxis(); }
    static MalletControls.RoofAxis nextRoofAxis() { return state.input.nextRoofAxis(); }
    static Direction arrowDirection(MalletPreview value) { return state.input.arrowDirection(value); }
    public static boolean cancelAnchor() { return state.input.cancelAnchor(); }
    public static boolean toggleAnchor() { return state.input.toggleAnchor(); }
    static MalletControls.ExtrudeCycle extrusion() { return state.input.extrusion(); }
    static boolean adjustingRows() { return state.input.adjustingRows(); }
    static Direction extrusionFace() { return state.input.extrusionFace(); }
    public static boolean waitingForPreview() { return state.input.waitingForPreview(); }
    public static boolean cycleAxis() { return state.input.cycleAxis(); }
    static String activeAxis(String shape) { return state.input.activeAxis(shape); }
    static MalletControls.MoveCycle moveCycle() { return state.input.move; }
    static Direction.Axis motionAxis() { return state.input.motionAxis(); }
    public static boolean scroll(double delta) { return state.input.scroll(delta); }
}
