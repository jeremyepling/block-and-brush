package net.j40climb.mallet.client;

import java.util.function.Predicate;
import net.j40climb.mallet.CubeFrame;
import net.j40climb.mallet.CubeFrame.Handle;
import net.j40climb.mallet.RectanglePlane;
import net.j40climb.mallet.ToolTarget;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.world.phys.Vec3;

/** Pick the first surface reached. Faces slide on the grab plane, corners follow a body diagonal. */
record CubeDrag(Handle handle, Vec3 point) {
    record Tether(Vec3 corner, Vec3 aim) {}
    record Projection(CubeFrame frame, boolean limited) {}

    static final double CORNER_INSET = .18;
    private static final double CORNER_RANGE = .36;
    // One beyond a face's full travel between opposite reach limits.
    private static final int OVERSHOOT = (int)(2*ToolTarget.REACH)+1;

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

    Tether tether(CubeFrame visible, Vec3 eye, Vec3 look) {
        Vec3 corner = new Vec3(visible.boundary(handle.side(Axis.X)),visible.boundary(handle.side(Axis.Y)),
                visible.boundary(handle.side(Axis.Z)));
        Vec3 ray = look.normalize();
        double depth = corner.subtract(eye).dot(ray);
        return depth > 0 ? new Tether(corner,eye.add(ray.scale(depth))) : null;
    }

    private Vec3 diagonal(CubeFrame start) {
        return new Vec3(extent(start,Axis.X),extent(start,Axis.Y),extent(start,Axis.Z));
    }

    private static boolean endOn(Vec3 offset, Vec3 diagonal) {
        return offset.cross(diagonal).lengthSqr() <= .01*offset.lengthSqr()*diagonal.lengthSqr();
    }

    private int extent(CubeFrame frame, Axis axis) {
        return frame.size(axis)*handle.side(axis).getAxisDirection().getStep();
    }

    int direction(CubeFrame start, Vec3 eye, Vec3 right, Vec3 up) {
        if (handle.corner()) {
            Vec3 offset = point.subtract(eye), diagonal = diagonal(start);
            if (endOn(offset,diagonal)) return 2;
            // Intersect the plane through the eye and the diagonal with the current screen.
            Vec3 normal = offset.cross(diagonal);
            return RectangleCursor.direction(normal.dot(up),normal.dot(right));
        }
        var axis = handle.face().getAxis();
        if (axis == RectanglePlane.towardEye(point.subtract(eye)).getAxis()) return 2;
        return RectangleCursor.direction(right.get(axis),-up.get(axis));
    }

    CubeFrame resize(CubeFrame start, Vec3 startEye, Vec3 eye, Vec3 look, Vec3 up) {
        if (handle.corner()) return project(start,start,startEye,eye,look,up,f -> f.inRange(start)).frame();
        Direction toward = RectanglePlane.towardEye(point.subtract(startEye));
        Axis depth = toward.getAxis();
        Vec3 ray = look.normalize();
        if (Math.abs(ray.get(depth)) < 1e-6) return null;
        double distance = (point.get(depth)-eye.get(depth))/ray.get(depth);
        if (distance <= 0 || distance > ToolTarget.REACH) return null;
        Vec3 delta = eye.add(ray.scale(distance)).subtract(point);
        // Push up and away or pull down and toward the viewer. Keep the original
        // camera basis even when the face passes the player during the gesture.
        Axis axis = handle.face().getAxis();
        double amount = axis == depth ? -delta.dot(up)*toward.getAxisDirection().getStep() : delta.get(axis);
        return start.move(handle.face(),(int)Math.round(amount));
    }

    Projection project(CubeFrame start, CubeFrame current, Vec3 startEye, Vec3 eye, Vec3 look, Vec3 up,
                       Predicate<CubeFrame> valid) {
        // Moving the actual hit by one diagonal step preserves its offset from the grip.
        Vec3 step = diagonal(start).scale(1.0/start.longest());
        Vec3 offset = point.subtract(eye), ray = look.normalize();
        double travel;
        if (endOn(offset,step)) {
            // A diagonal seen head-on collapses to a dot. Use a vertical drag from an
            // end-on grab, or hold the last size when flying across that sightline.
            if (!endOn(point.subtract(startEye),step)) return new Projection(current,false);
            double depth = offset.dot(ray);
            if (depth <= 0) return new Projection(current,true);
            travel = ray.scale(offset.lengthSqr()/depth).subtract(offset).dot(up)/Math.sqrt(2);
        } else {
            // The screen line runs along the intersection of the view plane and
            // the plane containing the eye and diagonal. Its closest point to the
            // crosshair is where that screen direction has zero component.
            Vec3 screen = offset.cross(step).cross(ray);
            double slope = screen.dot(step);
            // Past the vanishing point the unconstrained solution is behind the
            // camera. Continue to the visible end instead of reversing direction.
            travel = slope > 1e-8 ? -screen.dot(offset)/slope : Math.copySign(OVERSHOOT,step.dot(ray));
        }

        int length = start.longest() + (int)Math.round(Math.clamp(travel,-OVERSHOOT,OVERSHOOT));
        CubeFrame target = start.scale(handle,length);
        if (!valid.test(target)) {
            // Nested proportional boxes hit range, cell count or loaded bounds only once.
            int good = start.longest(), bad = target.longest();
            while (Math.abs(good-bad) > 1) {
                int mid = (good+bad)/2;
                if (valid.test(start.scale(handle,mid))) good = mid;
                else bad = mid;
            }
            target = start.scale(handle,good);
        }
        if (offset.add(step.scale(target.longest()-start.longest())).dot(ray) <= 0) return new Projection(current,true);
        return new Projection(target,target.longest() != length);
    }
}
