package net.j40climb.mallet.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.j40climb.mallet.CubeFrame;
import net.j40climb.mallet.CubeFrame.Handle;
import net.j40climb.mallet.RectanglePlane;
import net.j40climb.mallet.client.WorkshopTarget.Line;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/** Draw on the visible surfaces of the last confirmed Cube, never a speculative resize. */
final class CubeGuides {
    private static final int MINT = 0xffbdffee, GOLD = 0xffffce62, ARROW = 0xffffdf85, PULL = 0xff90ffe0;
    private List<Line> source, combined;
    private CubeFrame frame;
    private int visible;
    private Handle hot;
    private boolean held;

    void clear() {
        source = combined = null;
        frame = null;
    }

    List<Line> overlay(List<Line> lines, List<BlockPos> corners, Handle handle, boolean grabbing, Vec3 eye) {
        if (lines.isEmpty()) return lines;
        boolean changed = source != lines;
        if (changed) {
            source = lines;
            frame = CubeFrame.between(corners.getFirst(),corners.getLast());
        }
        int faces = 0;
        for (var side : Direction.values()) {
            double distance = eye.get(side.getAxis())-frame.boundary(side);
            if (distance * side.getAxisDirection().getStep() > 0) faces |= 1 << side.ordinal();
        }
        if (!changed && faces == visible && Objects.equals(handle,hot) && held == grabbing) return combined;
        visible = faces;
        hot = handle;
        held = grabbing;
        var result = new ArrayList<>(lines);
        for (var face : Direction.values()) {
            if (faces != 0 && (faces & (1 << face.ordinal())) == 0) continue;
            var plane = new RectanglePlane(frame.low(),face);
            int sign = plane.sign() * (faces == 0 ? -1 : 1);
            var grid = new RectangleGuides.Grid(result,plane,frame.boundary(face)+sign*.008);
            int u0 = frame.low().get(plane.u()), u1 = frame.high().get(plane.u())+1;
            int v0 = frame.low().get(plane.v()), v1 = frame.high().get(plane.v())+1;
            double u = (u0+u1)*.5, v = (v0+v1)*.5;
            boolean active = hot != null && !hot.corner() && hot.face() == face;
            int accent = held ? MINT : GOLD;
            // The ghost already traces the perimeter. Only add grips to its visible faces.
            double r = active ? .13 : .10;
            int color = active ? accent : MINT;
            grid.line(u-r,v-r,u+r,v-r,color);
            grid.line(u+r,v-r,u+r,v+r,color);
            grid.line(u+r,v+r,u-r,v+r,color);
            grid.line(u-r,v+r,u-r,v-r,color);
            if (active) arrow(result,plane,u,v,frame.boundary(face),held ? PULL : ARROW);

            for (var du : Direction.AxisDirection.values()) for (var dv : Direction.AxisDirection.values()) {
                var a = Direction.fromAxisAndDirection(plane.u(),du);
                var b = Direction.fromAxisAndDirection(plane.v(),dv);
                double x = frame.boundary(a)-du.getStep()*CubeDrag.CORNER_INSET;
                double y = frame.boundary(b)-dv.getStep()*CubeDrag.CORNER_INSET;
                boolean selected = hot != null && hot.face() == face && hot.u() == a && hot.v() == b;
                double radius = selected ? .15 : .105;
                int stroke = selected ? accent : MINT;
                grid.line(x-radius,y,x,y+radius,stroke);
                grid.line(x,y+radius,x+radius,y,stroke);
                grid.line(x+radius,y,x,y-radius,stroke);
                grid.line(x,y-radius,x-radius,y,stroke);
            }
        }
        return combined = List.copyOf(result);
    }

    /** A one-block shaft follows the confirmed face. Two crossed fins read from either side. */
    private static void arrow(List<Line> lines, RectanglePlane plane, double u, double v, int depth, int color) {
        double tipDepth = depth+plane.sign(), shoulder = depth+.65*plane.sign();
        var tip = plane.point(u,v,tipDepth);
        stroke(lines,plane.point(u,v,depth+.016*plane.sign()),tip,color);
        for (int sign : new int[]{-1,1}) {
            stroke(lines,tip,plane.point(u+sign*.18,v,shoulder),color);
            stroke(lines,tip,plane.point(u,v+sign*.18,shoulder),color);
        }
    }

    private static void stroke(List<Line> lines, Vec3 a, Vec3 b, int color) {
        lines.add(new Line(a.x,a.y,a.z,b.x,b.y,b.z,color));
    }
}
