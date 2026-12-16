package net.j40climb.mallet;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;

/** Absolute choices so a repeated adjustment cannot advance the stop twice. */
public enum ExtrudeStop {
    MANUAL, OBSTACLE, PLAYER;

    static ExtrudeStop fromStep(int choice) {
        return switch (choice) {
            case 1 -> MANUAL;
            case 2 -> OBSTACLE;
            case 3 -> PLAYER;
            default -> throw new IllegalArgumentException("Invalid extrusion stop");
        };
    }

    /** First block occupied by the player along this axis. A block touching only the box edge is free. */
    public static int playerPlane(Direction face, AABB bounds) {
        var axis = face.getAxis();
        return face == FaceMotion.positive(axis)
                ? (int)Math.floor(axis.choose(bounds.minX, bounds.minY, bounds.minZ))
                : (int)Math.ceil(axis.choose(bounds.maxX, bounds.maxY, bounds.maxZ)) - 1;
    }
}
