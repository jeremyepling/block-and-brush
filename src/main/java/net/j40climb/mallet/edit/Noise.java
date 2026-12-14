package net.j40climb.mallet.edit;

import net.j40climb.mallet.edit.Plan.Point;

/** World-anchored samples in [0,1) for Paintbrush and Chisel previews and placement. */
public final class Noise {
    private Noise() {}

    public static double random(Point p, long seed) {
        long n = seed ^ p.x() * 0x9e3779b97f4a7c15L ^ p.y() * 0xd1b54a32d192ed03L ^ p.z() * 0x94d049bb133111ebL;
        n = (n ^ n >>> 30) * 0xbf58476d1ce4e5b9L;
        n = (n ^ n >>> 27) * 0x94d049bb133111ebL;
        return ((n ^ n >>> 31) >>> 11) * 0x1.0p-53;
    }

    public static double field(Point p, long seed, int size) {
        // Interpolate neighboring lattice values so patches cross zero and wrap around corners.
        double broad = noise(p, seed, size);
        double fine = noise(p, seed + 3, Math.max(1, size / 2));
        return Math.clamp(.5 + 1.25 * (broad - .5) + .35 * (fine - .5), 0, Math.nextDown(1.0));
    }

    private static double noise(Point p, long seed, int step) {
        var corner = new Point(Math.floorDiv(p.x(), step), Math.floorDiv(p.y(), step), Math.floorDiv(p.z(), step));
        double x = smooth(p.x(), step), y = smooth(p.y(), step), z = smooth(p.z(), step);
        double value = 0;
        for (int i = 0; i < 8; i++) {
            int dx = i & 1, dy = i >> 1 & 1, dz = i >> 2;
            value += random(corner.offset(dx, dy, dz), seed)
                    * (dx == 0 ? 1 - x : x) * (dy == 0 ? 1 - y : y) * (dz == 0 ? 1 - z : z);
        }
        return value;
    }

    private static double smooth(int coordinate, int step) {
        double t = Math.floorMod(coordinate, step) / (double) step;
        return t * t * (3 - 2 * t);
    }
}
