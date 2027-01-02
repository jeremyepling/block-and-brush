package net.j40climb.mallet.client;

import java.util.List;
import net.j40climb.mallet.BrushPackets.Step;
import net.j40climb.mallet.RectangleFrame;
import net.j40climb.mallet.RectanglePlane;
import net.j40climb.mallet.ToolTarget;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/** Transient input for one locked Rectangle. A gesture edits the draft, never the world. */
final class RectangleEditor extends ShapeEditor<RectangleFrame, RectangleEditor.Handle> {
    enum Handle {
        SW(-1,-1), S(0,-1), SE(1,-1), W(-1,0), CENTER(0,0), E(1,0), NW(-1,1), N(0,1), NE(1,1);
        final int u, v;
        Handle(int u, int v) { this.u = u; this.v = v; }

        static double position(int side, int min, int max) {
            double inset = min == max ? .15 : min+1 == max ? .32 : .5;
            return side < 0 ? min+inset : side > 0 ? max+1-inset : (min+max+1)*.5;
        }
        double x(RectangleFrame f) { return position(u,f.u0(),f.u1()); }
        double y(RectangleFrame f) { return position(v,f.v0(),f.v1()); }

        static Handle at(RectangleFrame box, Vec3 hit) {
            if (hit == null) return null;
            double x = hit.get(box.plane().u()), y = hit.get(box.plane().v());
            if (x < box.u0()-.15 || x > box.u1()+1.15 || y < box.v0()-.15 || y > box.v1()+1.15) return null;
            int u = side(x,box.u0(),box.u1()), v = side(y,box.v0(),box.v1());
            for (Handle h : values()) if (h.u == u && h.v == v) return h;
            return null;
        }

        private static int side(double value, int min, int max) {
            double margin = Math.min(.9,(max-min+1)*.30);
            return value < min+margin ? -1 : value > max+1-margin ? 1 : 0;
        }

        RectangleFrame nudge(RectangleFrame box, int count) {
            return box.resize(u,v,u*count,v*count,this == CENTER ? count : 0);
        }
    }

    RectangleEditor(WorkshopSelection state) { super(state); }

    @Override Hint hint(Minecraft mc, Handle handle) {
        String key = handle == Handle.CENTER ? "drag_layer" : handle.u != 0 && handle.v != 0 ? "drag_corner" : "drag_face";
        return new Hint(cursorDirection(mc,handle),key,grabbing());
    }

    private int cursorDirection(Minecraft mc, Handle handle) {
        // Project the resize direction onto the screen so opposite sides of a wall
        // mirror the diagonals. The center always uses vertical motion for depth.
        if (handle == Handle.CENTER) return 2;
        var plane = current.plane();
        float yaw = mc.player.getYRot();
        var right = mc.player.calculateViewVector(0,yaw+90);
        var down = mc.player.calculateViewVector(mc.player.getXRot()+90,yaw);
        double x = handle.u * right.get(plane.u()) + handle.v * right.get(plane.v());
        double y = handle.u * down.get(plane.u()) + handle.v * down.get(plane.v());
        return RectangleCursor.direction(x,y);
    }

    void lock(RectanglePlane plane, BlockPos end) {
        lock(RectangleFrame.between(plane,end));
    }

    @Override List<Step> offsets() { return current.offsets(base); }

    @Override boolean valid(RectangleFrame frame) {
        return frame.inRange(base) && loaded(frame.corner(false,false),frame.corner(true,true));
    }

    static double front(RectangleFrame box, Vec3 eye) {
        return eye.get(box.plane().normal()) < box.depth()+.5 ? box.depth()-.005 : box.depth()+1.005;
    }

    private static Vec3 cursor(Minecraft mc, RectangleFrame box) {
        Vec3 eye = mc.player.getEyePosition();
        return box.plane().project(eye,ToolTarget.look(mc.player),front(box,eye));
    }

    @Override Handle pickHandle(Minecraft mc) { return Handle.at(current,cursor(mc,current)); }

    @Override RectangleFrame nudge(Handle handle, int count) { return handle.nudge(current,count); }

    @Override void grabAtCursor(Minecraft mc) {
        var hit = cursor(mc,current);
        var handle = Handle.at(current,hit);
        if (handle != null) begin(mc,handle,hit);
    }

    @Override RectangleFrame resize(Minecraft mc) {
        var start = grab.start();
        var h = grab.handle();
        if (h == Handle.CENTER) {
            // The normal can point straight into the camera. Vertical motion still adjusts depth.
            int towardEye = grab.eye().get(start.plane().normal()) > start.depth()+.5 ? 1 : -1;
            return h.nudge(start,Math.round((mc.player.getXRot()-grab.pitch())/4)*towardEye*start.plane().sign());
        }
        Vec3 hit = cursor(mc,start);
        if (hit == null) return null;
        Vec3 delta = hit.subtract(grab.cursor());
        int du = (int)Math.round(delta.get(start.plane().u()));
        int dv = (int)Math.round(delta.get(start.plane().v()));
        var target = start.resize(h.u,h.v,du,dv,0);
        return target.inRange(base) ? target : null;
    }
}
