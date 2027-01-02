package net.j40climb.mallet.client;

import java.util.ArrayList;
import java.util.List;
import net.j40climb.mallet.BrushPackets.Action;
import net.j40climb.mallet.client.WorkshopTarget.Line;
import net.j40climb.mallet.client.WorkshopTargeting.Aim;
import net.j40climb.mallet.edit.LineDraft;
import net.j40climb.mallet.edit.Plan.Point;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/** A drag owns the current Outline selection. Only the server moves the clicked vertices. */
final class OutlineHandles {
    private final WorkshopSelection state;
    private LineDraft.Handle grab;
    private boolean focused;
    private Aim released;
    private List<BlockPos> vertices;
    private LineDraft draft;

    OutlineHandles(WorkshopSelection state) { this.state = state; }

    boolean grabbing() { return grab != null; }

    void clear() {
        grab = null;
        released = null;
        vertices = null;
        draft = null;
    }

    private boolean active() {
        return state.selection != null && state.selection.mode().equals("line")
                && state.choice.mode().equals("line") && !state.choice.alternate();
    }

    private static Point point(BlockPos pos) { return new Point(pos.getX(),pos.getY(),pos.getZ()); }

    private BlockPos target() {
        return state.choice.air() ? state.aim.pos() : state.aim.pos().relative(state.aim.side());
    }

    private LineDraft.Handle hover() {
        if (!active() || state.aim == null) return null;
        if (grabbing()) return grab;
        if (!state.previewReady()) return null;
        if (vertices != state.preview.vertices()) {
            vertices = state.preview.vertices();
            draft = new LineDraft(vertices.stream().map(OutlineHandles::point).toList());
        }
        return draft.pick(point(target()));
    }

    boolean attack(Minecraft mc) {
        if (!mc.options.keyAttack.isDown()) return false;
        var handle = hover();
        if (handle == null) return false;
        grab = handle;
        focused = mc.isWindowActive();
        send(Action.LINE_GRAB);
        return true;
    }

    private void send(Action action) {
        long id = action == Action.LINE_GRAB || action == Action.LINE_DROP ? state.queries.consume() : 0;
        state.queries.action(id,action);
        state.retarget();
    }

    boolean back() {
        if (!active()) return false;
        send(grabbing() ? Action.LINE_CANCEL : Action.LINE_BACK);
        clear();
        return true;
    }

    void tick(Minecraft mc) {
        if (!grabbing()) return;
        if (!active()) {
            clear();
            return;
        }
        if (focused && !mc.isWindowActive() || MalletWheelInput.screen(mc) != null) {
            back();
            return;
        }
        if (released == null && mc.options.keyAttack.isDown()) return;
        // A fast release may precede the reply. Never accept a later ray as its destination.
        if (state.aim == null || released != null && !released.equals(state.aim)) {
            back();
            return;
        }
        released = state.aim;
        if (!state.previewReady()) return;
        send(Action.LINE_DROP);
        clear();
    }

    boolean scroll(Minecraft mc, double delta) { return grabbing(); }

    ShapeEditor.Hint hint(Minecraft mc) {
        if (mc.options.keyAttack.isUnbound() || !mc.options.getCameraType().isFirstPerson()) return null;
        var handle = hover();
        return handle == null ? null : new ShapeEditor.Hint(handle.vertex() ? 1 : 0,
                handle.vertex() ? "drag_corner" : "drag_face",grabbing());
    }

    List<Line> lines(Minecraft mc, List<Line> base) {
        var handle = hover();
        if (handle == null || base.isEmpty()) return base;
        var lines = new ArrayList<>(base);
        var center = Vec3.atCenterOf(target());
        var eye = mc.player.getEyePosition().subtract(center).normalize();
        var front = center.add(eye.scale(.51 / Math.max(.001,Math.max(Math.abs(eye.x),
                Math.max(Math.abs(eye.y),Math.abs(eye.z))))));
        var axis = mc.player.calculateViewVector(0,mc.player.getYRot()+90);
        if (handle.vertex()) axis = axis.add(mc.player.calculateViewVector(mc.player.getXRot()+90,mc.player.getYRot()));
        int color = grabbing() ? MalletArrows.GRAB : MalletArrows.HOT;
        MalletArrows.arrow(lines,front,axis,color);
        MalletArrows.arrow(lines,front,axis.scale(-1),color);
        return lines;
    }
}
