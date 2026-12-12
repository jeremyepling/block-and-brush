package net.j40climb.mallet.edit;

import java.util.*;
import java.util.function.Function;
import net.j40climb.mallet.Tool.Tier;
import static net.j40climb.mallet.edit.Plan.*;

/** Pure shape and brush algorithms. Callers choose the piece and seed exactly once per stroke. */
public final class Planner {
    private Planner() {}

    public static Plan build(String mode, Point anchor, int dx, int dz, String block,
                             Function<Point,Cell> read) {
        return build(mode, anchor, dx, dz, block, Tier.BASIC, read);
    }

    public static Plan build(String mode, Point anchor, int dx, int dz, String block,
                             Tier tier, Function<Point,Cell> read) {
        return MalletPlanner.preview(mode,anchor,dx,dz,block,tier,
                MalletPlanner.Settings.DEFAULT,List.of(),read).requirePlan();
    }

    public static Plan cut(Point start, int dx, int dz, boolean opening, Function<Point,Cell> read) {
        return MalletPlanner.preview(opening ? "opening" : "break",start,dx,dz,null,Tier.BASIC,
                MalletPlanner.Settings.DEFAULT,List.of(),read).requirePlan();
    }

    /** Keep the structural identity of every selected cell, including additive selections. */
    public static Optional<Plan> paint(String style, Map<Point,Cell> cells, Map<Point,String> proposed) {
        var changes = new ArrayList<Change>();
        cells.forEach((p,before) -> {
            String next = proposed.getOrDefault(p,before.block());
            if (!before.block().equals(next)) changes.add(new Change(p,before,before.painted(next)));
        });
        return changes.isEmpty() ? Optional.empty() : Optional.of(new Plan(style,changes));
    }
}
