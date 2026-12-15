package net.j40climb.mallet.edit;

import java.util.*;
import net.j40climb.mallet.Tool.Tier;
import net.j40climb.mallet.edit.Plan.Point;

/** Only clicked vertices persist. The rendered path always includes the current endpoint. */
public record LineDraft(List<Point> vertices) {
    public static final LineDraft EMPTY = new LineDraft(List.of());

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

    public boolean closes(Point target) {
        return vertices.size() > 1 && !vertices.getLast().equals(target) && vertices.contains(target);
    }

    public int segmentBlocks(Point target) {
        return vertices.isEmpty() ? 0 : PathPlanner.segmentBlocks(vertices.getLast(),target);
    }

    public Set<Point> base(Point target, Tier tier) {
        return PathPlanner.line(withEnd(target),tier);
    }
}
