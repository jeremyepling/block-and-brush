package net.j40climb.mallet.edit;

import java.util.*;
import java.util.function.Function;
import java.util.function.Predicate;
import net.j40climb.mallet.Tool.Tier;
import net.j40climb.mallet.edit.MalletPlanner.Preview;
import net.j40climb.mallet.edit.MalletPlanner.Settings;
import static net.j40climb.mallet.edit.Plan.*;

/** Extrude the top of each selected vertical run, or cut down through that run alone. */
public final class Extrusion {
    private Extrusion() {}

    private static final String MODE = "extrude";
    private static final List<Point> STEPS = List.of(
            new Point(1,0,0),new Point(-1,0,0),new Point(0,0,1),new Point(0,0,-1),
            new Point(1,0,1),new Point(-1,0,1),new Point(1,0,-1),new Point(-1,0,-1),
            new Point(0,1,0),new Point(0,-1,0));

    /** Item identity connects different orientations and pieces. Keep their exact source cells for commit. */
    public static Map<Point,Cell> connected(Point start, Tier tier, Function<Point,Cell> read) {
        Cell first = read.apply(start);
        if (first.equals(EMPTY)) throw new IllegalStateException("Choose a supported block to extrude");
        String material = item(first.block());
        var cells = new LinkedHashMap<Point,Cell>();
        var visited = new HashSet<Point>();
        var queue = new ArrayDeque<Point>();
        cells.put(start,first);
        visited.add(start);
        queue.add(start);
        while (!queue.isEmpty()) {
            Point p = queue.removeFirst();
            for (Point d : STEPS) {
                Point next = p.offset(d.x(),d.y(),d.z());
                if ((long)p.x() + d.x() != next.x() || (long)p.y() + d.y() != next.y()
                        || (long)p.z() + d.z() != next.z() || !visited.add(next)) continue;
                Cell cell = read.apply(next);
                if (!item(cell.block()).equals(material)) continue;
                cells.put(next,cell);
                if (cells.size() > tier.limit)
                    throw new IllegalStateException("Choose a smaller connected group (maximum " + tier.limit + ")");
                queue.addLast(next);
            }
        }
        return Collections.unmodifiableMap(cells);
    }

    public static Map<Point,Cell> include(Map<Point,Cell> selected, Map<Point,Cell> candidate, Tier tier) {
        tier.check(selected.size());
        tier.check(candidate.size());
        var combined = new LinkedHashMap<>(selected);
        candidate.forEach((p,cell) -> {
            Cell previous = combined.putIfAbsent(p,cell);
            if (previous != null && !previous.equals(cell))
                throw new IllegalStateException("Selection changed. Select it again");
            tier.check(combined.size());
        });
        return Collections.unmodifiableMap(combined);
    }

    public static Preview preview(Map<Point,Cell> selected, int height, Tier tier, Predicate<Point> occupied) {
        var size = new Settings(selected.size(),height,1,0,0,0,0);
        if (selected.size() > tier.limit || Math.abs((long)height) > tier.wallHeight)
            return MalletPlanner.invalid(MODE,size,List.of(),"Extrusion exceeds this Mallet's limits");
        if (height == 0)
            return new Preview(MODE,size,Set.of(),Set.of(),Set.of(),Map.of(),Map.of(),null,"");
        if (selected.isEmpty() || selected.containsValue(EMPTY))
            return MalletPlanner.invalid(MODE,size,List.of(),"Select blocks to extrude");
        var tops = selected.keySet().stream()
                .filter(p -> p.y() == Integer.MAX_VALUE || !selected.containsKey(p.offset(0,1,0))).toList();
        if (height < 0) return cut(selected,tops,size);

        // Visit nearer layers first so overlapping projections copy the nearest selected top.
        var sources = new LinkedHashMap<Point,Point>();
        for (int layer = 1; layer <= height; layer++) {
            for (Point top : tops) {
                if (top.y() > Integer.MAX_VALUE - layer)
                    return MalletPlanner.invalid(MODE,size,List.of(),"Extrusion outside world bounds");
                Point destination = top.offset(0,layer,0);
                if (!selected.containsKey(destination)) sources.putIfAbsent(destination,top);
                if (sources.size() > tier.limit)
                    return MalletPlanner.invalid(MODE,size,List.of(),"This tool supports up to " + tier.limit + " blocks");
            }
        }
        return extend(selected,sources,size,tier,occupied);
    }

    private static Preview cut(Map<Point,Cell> selected, List<Point> tops, Settings size) {
        var removed = new LinkedHashSet<Point>();
        var changes = new ArrayList<Change>();
        for (Point top : tops) {
            for (int layer = 0; layer > size.height(); layer--) {
                if (top.y() < Integer.MIN_VALUE - layer) break;
                Point p = top.offset(0,layer,0);
                Cell before = selected.get(p);
                if (before == null) break;
                removed.add(p);
                changes.add(new Change(p,before,EMPTY));
            }
        }
        Plan plan = new Plan(MODE,changes);
        return new Preview(MODE,size,removed,removed,Set.of(),Map.of(),plan.costs(),plan,"");
    }

    private static Preview extend(Map<Point,Cell> selected, Map<Point,Point> sources, Settings size,
                                  Tier tier, Predicate<Point> occupied) {
        var walls = new HashMap<Point,Piece>();
        var blocked = new LinkedHashSet<Point>();
        var placements = new LinkedHashMap<Point,String>();
        var changes = new ArrayList<Change>();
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
            Point top = entry.getValue();
            Cell source = selected.get(top);
            Piece piece = source.piece();
            int layer = 0;
            if (piece != null && piece.role().layered() && source.lineLayer() + size.height() < tier.wallHeight) {
                layer = source.lineLayer() + p.y() - top.y();
            } else {
                if (!walls.containsKey(top)) {
                    Piece wall = Piece.create(Role.WALL);
                    connected(top,tier,q -> selected.getOrDefault(q,EMPTY)).keySet().forEach(q -> walls.put(q,wall));
                }
                piece = walls.get(top);
            }
            placements.put(p,source.block());
            changes.add(new Change(p,EMPTY,new Cell(source.block(),piece,layer)));
        }
        Plan plan = changes.isEmpty() ? null : new Plan(MODE,changes);
        if (plan == null && error.isEmpty()) error = "All destinations occupied";
        return new Preview(MODE,size,sources.keySet(),Set.of(),blocked,placements,
                plan == null ? Map.of() : plan.costs(),error.isEmpty() ? plan : null,error);
    }
}
