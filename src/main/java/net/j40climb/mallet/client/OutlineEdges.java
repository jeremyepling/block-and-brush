package net.j40climb.mallet.client;

import java.util.*;
import net.j40climb.mallet.edit.Plan.Point;

/** A union of voxels has edges at corners, never along seams between coplanar faces. */
final class OutlineEdges {
    record Edge(Point start, int axis, int length, int offsetA, int offsetB) {}

    private OutlineEdges() {}

    private static Point shift(Point p, int axis, int along, int a, int b) {
        return switch (axis) {
            case 0 -> p.offset(along,a,b);
            case 1 -> p.offset(b,along,a);
            default -> p.offset(a,b,along);
        };
    }

    static List<Edge> trace(Collection<Point> cells) {
        var result = new ArrayList<Edge>();
        for (int axis = 0; axis < 3; axis++) {
            // Four incident voxels per unit edge. Mark the occupied quadrants.
            Map<Point,Integer> mask = new HashMap<>();
            for (var cell : cells) for (int i=0; i<4; i++) {
                mask.merge(shift(cell,axis,0,i&1,i>>1),1<<i,(a,b) -> a|b);
            }
            for (var e : mask.entrySet()) {
                int bits = e.getValue();
                if (bits == 15 || bits == 3 || bits == 12 || bits == 5 || bits == 10) continue;
                Point p = e.getKey();
                if (mask.getOrDefault(shift(p,axis,-1,0,0),0) == bits) continue;
                int length = 1;
                while (mask.getOrDefault(shift(p,axis,length,0,0),0) == bits) length++;
                int a = Integer.compare(Integer.bitCount(bits & 10),Integer.bitCount(bits & 5));
                int b = Integer.compare(Integer.bitCount(bits & 12),Integer.bitCount(bits & 3));
                result.add(new Edge(p,axis,length,a,b));
            }
        }
        return result;
    }
}
