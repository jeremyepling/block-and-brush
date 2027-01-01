package net.j40climb.mallet;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import net.j40climb.mallet.BrushPackets.Step;
import net.j40climb.mallet.edit.Plan;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;

/** Inclusive Cube bounds. Each side is relative to the two server-confirmed corners. */
public record CubeFrame(BlockPos low, BlockPos high) {
    public CubeFrame {
        if (low.getX() > high.getX() || low.getY() > high.getY() || low.getZ() > high.getZ())
            throw new IllegalArgumentException("Cube sides crossed");
    }

    public static CubeFrame between(BlockPos a, BlockPos b) {
        return new CubeFrame(new BlockPos(Math.min(a.getX(),b.getX()),Math.min(a.getY(),b.getY()),Math.min(a.getZ(),b.getZ())),
                new BlockPos(Math.max(a.getX(),b.getX()),Math.max(a.getY(),b.getY()),Math.max(a.getZ(),b.getZ())));
    }

    public record Handle(Direction face, Direction u, Direction v) {
        public static Handle faceOnly(Direction face) { return new Handle(face,null,null); }
        public boolean corner() { return u != null && v != null; }
        public Direction side(Axis axis) {
            return face.getAxis() == axis ? face : u.getAxis() == axis ? u : v;
        }
    }

    public int size(Axis axis) { return high.get(axis)-low.get(axis)+1; }

    public int longest() { return Math.max(size(Axis.X),Math.max(size(Axis.Y),size(Axis.Z))); }

    /** Scale from one fixed opposite corner. Round only the final block counts. */
    public CubeFrame scale(Handle corner, int longestSide) {
        double factor = (double)Math.max(1,longestSide)/longest();
        var result = this;
        for (var axis : Axis.values()) {
            var side = corner.side(axis);
            int length = Math.max(1,(int)Math.round(size(axis)*factor));
            result = result.move(side,(length-size(axis))*side.getAxisDirection().getStep());
        }
        return result;
    }

    public int boundary(Direction face) {
        return face.getAxisDirection() == Direction.AxisDirection.POSITIVE
                ? high.get(face.getAxis()) + 1 : low.get(face.getAxis());
    }

    public BlockPos corner(BlockPos first, BlockPos end, boolean opposite) {
        // Preserve the original click order, even when an axis starts one cell wide.
        return new BlockPos((first.getX() > end.getX()) ^ opposite ? high.getX() : low.getX(),
                (first.getY() > end.getY()) ^ opposite ? high.getY() : low.getY(),
                (first.getZ() > end.getZ()) ^ opposite ? high.getZ() : low.getZ());
    }

    public CubeFrame move(Direction side, int delta) {
        Axis axis = side.getAxis();
        int span = high.get(axis)-low.get(axis);
        return side.getAxisDirection() == Direction.AxisDirection.POSITIVE
                ? new CubeFrame(low,high.relative(axis,Math.max(delta,-span)))
                : new CubeFrame(low.relative(axis,Math.min(delta,span)),high);
    }

    public boolean inRange(CubeFrame base) {
        for (var face : Direction.values())
            if (Math.abs(boundary(face)-base.boundary(face)) > ToolTarget.REACH) return false;
        return (long)(high.getX()-low.getX()+1)*(high.getY()-low.getY()+1)*(high.getZ()-low.getZ()+1) <= Plan.MAX_CELLS;
    }

    /** Refreshes and retries carry the whole draft, never relative fill toggles. */
    public List<Step> offsets(CubeFrame base, boolean solid) {
        var steps = new ArrayList<Step>(7);
        for (var face : Direction.values()) {
            int diff = boundary(face) - base.boundary(face);
            if (diff != 0) steps.add(new Step(face.getName(),diff));
        }
        if (solid) steps.add(new Step("solid",1));
        return steps;
    }

    public record Draft(CubeFrame frame, boolean solid) {}

    public Draft adjusted(List<Step> steps) {
        BlockPos min = low, max = high;
        boolean solid = false;
        var seen = EnumSet.noneOf(Direction.class);
        for (var step : steps) {
            if (step.axis().equals("solid") && !solid && step.steps() == 1) {
                solid = true;
                continue;
            }
            Direction face = Direction.byName(step.axis());
            if (face == null || !seen.add(face)) throw new IllegalArgumentException("Invalid Cube handle");
            // Apply both ends before validating. A valid move can cross the old opposite side.
            if (face.getAxisDirection() == Direction.AxisDirection.POSITIVE)
                max = max.relative(face.getAxis(),step.steps());
            else min = min.relative(face.getAxis(),step.steps());
        }
        var result = new CubeFrame(min,max);
        if (!result.inRange(this)) throw new IllegalArgumentException("Cube exceeds preview bounds");
        return new Draft(result,solid);
    }
}
