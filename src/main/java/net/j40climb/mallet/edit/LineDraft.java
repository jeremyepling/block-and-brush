package net.j40climb.mallet.edit;

import java.util.*;
import net.j40climb.mallet.Tool.Tier;
import net.j40climb.mallet.edit.Plan.Point;

/** Only clicked vertices survive retargeting. A guide is never a paid change. */
public record LineDraft(List<Point> vertices, int height) {
    public static final LineDraft EMPTY = new LineDraft(List.of(),1);

    public LineDraft {
        vertices = List.copyOf(vertices);
    }

    public LineDraft scroll(int steps, Tier tier) {
        if (vertices.isEmpty()) throw new IllegalStateException("Add the first point");
        return new LineDraft(vertices, Math.clamp((long)height + steps,1,tier.wallHeight));
    }

    private List<Point> withEnd(Point target) {
        var points = new ArrayList<>(vertices);
        points.add(target);
        return points;
    }

    public LineDraft add(Point target, Tier tier) {
        if (vertices.contains(target)) throw new IllegalStateException("Right-click this point to finish");
        var points = withEnd(target);
        PathPlanner.raised(PathPlanner.line(points,tier),height,tier);
        return new LineDraft(points,height);
    }

    public boolean closes(Point target) {
        return vertices.size() > 1 && !vertices.getLast().equals(target) && vertices.contains(target);
    }

    public Set<Point> base(Point target, Tier tier) {
        var points = vertices.isEmpty() || closes(target) ? withEnd(target) : vertices;
        return PathPlanner.line(points,tier);
    }

    public List<Point> guide(Point target, Tier tier) {
        if (vertices.isEmpty() || vertices.contains(target)) return List.of();
        var start = vertices.getLast();
        // Only show the active segment, even if the candidate path exceeds this tier.
        return PathPlanner.line(List.of(start,target),tier).stream().filter(p -> !p.equals(start)).toList();
    }
}
