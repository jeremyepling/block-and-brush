package net.j40climb.mallet;

import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.world.phys.Vec3;

/** The first placement fixes the normal, even when the cursor passes another face. */
public record RectanglePlane(BlockPos first, Direction face) {
    public Axis normal() { return face.getAxis(); }
    public Axis u() { return normal() == Axis.X ? Axis.Z : Axis.X; }
    public Axis v() { return normal() == Axis.Y ? Axis.Z : Axis.Y; }
    public int sign() { return face.getAxisDirection().getStep(); }

    public static Direction towardEye(Vec3 look) {
        Axis axis = Axis.Y;
        for (Axis next : Axis.values())
            if (Math.abs(look.get(next)) > Math.abs(look.get(axis))) axis = next;
        return Direction.fromAxisAndDirection(axis,look.get(axis) < 0
                ? Direction.AxisDirection.POSITIVE : Direction.AxisDirection.NEGATIVE);
    }

    public Vec3 point(double u, double v, double depth) {
        return switch (normal()) {
            case X -> new Vec3(depth,v,u);
            case Y -> new Vec3(u,depth,v);
            case Z -> new Vec3(u,v,depth);
        };
    }

    public Vec3 project(Vec3 eye, Vec3 look, double depth) {
        Vec3 ray = look.normalize();
        double component = ray.get(normal());
        if (Math.abs(component) < 1.0e-6) return null;
        double t = (depth - eye.get(normal())) / component;
        return t > 0 && t <= ToolTarget.REACH ? eye.add(ray.scale(t)) : null;
    }

    public Vec3 project(Vec3 eye, Vec3 look) {
        return project(eye,look,first.get(normal()) + .5);
    }

    /** A small margin just inside an obstruction catches the last open cell beside it.
     * Stay on the near side of the seam and never jump across a wall. */
    public BlockPos snap(Vec3 cursor, Predicate<BlockPos> open) {
        var cell = BlockPos.containing(cursor);
        if (open.test(cell)) return cell;
        BlockPos result = cell;
        double best = .25;
        for (Axis axis : new Axis[]{u(),v()}) {
            int step = Integer.compare(first.get(axis),cell.get(axis));
            if (step == 0) continue;
            double gap = cursor.get(axis) - cell.get(axis);
            if (step > 0) gap = 1 - gap;
            if (gap > best) continue;
            var neighbor = cell.relative(axis,step);
            if (open.test(neighbor)) {
                best = gap;
                result = neighbor;
            }
        }
        return result;
    }
}
