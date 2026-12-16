package net.j40climb.mallet.edit;

import java.util.*;
import java.util.function.Function;
import java.util.function.Predicate;
import net.j40climb.mallet.Tool.Tier;
import net.j40climb.mallet.edit.MalletPlanner.Preview;
import net.j40climb.mallet.edit.MalletPlanner.Settings;
import static net.j40climb.mallet.edit.Plan.*;

/** Extend each selected run along the first face normal, or carve inward from that end. */
public final class Extrusion {
    private Extrusion() {}

    private static final String MODE = "extrude";
    private static final List<Point> PIECE_STEPS = List.of(
            new Point(1,0,0),new Point(-1,0,0),new Point(0,0,1),new Point(0,0,-1),
            new Point(1,0,1),new Point(-1,0,1),new Point(1,0,-1),new Point(-1,0,-1),
            new Point(0,1,0),new Point(0,-1,0));

    public static boolean reusable(Map<Point,Cell> group, Point hit, int age) {
        return fresh(age) && group.containsKey(hit);
    }

    private static boolean fresh(int age) { return age >= 0 && age < 10; }

    /** Item identity connects different orientations and pieces. Keep their exact source cells for commit. */
    public static Map<Point,Cell> surface(Point start, Point normal, Function<Point,Cell> read,
                                          Predicate<Point> exposedSpace) {
        return survey(start,normal,read,exposedSpace).cells();
    }

    /** An oversized scan can reject nearby hovers, but its partial component can never be selected. */
    public static final class Surface {
        private final Map<Point,Cell> found;
        private final PlaneMask oversized;

        private Surface(Map<Point,Cell> found, PlaneMask oversized) {
            this.found = found;
            this.oversized = oversized;
        }

        public boolean reusable(Point hit, int age) {
            return fresh(age) && (oversized == null ? found.containsKey(hit) : oversized.contains(hit));
        }

        public Map<Point,Cell> cells() {
            if (oversized != null)
                throw new IllegalStateException("Choose a smaller connected group (maximum " + MAX_CELLS + ")");
            return found;
        }
    }

    /** Sparse 64 by 64 tiles. Most neighboring probes use the same tile and need no map lookup or Point. */
    private static final class PlaneMask {
        private final Point start, normal;
        private final Map<Long,long[]> tiles = new HashMap<>();
        private long lastKey;
        private long[] rows;

        PlaneMask(Point start, Point normal) {
            this.start = start;
            this.normal = normal;
        }

        int u(Point p) { return normal.x() != 0 ? p.y() : p.x(); }
        int v(Point p) { return normal.z() != 0 ? p.y() : p.z(); }

        private static long key(int u, int v) {
            return ((long)(u >> 6) << 32) | Integer.toUnsignedLong(v >> 6);
        }

        boolean mark(int u, int v) {
            long key = key(u,v);
            if (rows == null || key != lastKey) {
                lastKey = key;
                rows = tiles.computeIfAbsent(key,k -> new long[64]);
            }
            long bit = 1L << (v & 63);
            if ((rows[u & 63] & bit) != 0) return false;
            rows[u & 63] |= bit;
            return true;
        }

        boolean contains(Point p) {
            if (normal.x() != 0 && p.x() != start.x() || normal.y() != 0 && p.y() != start.y()
                    || normal.z() != 0 && p.z() != start.z()) return false;
            int u = u(p), v = v(p);
            var tile = tiles.get(key(u,v));
            return tile != null && (tile[u & 63] & (1L << (v & 63))) != 0;
        }
    }

