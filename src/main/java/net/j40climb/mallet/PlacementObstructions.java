package net.j40climb.mallet;

import java.util.*;
import net.j40climb.mallet.edit.Plan;
import static net.j40climb.mallet.edit.Plan.*;

/** A single projection of an unconfirmed Mallet build. Never used to trim a committed plan. */
final class PlacementObstructions {
    private final Map<Point,Set<Point>> sources = new HashMap<>();
    private final Set<Point> excluded = new HashSet<>();

    // A plant mate or a neighbor's link exists only because of the original placements.
    // Resolve those origins as each secondary change is projected, including stacked walls.
    void dependsOn(Point effect, Point source) {
        var origins = sources.computeIfAbsent(effect, ignored -> new HashSet<>());
        var indirect = sources.get(source);
        if (indirect == null) origins.add(source);
        else origins.addAll(indirect);
    }

    boolean exclude(Point effect) {
        var origins = sources.get(effect);
        if (origins == null) return false;
        excluded.addAll(origins);
        return true;
    }

    static Plan resolve(BuildService.World world, Plan plan, Set<Point> skipped) {
        // Every retry removes at least one intended placement. Rebuild incidental changes
        // and landing sites from scratch so a skipped cell never leaves a stale side effect.
        while (true) {
            var pass = new PlacementObstructions();
            var covered = PlacementCover.capture(world,plan,pass);
            var projected = world.resolveConnections(covered,pass);
            if (pass.excluded.isEmpty()) {
                for (var point : PlacementDisplacement.obstructions(world.level(),world.player(),projected)) {
                    if (!pass.exclude(point)) pass.excluded.add(point);
                }
            }
            if (pass.excluded.isEmpty()) return projected;
            var remaining = new ArrayList<Change>();
            boolean places = false;
            boolean reduced = false;
            for (var change : plan.changes()) {
                if (!change.after().equals(EMPTY) && !change.after().block().equals(change.before().block())) {
                    if (pass.excluded.contains(change.point())) {
                        world.validateAccess(BuildService.World.pos(change.point()));
                        skipped.add(change.point());
                        reduced = true;
                        // An overlapping roof member keeps its material and joins the adjusted roof.
                        if (!change.before().equals(EMPTY)) {
                            var retained = change.after().painted(change.before().block());
                            if (!retained.equals(change.before()))
                                remaining.add(new Change(change.point(),change.before(),retained));
                        }
                        continue;
                    }
                    places = true;
                }
                remaining.add(change);
            }
            if (!reduced) throw new IllegalStateException("Cannot safely change a neighboring block");
            if (!places) return null;
            plan = new Plan(plan.operation(),remaining);
        }
    }
}
