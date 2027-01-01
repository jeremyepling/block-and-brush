package net.j40climb.mallet.client;

import net.j40climb.mallet.CubeFrame;
import net.j40climb.mallet.CubeFrame.Handle;
import net.j40climb.mallet.RectanglePlane;
import net.j40climb.mallet.ToolTarget;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.world.phys.Vec3;

/** Pick the first surface reached, then keep one projection plane for the entire gesture. */
record CubeDrag(Handle handle, Vec3 point) {
    private static final double EDGE = .28;

    static CubeDrag pick(CubeFrame frame, Vec3 eye, Vec3 look) {
        Vec3 ray = look.normalize();
        double nearest = ToolTarget.REACH;
        Direction face = null;
        Vec3 hit = null;
        for (var side : Direction.values()) {
            Axis axis = side.getAxis();
            if (Math.abs(ray.get(axis)) < 1e-6) continue;
            double t = (frame.boundary(side)-eye.get(axis))/ray.get(axis);
            if (t <= 0 || t > nearest) continue;
            Vec3 p = eye.add(ray.scale(t));
            if (p.x < frame.low().getX()-1e-6 || p.x > frame.high().getX()+1.000001
                    || p.y < frame.low().getY()-1e-6 || p.y > frame.high().getY()+1.000001
                    || p.z < frame.low().getZ()-1e-6 || p.z > frame.high().getZ()+1.000001) continue;
            nearest = t;
            face = side;
            hit = p;
        }
        if (face == null) return null;
        Direction adjacent = null;
        double distance = EDGE;
        for (var side : Direction.values()) {
            if (side.getAxis() == face.getAxis()) continue;
            double gap = Math.abs(hit.get(side.getAxis())-frame.boundary(side));
            if (gap < distance) {
                distance = gap;
                adjacent = side;
            }
        }
        return new CubeDrag(new Handle(face,adjacent),hit);
    }

    /** The most face-on plane remains usable when the edge itself is parallel to the view. */
    private Axis depth(Vec3 eye) { return RectanglePlane.towardEye(point.subtract(eye)).getAxis(); }

    private Axis control(Direction side, Axis depth, Vec3 up) {
        if (side.getAxis() != depth) return side.getAxis();
        // A side pointing at the camera has no useful projected length. Use the free
        // screen axis, preferring vertical motion as on the Rectangle center grip.
        Axis free = null;
        for (Axis axis : Axis.values()) {
            if (axis == depth || axis == handle.face().getAxis()
                    || handle.edge() && axis == handle.adjacent().getAxis()) continue;
            if (free == null || Math.abs(up.get(axis)) > Math.abs(up.get(free))) free = axis;
        }
        return free;
    }

    int direction(Vec3 eye, Vec3 right, Vec3 up) {
        if (handle.edge()) return RectangleCursor.BOTH;
        Axis axis = control(handle.face(),depth(eye),up);
        return RectangleCursor.direction(right.get(axis),-up.get(axis));
    }

    CubeFrame resize(CubeFrame start, Vec3 startEye, Vec3 eye, Vec3 look, Vec3 right, Vec3 up) {
        Axis depth = depth(startEye);
        Vec3 ray = look.normalize();
        if (Math.abs(ray.get(depth)) < 1e-6) return null;
        double distance = (point.get(depth)-eye.get(depth))/ray.get(depth);
        if (distance <= 0 || distance > ToolTarget.REACH) return null;
        Vec3 delta = eye.add(ray.scale(distance)).subtract(point);
        var result = move(start,handle.face(),depth,delta,right,up);
        return handle.edge() ? move(result,handle.adjacent(),depth,delta,right,up) : result;
    }

    private CubeFrame move(CubeFrame frame, Direction side, Axis depth, Vec3 delta, Vec3 right, Vec3 up) {
        Axis axis = control(side,depth,up);
        double amount = delta.get(axis);
        if (side.getAxis() == depth) {
            double component = Math.abs(up.get(axis)) >= Math.abs(right.get(axis)) ? up.get(axis) : right.get(axis);
            amount *= Math.signum(component) * side.getAxisDirection().getStep();
        }
        return frame.move(side,(int)Math.round(amount));
    }
}