    public static Surface survey(Point start, Point normal, Function<Point,Cell> read,
                                 Predicate<Point> exposedSpace) {
        if (Math.abs((long)normal.x()) + Math.abs((long)normal.y()) + Math.abs((long)normal.z()) != 1)
            throw new IllegalArgumentException("Choose a face");
        Function<Point,Cell> exposed = p -> {
            Point outside = project(p,normal,1);
            return outside != null && exposedSpace.test(outside) ? read.apply(p) : EMPTY;
        };
        Cell first = exposed.apply(start);
        if (first.equals(EMPTY)) throw new IllegalStateException("Choose an exposed, supported block");
        String material = item(first.block());
        var cells = new LinkedHashMap<Point,Cell>();
        var seen = new PlaneMask(start,normal);
        seen.mark(seen.u(start),seen.v(start));
        var queue = new ArrayDeque<Point>();
        cells.put(start,first);
        queue.add(start);
        while (!queue.isEmpty()) {
            Point p = queue.removeFirst();
            int u = seen.u(p), v = seen.v(p);
            for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) {
                if (!seen.mark(u+a,v+b)) continue;
                Point step = normal.x() != 0 ? new Point(0,a,b)
                        : normal.y() != 0 ? new Point(a,0,b) : new Point(a,b,0);
                Point next = project(p,step,1);
                if (next == null) continue;
                Cell cell = exposed.apply(next);
                if (!item(cell.block()).equals(material)) continue;
                cells.put(next,cell);
                if (cells.size() > MAX_CELLS) {
                    // Retain only proven members. The visited mask also includes holes and covered faces.
                    var members = new PlaneMask(start,normal);
                    for (Point q : cells.keySet()) members.mark(members.u(q),members.v(q));
                    return new Surface(Map.of(),members);
                }
                queue.addLast(next);
            }
        }
        return new Surface(Collections.unmodifiableMap(cells),null);
    }

    public static Map<Point,Cell> include(Map<Point,Cell> selected, Map<Point,Cell> candidate, Tier tier) {
        checkSize(selected.size());
        checkSize(candidate.size());
        var combined = new LinkedHashMap<>(selected);
        candidate.forEach((p,cell) -> {
            Cell previous = combined.putIfAbsent(p,cell);
            if (previous != null && !previous.equals(cell))
                throw new IllegalStateException("Selection changed. Select it again");
            checkSize(combined.size());
        });
        return Collections.unmodifiableMap(combined);
    }

    public static Preview preview(Map<Point,Cell> selected, int height, Tier tier, Predicate<Point> occupied) {
        return preview(selected,new Point(0,1,0),height,tier,occupied);
    }

    public static Preview preview(Map<Point,Cell> selected, Point direction, int height, Tier tier, Predicate<Point> occupied) {
        return preview(selected,direction,height,occupied,true);
    }

    /** New Mallet extrusions are ordinary blocks. Avoid grouping temporary walls only to strip them in roofsOnly. */
    public static Preview placement(Map<Point,Cell> selected, Point direction, int height, Predicate<Point> occupied) {
        return preview(selected,direction,height,occupied,false);
    }

    private static Preview preview(Map<Point,Cell> selected, Point direction, int height, Predicate<Point> occupied,
                                   boolean retainPieces) {
        var size = new Settings(selected.size(),height,1,0,0,0,0);
        if (selected.size() > MAX_CELLS || Math.abs((long)height) > MAX_HEIGHT)
            return MalletPlanner.invalid(MODE,size,List.of(),"Extrusion exceeds the world or preview bounds");
        if (height == 0)
            return new Preview(MODE,size,Set.of(),Set.of(),Set.of(),Map.of(),Map.of(),null,"");
        if (selected.isEmpty() || selected.containsValue(EMPTY))
            return MalletPlanner.invalid(MODE,size,List.of(),"Select blocks to extrude");
        if (direction == null || Math.abs((long)direction.x()) + Math.abs((long)direction.y())
                + Math.abs((long)direction.z()) != 1)
            return MalletPlanner.invalid(MODE,size,List.of(),"Choose a face to extrude");
        var ends = ends(selected,direction);
        if (height < 0) return cut(selected,ends,direction,size);

        // The next run supplies its own, nearer state for all destinations beyond it.
        var sources = new LinkedHashMap<Point,Point>();
        for (Point end : ends) {
            for (int layer = 1; layer <= height; layer++) {
                Point destination = project(end,direction,layer);
                if (destination == null)
                    return MalletPlanner.invalid(MODE,size,List.of(),"Extrusion outside world bounds");
                if (selected.containsKey(destination)) break;
                sources.put(destination,end);
                if (sources.size() > MAX_CELLS)
                    return MalletPlanner.invalid(MODE,size,List.of(),"One preview supports up to " + MAX_CELLS + " blocks");
            }
        }
        return extend(MODE,selected,sources,size,occupied,retainPieces);
    }

    private static List<Point> ends(Map<Point,Cell> selected, Point direction) {
        var ends = new ArrayList<Point>();
        for (Point p : selected.keySet()) {
            Point next = project(p,direction,1);
            if (next == null || !selected.containsKey(next)) ends.add(p);
        }
        return ends;
    }

    public enum Space { AIR, SOLID, OUTSIDE }
    public record Fill(Preview preview, Set<Point> open, Set<Point> stops) {
        public Fill {
            open = Set.copyOf(open);
            stops = Set.copyOf(stops);
        }
    }

    /** Only materialize a run after finding its stop. An unloaded edge is never a backing block. */
    public static Fill fill(Map<Point,Cell> selected, Point direction, Function<Point,Space> space) {
        return fill(selected,direction,space,null);
    }

    /** The optional plane is the first prohibited coordinate, measured along the chosen world axis. */
    public static Fill fill(Map<Point,Cell> selected, Point direction, Function<Point,Space> space, Integer plane) {
        checkSize(selected.size());
        if (Math.abs((long)direction.x()) + Math.abs((long)direction.y()) + Math.abs((long)direction.z()) != 1
                || selected.containsValue(EMPTY)) throw new IllegalArgumentException("Choose a face to fill");
        var size = new Settings(selected.size(),0,1,0,0,0,0);
        var open = new LinkedHashSet<Point>();
        var stops = new LinkedHashSet<Point>();
        var sources = new LinkedHashMap<Point,Point>();
        for (Point end : ends(selected,direction)) {
            long limit = plane == null ? Long.MAX_VALUE : ((long)plane - end.x()) * direction.x()
                    + ((long)plane - end.y()) * direction.y() + ((long)plane - end.z()) * direction.z();
            if (limit <= 1) continue;
            for (int layer = 1; ; layer++) {
                if (layer < limit) {
                    Point p = project(end,direction,layer);
                    Space state = p == null ? Space.OUTSIDE : selected.containsKey(p) ? Space.SOLID : space.apply(p);
                    if (state == Space.AIR) continue;
                    if (state == Space.OUTSIDE) {
                        open.add(end);
                        break;
                    }
                    // A flush column can open up while another column still has a buildable gap.
                    stops.add(p);
                }
                checkSize(sources.size() + layer - 1);
                for (int i = 1; i < layer; i++) sources.put(project(end,direction,i),end);
                break;
            }
        }
        if (sources.isEmpty()) {
            String reason = selected.isEmpty() ? "" : open.isEmpty() ? "No gap to fill" : "No stopping block in range";
            return new Fill(new Preview(MODE,size,Set.of(),Set.of(),Set.of(),Map.of(),Map.of(),null,reason),open,stops);
        }
        // The scan already checked every destination on this server tick.
        return new Fill(extend(MODE,selected,sources,size,p -> false,false),open,stops);
    }

    private static Point project(Point p, Point direction, int layer) {
        long x = (long)p.x() + direction.x() * layer;
        long y = (long)p.y() + direction.y() * layer;
        long z = (long)p.z() + direction.z() * layer;
        if (x != (int)x || y != (int)y || z != (int)z) return null;
        return new Point((int)x,(int)y,(int)z);
    }

    private static Preview cut(Map<Point,Cell> selected, List<Point> ends, Point direction, Settings size) {
        var removed = new LinkedHashSet<Point>();
        var changes = new ArrayList<Change>();
        for (Point end : ends) {
            for (int layer = 0; layer > size.height(); layer--) {
                Point p = project(end,direction,layer);
                if (p == null) break;
                Cell before = selected.get(p);
                if (before == null) break;
                removed.add(p);
                changes.add(new Change(p,before,EMPTY));
            }
        }
        Plan plan = new Plan(MODE,changes);
        return new Preview(MODE,size,removed,removed,Set.of(),Map.of(),plan.costs(),plan,"");
    }

    private static Preview extend(String mode, Map<Point,Cell> selected, Map<Point,Point> sources,
                                  Settings size, Predicate<Point> occupied, boolean retainPieces) {
        var walls = new HashMap<Point,Piece>();
        var blocked = new LinkedHashSet<Point>();
        var placements = LinkedHashMap.<Point,String>newLinkedHashMap(sources.size());
        var changes = new ArrayList<Change>(sources.size());
        String error = "";
        for (var entry : sources.entrySet()) {
            Point p = entry.getKey();
            try {
                if (occupied.test(p)) {
                    blocked.add(p);
                    continue;
                }
            } catch (IllegalStateException failure) {
                blocked.add(p);
                String message = failure.getMessage();
                if (error.isEmpty()) error = message == null || message.isBlank() ? "Unavailable block" : message;
                continue;
            }
            Point end = entry.getValue();
            Cell source = selected.get(end);
            if (!retainPieces) {
                placements.put(p,source.block());
                changes.add(new Change(p,EMPTY,source.piece() == null ? source : new Cell(source.block(),null)));
                continue;
            }
            Piece piece = source.piece();
            int layer = 0;
            // Only upward copies continue the vertical layers of an Outline or Circle.
            if (p.y() > end.y() && piece != null && piece.role().layered() && source.lineLayer() + size.height() < MAX_HEIGHT) {
                layer = source.lineLayer() + (p.y() - end.y());
            } else {
                if (!walls.containsKey(end)) groupWall(end,selected,walls);
                piece = walls.get(end);
            }
            placements.put(p,source.block());
            changes.add(new Change(p,EMPTY,new Cell(source.block(),piece,layer)));
        }
        Plan plan = changes.isEmpty() ? null : new Plan(mode,changes);
        if (plan == null && error.isEmpty()) error = "All destinations occupied";
        return new Preview(mode,size,sources.keySet(),Set.of(),blocked,placements,
                plan == null ? Map.of() : plan.costs(),error.isEmpty() ? plan : null,error);
    }

    /** Legacy walls can span multiple planes. Their assigned pieces also mark visited cells. */
    private static void groupWall(Point start, Map<Point,Cell> selected, Map<Point,Piece> walls) {
        var wall = Piece.create(Role.WALL);
        String material = item(selected.get(start).block());
        var queue = new ArrayDeque<Point>();
        walls.put(start,wall);
        queue.add(start);
        while (!queue.isEmpty()) {
            Point p = queue.removeFirst();
            for (Point d : PIECE_STEPS) {
                Point next = project(p,d,1);
                if (next == null || walls.containsKey(next)) continue;
                Cell cell = selected.get(next);
                if (cell == null || !item(cell.block()).equals(material)) continue;
                walls.put(next,wall);
                queue.addLast(next);
            }
        }
    }
}
