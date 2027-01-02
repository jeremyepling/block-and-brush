package net.j40climb.mallet.edit;

import java.util.*;
import net.j40climb.mallet.Tool.Tier;
import net.j40climb.mallet.edit.Plan.Point;

/** Clicks extend a live path. Dragging an existing handle leaves just the edited path selected. */
public record LineDraft(List<Point> vertices, boolean settled) {
    public static final LineDraft EMPTY = new LineDraft(List.of());

    public LineDraft(List<Point> vertices) { this(vertices,false); }

    public LineDraft {
        vertices = List.copyOf(vertices);
    }

    private List<Point> withEnd(Point target) {
        var points = new ArrayList<>(vertices);
        points.add(target);
        return points;
    }

    public LineDraft add(Point target, Tier tier) {
        if (vertices.contains(target)) throw new IllegalStateException("Right-click this point to finish");
        var points = withEnd(target);
        PathPlanner.line(points,tier);
        return new LineDraft(points);
    }

    public record Handle(int first, int last, Point cell) {
        public boolean vertex() { return first == last; }
    }

    /** Corners win over any crossing segment. At a crossing pick the latest segment. */
    public Handle pick(Point cell) {
        int index = vertices.indexOf(cell);
        if (index >= 0) return new Handle(index,index,cell);
        for (int i = vertices.size()-1; i > 0; i--)
            if (PathPlanner.onSegment(vertices.get(i-1),vertices.get(i),cell))
                return new Handle(i-1,i,cell);
        return null;
    }

    public LineDraft drag(Handle handle, Point target) {
        var points = new ArrayList<>(vertices);
        var from = handle.cell();
        for (int i = handle.first(); i <= handle.last(); i++)
            points.set(i,points.get(i).offset(target.x()-from.x(),target.y()-from.y(),target.z()-from.z()));
        if (new HashSet<>(points).size() != points.size())
            throw new IllegalStateException("Choose a different point");
        return new LineDraft(points,true);
    }

    public boolean closes(Point target) {
        return !settled && vertices.size() > 1 && !vertices.getLast().equals(target) && vertices.contains(target);
    }

    public int segmentBlocks(Point target) {
        if (vertices.isEmpty()) return 0;
        if (settled) return vertices.size() < 2 ? 1
                : PathPlanner.segmentBlocks(vertices.get(vertices.size()-2),vertices.getLast());
        return PathPlanner.segmentBlocks(vertices.getLast(),target);
    }

    public Set<Point> base(Point target, Tier tier) {
        return PathPlanner.line(settled ? vertices : withEnd(target),tier);
    }
}
