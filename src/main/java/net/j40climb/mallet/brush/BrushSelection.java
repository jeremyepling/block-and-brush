package net.j40climb.mallet.brush;

import java.util.*;
import java.util.function.*;
import static net.j40climb.mallet.edit.Plan.*;

/** Locked surface snapshot. Unsupported cells are holes, never implicit replacements. */
public record BrushSelection(Map<Point,Cell> cells, Map<Point,Point> normals, String label,
                             Map<Point,Group> groups) {
    public record Group(Point anchor, String label) {}
    public BrushSelection {
        limit(cells.size());
        cells = Collections.unmodifiableMap(new LinkedHashMap<>(cells));
        normals = Collections.unmodifiableMap(new HashMap<>(normals));
        groups = Collections.unmodifiableMap(new HashMap<>(groups));
        if (cells.isEmpty() || !cells.keySet().equals(normals.keySet()) || !cells.keySet().equals(groups.keySet()))
            throw new IllegalStateException("No paintable blocks on that face");
    }

    private static void limit(long n) {
        if (n > MAX_CELLS) throw new IllegalStateException("Select a smaller surface (maximum " + MAX_CELLS + ")");
    }

    /** Keep the original selection intact so cycling the filter can restore every surface. */
    public BrushSelection filtered(BrushSettings.Shape shape) {
        if (shape == BrushSettings.Shape.ALL) return this;
        var selected = new LinkedHashMap<Point,Cell>();
        cells.forEach((p,c) -> {
            if (Pigments.matches(c.block(),shape)) selected.put(p,c);
        });
        if (selected.isEmpty()) throw new IllegalStateException("No matching shapes in selection");
        var faces = new HashMap<>(normals);
        var membership = new HashMap<>(groups);
        faces.keySet().retainAll(selected.keySet());
        membership.keySet().retainAll(selected.keySet());
        return new BrushSelection(selected,faces,label,membership);
    }

    public BrushSelection plus(BrushSelection other) {
        var combined = new LinkedHashMap<>(cells);
        var faces = new LinkedHashMap<>(normals);
        var membership = new HashMap<>(groups);
        other.cells.forEach(combined::putIfAbsent);
        other.normals.forEach(faces::putIfAbsent);
        other.groups.forEach(membership::putIfAbsent);
        return new BrushSelection(combined,faces,"Multiple surfaces",membership);
    }

    /** Remove the original stroke, even for a rectangle or a single block inside a larger face. */
    public Optional<BrushSelection> deselect(Point hit) {
        Group removed = Objects.requireNonNull(groups.get(hit));
        var remaining = new LinkedHashMap<>(cells);
        var faces = new HashMap<>(normals);
        var membership = new HashMap<>(groups);
        membership.values().removeIf(removed::equals);
        if (membership.isEmpty()) return Optional.empty();
        remaining.keySet().retainAll(membership.keySet());
        faces.keySet().retainAll(membership.keySet());
        String name = new HashSet<>(membership.values()).size() == 1
                ? membership.values().iterator().next().label() : "Multiple surfaces";
        return Optional.of(new BrushSelection(remaining,faces,name,membership));
    }

    /** A distant edge is fine, but moving away from a whole stroke loses its authorization. */
    public void checkReach(Predicate<Point> near) {
        var pending = new HashSet<>(groups.values());
        for (var entry : groups.entrySet()) {
            if (near.test(entry.getKey())) pending.remove(entry.getValue());
            if (pending.isEmpty()) return;
        }
        throw new IllegalStateException("Move closer to the selected surfaces");
    }

    public void check(Function<Point,Cell> read) {
        for (var e : cells.entrySet()) if (!e.getValue().equals(read.apply(e.getKey())))
            throw new IllegalStateException("Surface changed. Select it again");
    }

    /** A wall clicked on its cap still weathers on its exterior. Roof pitch is derived separately. */
    public static Point pieceNormal(Role role, Collection<Point> members, Point hit, Point viewer) {
        if (role == Role.ROOF || role == Role.FLOOR)
            return new Point(0,hit.y() < 0 && role == Role.FLOOR ? -1 : 1,0);
        if (role != Role.WALL) return hit;
        Point start = members.iterator().next();
        if (members.stream().allMatch(p -> p.x() == start.x()))
            return new Point(hit.x() != 0 ? hit.x() : viewer.x() < 0 ? -1 : 1,0,0);
        if (members.stream().allMatch(p -> p.z() == start.z()))
            return new Point(0,0,hit.z() != 0 ? hit.z() : viewer.z() < 0 ? -1 : 1);
        return hit;
    }

    public static BrushSelection of(Collection<Point> members, Point face, Function<Point,Cell> read,
                                    String label) {
        limit(members.size());
        var cells = new LinkedHashMap<Point,Cell>();
        for (var p : members) cells.put(p,read.apply(p));
        return stroke(cells,face,label);
    }

    /** Lock the same ordered source snapshot that Extrude discovered, without reading the world again. */
    public static BrushSelection surface(Map<Point,Cell> cells, Point face) {
        return stroke(cells,face,"Surface");
    }

    private static BrushSelection stroke(Map<Point,Cell> cells, Point face, String label) {
        limit(cells.size());
        var normals = new HashMap<Point,Point>();
        var groups = new HashMap<Point,Group>();
        Group group = cells.isEmpty() ? null : new Group(cells.keySet().iterator().next(),label);
        for (var p : cells.keySet()) {
            normals.put(p,face);
            groups.put(p,group);
        }
        return new BrushSelection(cells,normals,label,groups);
    }

    private static int dot(Point p, Point n) { return p.x()*n.x()+p.y()*n.y()+p.z()*n.z(); }

    public static BrushSelection rectangle(Point a, Point b, Point face, Function<Point,Cell> read,
                                           Predicate<Point> exposed) {
        if (dot(a,face) != dot(b,face)) throw new IllegalStateException("Pick two corners on the same plane");
        limit((1L+Math.abs(a.x()-b.x()))*(1L+Math.abs(a.y()-b.y()))*(1L+Math.abs(a.z()-b.z())));
        Cell first = read.apply(a);
        if (first == null || first.equals(EMPTY))
            throw new IllegalStateException("First corner changed. Mark the rectangle again");
        var members = new ArrayList<Point>();
        for (int x=Math.min(a.x(),b.x()); x<=Math.max(a.x(),b.x()); x++)
            for (int y=Math.min(a.y(),b.y()); y<=Math.max(a.y(),b.y()); y++)
                for (int z=Math.min(a.z(),b.z()); z<=Math.max(a.z(),b.z()); z++) {
                    var p = new Point(x,y,z);
                    var c = read.apply(p);
                    if (c != null && exposed.test(p) && (first.roofsOnly().piece() == null
                            ? item(first.block()).equals(item(c.block())) : first.piece().equals(c.piece()))) members.add(p);
                }
        return of(members,face,read,"Rectangle");
    }
}
