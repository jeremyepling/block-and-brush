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
    static final double CORNER_INSET = .18;
    private static final double CORNER_RANGE = .36;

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
        var plane = new RectanglePlane(frame.low(),face);
        Direction u = nearSide(frame,hit,plane.u()), v = nearSide(frame,hit,plane.v());
        var handle = u != null && v != null ? new Handle(face,u,v) : Handle.faceOnly(face);
        return new CubeDrag(handle,hit);
    }

    private static Direction nearSide(CubeFrame frame, Vec3 point, Axis axis) {
        double coordinate = point.get(axis);
        if (coordinate-frame.low().get(axis) < CORNER_RANGE)
            return Direction.fromAxisAndDirection(axis,Direction.AxisDirection.NEGATIVE);
        if (frame.high().get(axis)+1-coordinate < CORNER_RANGE)
            return Direction.fromAxisAndDirection(axis,Direction.AxisDirection.POSITIVE);
        return null;
    }

    boolean pullToExpand(Vec3 eye) {
        return handle.face() == RectanglePlane.towardEye(point.subtract(eye));
    }

    // Project the body diagonal into the screen at grab time. Looking down the
    // diagonal itself has no projected direction, so use vertical movement then.
    private Vec3 scaleDirection(CubeFrame start, Vec3 eye, Vec3 up) {
        Vec3 diagonal = new Vec3(extent(start,Axis.X),extent(start,Axis.Y),extent(start,Axis.Z));
        Vec3 view = point.subtract(eye).normalize();
        Vec3 projected = diagonal.subtract(view.scale(diagonal.dot(view)));
        return projected.lengthSqr() < .04*diagonal.lengthSqr() ? up : projected.normalize();
    }

    private int extent(CubeFrame frame, Axis axis) {
        return frame.size(axis)*handle.side(axis).getAxisDirection().getStep();
    }

    int direction(CubeFrame start, Vec3 eye, Vec3 right, Vec3 up) {
        if (handle.corner()) {
            Vec3 outward = scaleDirection(start,eye,up);
            return RectangleCursor.direction(outward.dot(right),-outward.dot(up));
        }
        var axis = handle.face().getAxis();
        if (axis == RectanglePlane.towardEye(point.subtract(eye)).getAxis()) return 2;
        return RectangleCursor.direction(right.get(axis),-up.get(axis));
    }

    CubeFrame resize(CubeFrame start, Vec3 startEye, Vec3 eye, Vec3 look, Vec3 up) {
        Direction toward = RectanglePlane.towardEye(point.subtract(startEye));
        Axis depth = toward.getAxis();
        Vec3 ray = look.normalize();
        if (Math.abs(ray.get(depth)) < 1e-6) return null;
        double distance = (point.get(depth)-eye.get(depth))/ray.get(depth);
        if (distance <= 0 || distance > ToolTarget.REACH) return null;
        Vec3 delta = eye.add(ray.scale(distance)).subtract(point);
        if (handle.corner()) {
            // One diagonal block of pointer travel changes the longest side by one.
            double travel = delta.dot(scaleDirection(start,startEye,up))/Math.sqrt(2);
            return start.scale(handle,start.longest()+(int)Math.round(travel));
        }
        // Push up and away or pull down and toward the viewer. Keep the original
        // camera basis even when the face passes the player during the gesture.
        Axis axis = handle.face().getAxis();
        double amount = axis == depth ? -delta.dot(up)*toward.getAxisDirection().getStep() : delta.get(axis);
        return start.move(handle.face(),(int)Math.round(amount));
    }
}
