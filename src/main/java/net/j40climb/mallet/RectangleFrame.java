package net.j40climb.mallet;

import java.util.ArrayList;
import java.util.List;
import net.j40climb.mallet.BrushPackets.Step;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction.Axis;

/** Integer bounds on the pinned plane. The client requests offsets from the original
 * two clicks. Only the server produces a payable plan. */
public record RectangleFrame(RectanglePlane plane, int u0, int u1, int v0, int v1, int depth) {
    public RectangleFrame {
        if (u0 > u1 || v0 > v1) throw new IllegalArgumentException("Rectangle edges crossed");
    }

    public static RectangleFrame between(RectanglePlane plane, BlockPos end) {
        var first = plane.first();
        Axis u = plane.u(), v = plane.v();
        if (first.get(plane.normal()) != end.get(plane.normal()))
            throw new IllegalArgumentException("Rectangle left its plane");
        return new RectangleFrame(plane,Math.min(first.get(u),end.get(u)),Math.max(first.get(u),end.get(u)),
                Math.min(first.get(v),end.get(v)),Math.max(first.get(v),end.get(v)),first.get(plane.normal()));
    }

    public BlockPos corner(boolean highU, boolean highV) {
        return BlockPos.containing(plane.point(highU ? u1 : u0,highV ? v1 : v0,depth));
    }

    public RectangleFrame resize(int sideU, int sideV, int du, int dv, int lift) {
        return new RectangleFrame(plane,
                sideU < 0 ? Math.min(u0+du,u1) : u0, sideU > 0 ? Math.max(u1+du,u0) : u1,
                sideV < 0 ? Math.min(v0+dv,v1) : v0, sideV > 0 ? Math.max(v1+dv,v0) : v1,
                depth + lift * plane.sign());
    }

    public boolean inRange(RectangleFrame original) {
        int limit = (int) ToolTarget.REACH;
        return Math.abs(u0-original.u0) <= limit && Math.abs(u1-original.u1) <= limit
                && Math.abs(v0-original.v0) <= limit && Math.abs(v1-original.v1) <= limit
                && Math.abs(depth-original.depth) <= limit;
    }

    public List<Step> offsets(RectangleFrame original) {
        var result = new ArrayList<Step>(5);
        if (u0 != original.u0) result.add(new Step("u0",u0-original.u0));
        if (u1 != original.u1) result.add(new Step("u1",u1-original.u1));
        if (v0 != original.v0) result.add(new Step("v0",v0-original.v0));
        if (v1 != original.v1) result.add(new Step("v1",v1-original.v1));
        if (depth != original.depth) result.add(new Step("depth",depth-original.depth));
        return result;
    }

    public RectangleFrame adjusted(List<Step> offsets) {
        int a = u0, b = u1, c = v0, d = v1, n = depth;
        for (var step : offsets) {
            switch (step.axis()) {
                case "u0" -> a += step.steps();
                case "u1" -> b += step.steps();
                case "v0" -> c += step.steps();
                case "v1" -> d += step.steps();
                case "depth" -> n += step.steps();
                default -> throw new IllegalArgumentException("Unknown Rectangle handle");
            }
        }
        var result = new RectangleFrame(plane,a,b,c,d,n);
        if (!result.inRange(this)) throw new IllegalArgumentException("Rectangle adjustment out of reach");
        return result;
    }
}
