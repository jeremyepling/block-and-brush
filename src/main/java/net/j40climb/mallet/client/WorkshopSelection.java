package net.j40climb.mallet.client;

import java.util.*;
import net.j40climb.mallet.BrushPackets.Action;
import net.j40climb.mallet.MalletPreview;
import net.j40climb.mallet.RectanglePlane;
import net.j40climb.mallet.Tool;
import net.j40climb.mallet.client.WorkshopTargeting.Aim;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;

/** Active pins and the matching preview belong to one player, level and equipped stack. */
final class WorkshopSelection {
    final SelectionChoice choice = new SelectionChoice();
    final WorkshopRender view = new WorkshopRender(this);
    final WorkshopInput input = new WorkshopInput(this);
    final RectangleEditor rectangle = new RectangleEditor(this);
    final CubeEditor cube = new CubeEditor(this);
    final DirectHandles handles = new DirectHandles(this);
    final OutlineHandles outline = new OutlineHandles(this);
    final WorkshopQueries queries = new WorkshopQueries(this);
    final WorkshopTargeting target = new WorkshopTargeting(this);
    final RenderedRevision revision = new RenderedRevision();
    final MalletControls controls = new MalletControls();
    final ChiselControls chisel = new ChiselControls();

    ClientLevel level;
    MalletWheelInput.Context owner;
    Aim aim;
    MalletPreview preview;
    Direction facing;
    Selection anchored;
    // Queue input immediately after SELECT. Only a fresh server reply can arm Use.
    record SurfacePin(long id, Aim aim, MalletControls.ExtrudeCycle cycle) {}
    record Selection(ItemStack stack, String mode, SurfacePin surface, RectanglePlane plane) {
        boolean capturesScroll() { return surface != null; }
    }
    Selection selection;
    Aim recenter;
    MalletControls.Anchor anchor;

    void bind(Minecraft mc, MalletWheelInput.Context next) {
        outline.clear();
        handles.clear();
        level = mc.level;
        owner = next;
        choice.mode("");
        if (next != null && next.item().tool != Tool.CHISEL && mc.getConnection() != null)
            net.j40climb.mallet.BrushNetwork.send("tool_mode",0,null);
    }

    void modeChanged(String mode) {
        if (owner == null || !owner.item().tool.modes.contains(mode)) return;
        boolean alternate = choice.alternate();
        boolean air = choice.air();
        choice.mode(mode, BrushClient.selection() != null);
        if (alternate && !choice.alternate() || air && !choice.air()) {
            resetAim();
            queries.expedite();
        }
    }

    boolean corners(String mode) { return Tool.usesCorners(mode,choice.alternate()); }

    void accept(long id, MalletPreview value) {
        boolean surfaceMode = Tool.usesSurface(value.shape());
        boolean confirmed = surfaceMode ? !value.selected().isEmpty() : anchor == null && !value.vertices().isEmpty();
        boolean firstBoxPoint = surfaceMode && choice.box() && !confirmed && !value.vertices().isEmpty();
        if (surfaceMode && confirmed && (selection == null || selection.surface() == null)) {
            discardSelection();
            return;
        }
        selection = confirmed || firstBoxPoint ? new Selection(Minecraft.getInstance().player.getMainHandItem(),value.mode(),
                surfaceMode && confirmed ? selection.surface() : null,
                selection == null ? null : selection.plane()) : null;
        input.confirm(value,confirmed && surfaceMode);
        if (controls.adjusting()) {
            // Show progress during continuous scrolling, without granting Use on an intermediate offer.
            if (surfaceMode && !value.equals(view.visual)) {
                view.visual = value;
                view.refreshGhost(value);
            }
            return;
        }
        boolean unchanged = value.equals(preview);
        if (!unchanged) {
            preview = view.visual = value;
            view.refreshGhost();
        } else if (MalletGhost.airGuide(value)) {
            // Air is local context, so it can change without changing the server's cut plan.
            view.refreshGhost();
        }
        revision.offer(id, unchanged);
    }

    void resetAim() {
        view.resetAim();
        recenter = null;
        queries.clearAim();
        if (anchor != null) release(corners(anchor.mode()) ? Action.CANCEL : Action.RELEASE);
        aim = null;
        if (selection != null && selection.capturesScroll()) controls.retargetExtrude();
        else controls.clear();
        withdraw();
    }

    void retarget() {
        recenter = null;
        queries.retarget();
        if (selection != null && selection.capturesScroll()) controls.retargetExtrude();
        else controls.clear();
        withdraw();
    }

    void withdraw() {
        if (revision.clear()) queries.action(0,Action.DISPLAY);
        preview = null;
    }

    void invalidateMallet() {
        outline.clear();
        if (owner != null && owner.item().tool != Tool.BRUSH) {
            selection = null;
            forgetAnchor();
            resetAim();
            queries.expedite();
        }
    }

    boolean adjusting() {
        if (anchor == null) return false;
        var mc = Minecraft.getInstance();
        return owner != null && level == mc.level && owner.equals(MalletWheelInput.Context.capture(mc.player))
                && anchored.stack() == mc.player.getMainHandItem() && MalletWheelInput.screen(mc) == null;
    }

    ShapeEditor<?,?> shapeEditor() {
        return rectangle.active() ? rectangle : cube.active() ? cube : null;
    }

    void forgetAnchor() {
        handles.clear();
        rectangle.clear();
        cube.clear();
        anchor = null;
        revision.clear();
        anchored = null;
        input.move = null;
        input.resetAxis();
    }

    void release(Action action) {
        queries.action(anchor.id(),action);
        forgetAnchor();
        queries.expedite();
    }

    void discardSelection() {
        handles.clear();
        outline.clear();
        queries.action(0,Action.DISCARD);
        selection = null;
        chisel.reset();
        revision.clear();
        queries.expedite();
        resetAim();
    }

    boolean extruding() {
        return selection != null && selection.capturesScroll() && input.extrusionFace != null;
    }

    boolean sculpting() {
        return selection != null && owner != null && owner.item().tool == Tool.CHISEL;
    }

    boolean previewReady() {
        return revision.ready() && !controls.adjusting() && view.preview() != null;
    }

    void lock(List<BlockPos> blocks) {
        var mc = Minecraft.getInstance();
        var context = MalletWheelInput.Context.capture(mc.player);
        if (context == null || context.item().tool != Tool.BRUSH) {
            // A brush cancellation can arrive after swapping to another tool. Let updateAim bind it.
            view.clearLocked();
            return;
        }
        if (selection != null) discardSelection();
        resetAim();
        if (level != mc.level || !context.equals(owner)) bind(mc, context);
        var brush = BrushClient.selection();
        if (brush != null) modeChanged(brush.settings().wheelMode());
        view.lock(blocks);
    }
}
