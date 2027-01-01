package net.j40climb.mallet;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.world.phys.Vec3;

/** Planes pass through the center of the first placement cell, even for a negative face. */
public record RectanglePlane(BlockPos first, Axis preferred) {
    /** Retain the two largest spans. A face normal breaks ties on diagonal block hits. */
    public BlockPos flatten(BlockPos target) {
        var delta = target.subtract(first);
        Axis normal = preferred;
        for (Axis axis : Axis.values()) {
            if (Math.abs(delta.get(axis)) < Math.abs(delta.get(normal))) normal = axis;
        }
        return switch (normal) {
            case X -> new BlockPos(first.getX(),target.getY(),target.getZ());
            case Y -> target.atY(first.getY());
            case Z -> new BlockPos(target.getX(),target.getY(),first.getZ());
        };
    }

    /** Use the ray intersection nearest the depth of the first corner. Give the initial
     * face one block of leeway so extending a single row doesn't flip the plane. */
    public Vec3 project(Vec3 eye, Vec3 look) {
        Vec3 offset = Vec3.atCenterOf(first).subtract(eye);
        double depth = Math.min(ToolTarget.REACH,offset.length());
        double best = Double.POSITIVE_INFINITY;
        Vec3 result = null;
        for (Axis axis : Axis.values()) {
            double component = look.get(axis);
            if (Math.abs(component) < 1e-6) continue;
            double distance = offset.get(axis) / component;
            if (distance <= 0 || distance > ToolTarget.REACH) continue;
            double score = Math.abs(distance - depth) + (axis == preferred ? 0 : 1);
            if (score < best) {
                best = score;
                result = eye.add(look.scale(distance));
            }
        }
        // Looking parallel to or away from every plane still gives a flat endpoint.
        return result != null ? result : Vec3.atCenterOf(flatten(BlockPos.containing(eye.add(look.scale(depth)))));
    }
}
