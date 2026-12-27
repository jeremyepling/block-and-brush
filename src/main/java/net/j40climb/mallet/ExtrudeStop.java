package net.j40climb.mallet;

import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;

/** Absolute choices so a repeated adjustment cannot advance the stop twice. */
public enum ExtrudeStop {
    MANUAL, OBSTACLE, PLAYER;

    public static final ExtrudeStop DEFAULT = OBSTACLE;

    // Absolute network choices are one-based and independent of declaration order.
    private static final List<ExtrudeStop> CHOICES = List.of(MANUAL, OBSTACLE, PLAYER);

    public static List<ExtrudeStop> choices() { return CHOICES; }
    public int choice() { return CHOICES.indexOf(this) + 1; }
    public boolean manualDistance() { return this == MANUAL; }
    public static boolean hasRows(int maxRows) { return maxRows > 1; }

    static ExtrudeStop fromStep(int choice) {
        if (choice < 1 || choice > CHOICES.size()) throw new IllegalArgumentException("Invalid extrusion stop");
        return CHOICES.get(choice - 1);
    }

    /** First block occupied by the player along this axis. A block touching only the box edge is free. */
    public static int playerPlane(Direction face, AABB bounds) {
        var axis = face.getAxis();
        return face == FaceMotion.positive(axis)
                ? (int)Math.floor(axis.choose(bounds.minX, bounds.minY, bounds.minZ))
                : (int)Math.ceil(axis.choose(bounds.maxX, bounds.maxY, bounds.maxZ)) - 1;
    }
}
