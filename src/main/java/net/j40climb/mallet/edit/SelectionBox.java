package net.j40climb.mallet.edit;

import java.util.*;
import java.util.function.Function;
import static net.j40climb.mallet.edit.Plan.*;

/** Inclusive bounds shared by both tools. Validate the entire scan before reading the world. */
public record SelectionBox(Point min, int width, int height, int length) {
    public SelectionBox {
        if (width < 1 || height < 1 || length < 1 || width > MAX_CELLS || height > MAX_HEIGHT
                || length > MAX_CELLS || (long) width * height * length > MAX_CELLS
                || (long) min.x() + width - 1 > Integer.MAX_VALUE
                || (long) min.y() + height - 1 > Integer.MAX_VALUE
                || (long) min.z() + length - 1 > Integer.MAX_VALUE)
            throw new IllegalStateException("Box exceeds the preview bounds");
    }

    public static SelectionBox between(Point first, Point second) {
        var min = new Point(Math.min(first.x(),second.x()),Math.min(first.y(),second.y()),Math.min(first.z(),second.z()));
        return new SelectionBox(min,span(first.x(),second.x()),span(first.y(),second.y()),span(first.z(),second.z()));
    }

    private static int span(int a, int b) {
        return Math.clamp(Math.abs((long)a - b) + 1,1,Integer.MAX_VALUE);
    }

    /** Stable X/Y/Z order, independent of click order. A failed read rejects the selection. */
    public Map<Point,Cell> cells(Function<Point,Cell> read) {
        var cells = new LinkedHashMap<Point,Cell>();
        for (int x = 0; x < width; x++) {
            for (int y = 0; y < height; y++) {
                for (int z = 0; z < length; z++) {
                    Point p = min.offset(x,y,z);
                    Cell cell = read.apply(p);
                    if (!cell.equals(EMPTY)) cells.put(p,cell);
                }
            }
        }
        return Collections.unmodifiableMap(cells);
    }

    /** One source per column, looking in the direction of the first face. Skip gaps behind it. */
    public Map<Point,Cell> front(Point normal, Function<Point,Cell> read) {
        if (Math.abs((long) normal.x()) + Math.abs((long) normal.y()) + Math.abs((long) normal.z()) != 1)
            throw new IllegalArgumentException("Choose a face");
        var all = cells(read);
        var columns = new LinkedHashMap<Point,Point>();
        for (Point p : all.keySet()) {
            Point column = new Point(normal.x() == 0 ? p.x() : 0,normal.y() == 0 ? p.y() : 0,normal.z() == 0 ? p.z() : 0);
            // cells() visits each column in ascending coordinate order.
            if (normal.x() + normal.y() + normal.z() > 0) columns.put(column,p);
            else columns.putIfAbsent(column,p);
        }
        var front = new LinkedHashMap<Point,Cell>();
        for (Point p : columns.values()) front.put(p,all.get(p));
        return Collections.unmodifiableMap(front);
    }

    /** Count each boundary axis once, including on one-block-thick selections. */
    public Set<Point> frame() { return points(2); }
    public Set<Point> shell() { return points(1); }
    public Set<Point> filled() { return points(0); }

    private Set<Point> points(int boundaries) {
        var points = new LinkedHashSet<Point>();
        for (int x = 0; x < width; x++) {
            boolean side = x == 0 || x == width - 1;
            for (int y = 0; y < height; y++) {
                boolean cap = y == 0 || y == height - 1;
                int count = (side ? 1 : 0) + (cap ? 1 : 0);
                if (count + 1 < boundaries) continue;
                for (int z = 0; z < length; z++) {
                    if (count >= boundaries || z == 0 || z == length - 1) points.add(min.offset(x,y,z));
                }
            }
        }
        return Collections.unmodifiableSet(points);
    }
}
