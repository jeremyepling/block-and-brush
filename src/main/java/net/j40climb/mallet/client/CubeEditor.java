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
    private boolean limited;

    CubeEditor(WorkshopSelection state) { super(state); }

    @Override void clear() {
        super.clear();
        solid = false;
        limited = false;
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
        if (hit != null) {
            limited = false;
            begin(mc,hit.handle(),hit.point());
        }
    }

    boolean limited() { return grabbing() && limited; }

    CubeDrag.Tether tether(Minecraft mc, CubeFrame visible) {
        if (!grabbing() || !grab.handle().corner()) return null;
        return new CubeDrag(grab.handle(),grab.cursor()).tether(visible,mc.player.getEyePosition(),ToolTarget.look(mc.player));
    }

    @Override Hint hint(Minecraft mc, Handle handle) {
        var drag = grabbing() ? new CubeDrag(handle,grab.cursor()) : pick(mc);
        if (drag == null) return null;
        boolean fixed = grabbing() && !handle.corner();
        var eye = fixed ? grab.eye() : mc.player.getEyePosition();
        float yaw = fixed ? grab.yaw() : mc.player.getYRot();
        float pitch = fixed ? grab.pitch() : mc.player.getXRot();
        var right = mc.player.calculateViewVector(0,yaw+90);
        var up = mc.player.calculateViewVector(pitch-90,yaw);
        String key = handle.corner() ? "scale_cube" : drag.pullToExpand(eye) ? "pull_face" : "drag_face";
        return new Hint(drag.direction(grabbing() ? grab.start() : current,eye,right,up),key,grabbing());
    }

    @Override CubeFrame resize(Minecraft mc) {
        var drag = new CubeDrag(grab.handle(),grab.cursor());
        var up = mc.player.calculateViewVector(grab.pitch()-90,grab.yaw());
        if (grab.handle().corner()) {
            var projection = drag.project(grab.start(),current,grab.eye(),mc.player.getEyePosition(),
                    ToolTarget.look(mc.player),up,this::valid);
            limited = projection.limited();
            return projection.frame();
        }
        var target = drag.resize(grab.start(),grab.eye(),mc.player.getEyePosition(),ToolTarget.look(mc.player),up);
        return target != null && target.inRange(base) ? target : null;
    }

    @Override CubeFrame nudge(Handle handle, int count) {
        if (handle.corner()) return scrollStart.scale(handle,current.longest()+count);
        return current.move(handle.face(),count * handle.face().getAxisDirection().getStep());
    }

    @Override void scroll(Minecraft mc, double delta) {
        if (!mc.options.keyShift.isDown()) {
            super.scroll(mc,delta);
            return;
        }
        if ((wheel.steps("fill",delta) & 1) == 0) return;
        solid = !solid;
        invalidate();
    }
}
