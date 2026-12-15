package net.j40climb.mallet.client;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.j40climb.mallet.client.WorkshopTarget.Line;
import net.j40climb.mallet.edit.Plan.Point;

/** A union of voxels has edges at corners, never along seams between coplanar faces. */
final class OutlineEdges {
    record Edge(Point start, int axis, int length, int offsetA, int offsetB) {}

    private OutlineEdges() {}

    static final double PAD = .003;

    // BlockPos uses a spatially clustered hash. Set.copyOf's linear probing can turn
    // a single large wall into one long chain, even when very few hashes are identical.
    static Set<BlockPos> snapshot(Collection<BlockPos> blocks) {
        return blocks.isEmpty() ? Set.of() : Collections.unmodifiableSet(new HashSet<>(blocks));
    }

    /** Retain one layer per live outline. A translated Move can reuse every merged edge. */
    static final class Cache {
        private Set<BlockPos> cells = Set.of();
        private List<Line> lines = List.of();
        private int color;
        private int x,y,z;

        void clear() {
            cells = Set.of();
            lines = List.of();
        }

        void trace(List<Line> result, Set<BlockPos> blocks, int color) {
            trace(result,blocks,color,0,0,0);
        }

        void trace(List<Line> result, Set<BlockPos> blocks, int color, int x, int y, int z) {
            if (blocks.isEmpty()) {
                clear();
                return;
            }
            int dx = x-this.x, dy = y-this.y, dz = z-this.z;
            boolean same = color == this.color && cells.size() == blocks.size();
            if (same && dx == 0 && dy == 0 && dz == 0 && cells.equals(blocks)) {
                result.addAll(lines);
                return;
            }
            var next = new ArrayList<Line>();
            if (same && cells.stream().allMatch(p -> blocks.contains(p.offset(dx,dy,dz)))) {
                for (var l : lines) next.add(new Line(l.x1()+dx,l.y1()+dy,l.z1()+dz,
                        l.x2()+dx,l.y2()+dy,l.z2()+dz,color));
            } else OutlineEdges.trace(next,blocks,color);
            this.x = x;
            this.y = y;
            this.z = z;
            this.color = color;
            cells = snapshot(blocks);
            lines = List.copyOf(next);
            result.addAll(lines);
        }
    }

    private static final List<Edge> CUBE = trace(List.of(new Point(0,0,0)));

    static void trace(List<Line> result, Collection<BlockPos> blocks, int color) {
        if (blocks.isEmpty()) return;
        if (blocks.size() == 1) {
            emit(result,CUBE,blocks.iterator().next(),color);
            return;
        }
        if (blocks instanceof Set<?> && box(result,blocks,color)) return;
        var points = new ArrayList<Point>(blocks.size());
        for (var p : blocks) points.add(new Point(p.getX(),p.getY(),p.getZ()));
        emit(result,trace(points),BlockPos.ZERO,color);
    }

    // Unique cells fill a rectangular volume iff their count equals its volume.
    private static boolean box(List<Line> result, Collection<BlockPos> blocks, int color) {
        int x = Integer.MAX_VALUE, y = x, z = x;
        int u = Integer.MIN_VALUE, v = u, w = u;
        for (var p : blocks) {
            x = Math.min(x,p.getX());
            y = Math.min(y,p.getY());
            z = Math.min(z,p.getZ());
            u = Math.max(u,p.getX());
            v = Math.max(v,p.getY());
            w = Math.max(w,p.getZ());
        }
        long width = (long)u-x+1, height = (long)v-y+1, depth = (long)w-z+1;
        if (width > blocks.size() || width*height > blocks.size() || width*height*depth != blocks.size())
            return false;
        for (var edge : CUBE) {
            var start = edge.start();
            var p = new Point(x+start.x()*(int)width,y+start.y()*(int)height,z+start.z()*(int)depth);
            int n = (int)(edge.axis() == 0 ? width : edge.axis() == 1 ? height : depth);
            emitEdge(result,new Edge(p,edge.axis(),n,edge.offsetA(),edge.offsetB()),BlockPos.ZERO,color);
        }
        return true;
    }

    private static void emit(List<Line> result, List<Edge> edges, BlockPos origin, int color) {
        for (var edge : edges) emitEdge(result,edge,origin,color);
    }

