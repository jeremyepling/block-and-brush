package net.j40climb.mallet.brush;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import net.j40climb.mallet.edit.Noise;
import net.j40climb.mallet.edit.Plan;
import net.j40climb.mallet.edit.Plan.Point;

/** Find framed openings in each vertical wall plane, independent of what is behind the wall. */
final class Runoff {
    private Runoff() {}

    private record Plane(boolean alongX, int depth) {
        int side(Point p) { return alongX ? p.x() : p.z(); }
    }

    private static final class Wall {
        private final Plane plane;
        private int left = Integer.MAX_VALUE, right = Integer.MIN_VALUE;
        private int bottom = Integer.MAX_VALUE, top = Integer.MIN_VALUE;
        private final ArrayList<Point> candidates = new ArrayList<>();

        Wall(Plane plane) { this.plane = plane; }

        void include(Point p) {
            int side = plane.side(p);
            left = Math.min(left, side);
            right = Math.max(right, side);
            bottom = Math.min(bottom, p.y());
            top = Math.max(top, p.y());
            candidates.add(p);
        }

        boolean inside(Point p) {
            return p.y() > bottom && p.y() < top && plane.side(p) > left && plane.side(p) < right;
        }

        // A gap connected to the outside is not a window. Visit each region just once,
        // bounded by the selected wall, even on outlines with a large empty interior.
        int collect(Predicate<Point> opaque, Set<Point> sills, int budget) {
            var visited = new HashSet<Point>();
            int dx = plane.alongX ? 1 : 0, dz = 1 - dx;
            var queue = new ArrayDeque<Point>();
            var edge = new ArrayList<Point>();
            for (Point p : candidates) {
                Point start = p.offset(0, 1, 0);
                if (!inside(start) || visited.contains(start) || opaque.test(start)) continue;
                queue.add(start);
                visited.add(start);
                edge.clear();
                boolean framed = true;
                while (!queue.isEmpty()) {
                    if (visited.size() > budget)
                        throw new IllegalStateException("Select a smaller wall for Runoff");
                    Point air = queue.removeFirst();
                    Point below = air.offset(0, -1, 0);
                    if (opaque.test(below)) edge.add(below);
                    else framed &= visit(below, visited, queue);
                    Point above = air.offset(0, 1, 0);
                    Point left = air.offset(-dx, 0, -dz);
                    Point right = air.offset(dx, 0, dz);
                    if (!opaque.test(above)) framed &= visit(above, visited, queue);
                    if (!opaque.test(left)) framed &= visit(left, visited, queue);
                    if (!opaque.test(right)) framed &= visit(right, visited, queue);
                }
                if (framed) sills.addAll(edge);
            }
            return visited.size();
        }

        private boolean visit(Point p, Set<Point> visited, ArrayDeque<Point> queue) {
            if (!inside(p)) return false;
            if (visited.add(p)) queue.addLast(p);
            return true;
        }
    }

    static Set<Point> sills(Set<Point> cells, Map<Point, Point> normals, Predicate<Point> opaque) {
        var walls = new HashMap<Plane, Wall>();
        var north = new Point(0, 0, -1);
        for (Point p : cells) {
            Point face = normals.getOrDefault(p, north);
            if (face.y() != 0) continue;
            var plane = face.z() != 0 ? new Plane(true, p.z()) : new Plane(false, p.x());
            walls.computeIfAbsent(plane, Wall::new).include(p);
        }
        var sills = new HashSet<Point>();
        // Sparse selections can span millions of empty blocks. Bound extra work across all planes.
        int remaining = Plan.MAX_CELLS;
        for (var wall : walls.values()) remaining -= wall.collect(opaque, sills, remaining);
        sills.retainAll(cells);
        return sills;
    }

    static int length(Point sill, long seed, int reach) {
        // Sample once at the sill so the entire streak has a single, stable endpoint.
        // Neighboring columns share damp patches but have independent tails.
        double value = .4 * Noise.field(sill, seed + 71, 3) + .6 * Noise.random(sill, seed + 89);
        double spread = Math.clamp(.55 + 1.55 * (value - .5), 0, Math.nextDown(1.0));
        return 1 + (int) (spread * reach);
    }
}
