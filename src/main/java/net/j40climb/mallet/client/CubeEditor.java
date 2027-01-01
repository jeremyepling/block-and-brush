package net.j40climb.mallet.client;

import java.util.List;
import net.j40climb.mallet.BrushPackets.Step;
import net.j40climb.mallet.CubeFrame;
import net.j40climb.mallet.CubeFrame.Handle;
import net.j40climb.mallet.ToolTarget;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

/** Resizing and stepping back preserve the chosen fill. */
final class CubeEditor extends ShapeEditor<CubeFrame,Handle> {
    private boolean solid;

    CubeEditor(WorkshopSelection state) { super(state); }

    @Override void clear() {
        super.clear();
        solid = false;
    }

    @Override List<Step> offsets() { return current.offsets(base,solid); }

    @Override boolean valid(CubeFrame frame) {
        return frame.inRange(base) && loaded(frame.low(),frame.high());
    }

    private CubeDrag pick(Minecraft mc) {
        return CubeDrag.pick(current,mc.player.getEyePosition(),ToolTarget.look(mc.player));
    }

    @Override Handle pickHandle(Minecraft mc) {
        var hit = pick(mc);
        return hit == null ? null : hit.handle();
    }

    @Override void grabAtCursor(Minecraft mc) {
        var hit = pick(mc);
        if (hit != null) begin(mc,hit.handle(),hit.point());
    }

    private Vec3 right(Minecraft mc) {
        float yaw = grabbing() ? grab.yaw() : mc.player.getYRot();
        return mc.player.calculateViewVector(0,yaw+90);
    }

    private Vec3 up(Minecraft mc) {
        float yaw = grabbing() ? grab.yaw() : mc.player.getYRot();
        float pitch = grabbing() ? grab.pitch() : mc.player.getXRot();
        return mc.player.calculateViewVector(pitch-90,yaw);
    }

    @Override Hint hint(Minecraft mc, Handle handle) {
        var drag = grabbing() ? new CubeDrag(handle,grab.cursor()) : pick(mc);
        if (drag == null) return null;
        var eye = grabbing() ? grab.eye() : mc.player.getEyePosition();
        String key = handle.corner() ? "scale_cube" : drag.pullToExpand(eye) ? "pull_face" : "drag_face";
        return new Hint(drag.direction(grabbing() ? grab.start() : current,eye,right(mc),up(mc)),key,grabbing());
    }

    @Override CubeFrame resize(Minecraft mc) {
        var drag = new CubeDrag(grab.handle(),grab.cursor());
        var target = drag.resize(grab.start(),grab.eye(),mc.player.getEyePosition(),ToolTarget.look(mc.player),up(mc));
        return target != null && target.inRange(base) ? target : null;
    }

    @Override CubeFrame nudge(Handle handle, int count) {
        if (handle.corner()) return scrollStart.scale(handle,current.longest()+count);
        return current.move(handle.face(),count * handle.face().getAxisDirection().getStep());
    }

    @Override void scroll(Minecraft mc, double delta) {
        if (scrollMode() && !mc.options.keyShift.isDown()) {
            super.scroll(mc,delta);
            return;
        }
        if ((wheel.steps("fill",delta) & 1) == 0) return;
        solid = !solid;
        invalidate();
    }
}