    private static void emitEdge(List<Line> result, Edge edge, BlockPos origin, int color) {
        int axis = edge.axis();
        double x = edge.start().x()+origin.getX(), y = edge.start().y()+origin.getY(), z = edge.start().z()+origin.getZ();
        double a = edge.offsetA() * PAD, b = edge.offsetB() * PAD;
        int n = edge.length();
        result.add(switch (axis) {
            case 0 -> new Line(x-PAD,y+a,z+b,x+n+PAD,y+a,z+b,color);
            case 1 -> new Line(x+b,y-PAD,z+a,x+b,y+n+PAD,z+a,color);
            default -> new Line(x+a,y+b,z-PAD,x+a,y+b,z+n+PAD,color);
        });
    }

    private static Point shift(Point p, int axis, int along, int a, int b) {
        return switch (axis) {
            case 0 -> p.offset(along,a,b);
            case 1 -> p.offset(b,along,a);
            default -> p.offset(a,b,along);
        };
    }

    static List<Edge> trace(Collection<Point> cells) {
        if (cells.isEmpty()) return List.of();
        int x = Integer.MAX_VALUE, y = x, z = x;
        int u = Integer.MIN_VALUE, v = u, w = u;
        for (var p : cells) {
            x = Math.min(x,p.x());
            y = Math.min(y,p.y());
            z = Math.min(z,p.z());
            u = Math.max(u,p.x());
            v = Math.max(v,p.y());
            w = Math.max(w,p.z());
        }
        // Keep one empty slice at each end so a merged edge stops at the boundary.
        // A sparse path or distant groups must never allocate their entire bounding box.
        long width = (long)u-x+3, height = (long)v-y+3, depth = (long)w-z+3;
        long limit = 12L*cells.size();
        if (width > limit || width*height > limit || width*height*depth > limit)
            return sparse(cells);
        int row = (int)width, plane = (int)(width*height);
        int[] stride = {1,row,plane};
        var mask = new byte[(int)(plane*depth)];
        var result = new ArrayList<Edge>();
        for (int axis = 0; axis < 3; axis++) {
            if (axis > 0) Arrays.fill(mask,(byte)0);
            int along = stride[axis], a = stride[(axis+1)%3], b = stride[(axis+2)%3];
            for (var p : cells) {
                int i = p.x()-x+1 + (p.y()-y+1)*row + (p.z()-z+1)*plane;
                mask[i] |= 1;
                mask[i+a] |= 2;
                mask[i+b] |= 4;
                mask[i+a+b] |= 8;
            }
            for (int i = 0; i < mask.length; i++) {
                int bits = mask[i];
                if (!corner(bits) || mask[i-along] == bits) continue;
                int length = 1;
                while (mask[i+length*along] == bits) length++;
                var p = new Point(x+i%row-1, y+i%plane/row-1, z+i/plane-1);
                result.add(edge(p,axis,length,bits));
            }
        }
        return result;
    }

    static List<Edge> sparse(Collection<Point> cells) {
        var result = new ArrayList<Edge>();
        for (int axis = 0; axis < 3; axis++) {
            // Four incident voxels per unit edge. Mark the occupied quadrants.
            Map<Point,Integer> mask = new HashMap<>();
            for (var cell : cells) for (int i=0; i<4; i++) {
                mask.merge(shift(cell,axis,0,i&1,i>>1),1<<i,(a,b) -> a|b);
            }
            for (var e : mask.entrySet()) {
                int bits = e.getValue();
                if (!corner(bits)) continue;
                Point p = e.getKey();
                if (mask.getOrDefault(shift(p,axis,-1,0,0),0) == bits) continue;
                int length = 1;
                while (mask.getOrDefault(shift(p,axis,length,0,0),0) == bits) length++;
                result.add(edge(p,axis,length,bits));
            }
        }
        return result;
    }

    private static boolean corner(int bits) {
        return bits != 0 && bits != 15 && bits != 3 && bits != 12 && bits != 5 && bits != 10;
    }

    private static Edge edge(Point start, int axis, int length, int bits) {
        int a = Integer.compare(Integer.bitCount(bits & 10),Integer.bitCount(bits & 5));
        int b = Integer.compare(Integer.bitCount(bits & 12),Integer.bitCount(bits & 3));
        return new Edge(start,axis,length,a,b);
    }
}
