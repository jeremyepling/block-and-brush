package net.j40climb.mallet.client;

import java.util.List;
import net.j40climb.mallet.client.WorkshopTarget.Line;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/** All manipulation arrows point toward extension. The HUD shows how to drag. */
final class MalletArrows {
    static final int IDLE = 0xffbdffee, HOT = 0xffffce62, GRAB = 0xff90ffe0, GOLD = 0xffffdf85;
    static final Vec3 UP = new Vec3(0,1,0);
    private MalletArrows() {}

    static Vec3 vector(Direction side) { return new Vec3(side.getStepX(),side.getStepY(),side.getStepZ()); }

    static void arrow(List<Line> lines, Vec3 origin, Vec3 direction, int color) {
        Vec3 axis = direction.normalize();
        Vec3 right = axis.cross(Math.abs(axis.y) < .9 ? UP : new Vec3(1,0,0)).normalize();
        Vec3 up = axis.cross(right);
        var tip = origin.add(axis);
        var shoulder = origin.add(axis.scale(.65));
        stroke(lines, origin.add(axis.scale(.016)), tip, color);
        for (int sign = -1; sign <= 1; sign += 2) {
            stroke(lines,tip,shoulder.add(right.scale(.18*sign)),color);
            stroke(lines,tip,shoulder.add(up.scale(.18*sign)),color);
        }
    }

    static void stroke(List<Line> lines, Vec3 a, Vec3 b, int color) {
        lines.add(new Line(a.x,a.y,a.z,b.x,b.y,b.z,color));
    }

    static void tether(List<Line> lines, CubeDrag.Tether t, Vec3 eye) {
        var delta = t.aim().subtract(t.corner());
        if (delta.lengthSqr() < .16) return;
        int count = Math.clamp((int)Math.ceil(delta.length()*4),2,96);
        for (int i=0; i<count; i++) {
            stroke(lines,t.corner().add(delta.scale((double)i/count)),
                    t.corner().add(delta.scale((i+.45)/count)),0x9490ffe0);
        }
        var view = t.aim().subtract(eye).normalize();
        var u = view.cross(Math.abs(view.y)<.95 ? UP : new Vec3(1,0,0)).normalize().scale(.11);
        var v = view.cross(u);
        for (int a=-1;a<=1;a+=2) for (int b=-1;b<=1;b+=2)
            stroke(lines,t.aim().add(u.scale(a)),t.aim().add(v.scale(b)),GRAB);
    }
}
