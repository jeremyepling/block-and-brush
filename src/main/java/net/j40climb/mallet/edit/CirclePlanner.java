package net.j40climb.mallet.edit;

import java.util.*;
import java.util.function.Predicate;
import net.j40climb.mallet.Tool.Tier;
import net.j40climb.mallet.edit.MalletPlanner.Settings;
import static net.j40climb.mallet.edit.Plan.*;

/** A horizontal midpoint circle. Later height edits use the actual owned columns, even on a partial ring. */
public final class CirclePlanner {
    private CirclePlanner() {}

    // The midpoint ring has four quadrants of round(sqrt(2) * radius) cells each.
    public static final int MAX_RADIUS = (int) ((MAX_CELLS / 4 + 0.5) / Math.sqrt(2));

    public static MalletPlanner.Preview build(Point center, int radius, String material,
                                              Tier tier, Predicate<Point> occupied) {
        var size = new Settings(radius,1,1,0,0,0,0);
        if (radius < 1 || radius > MAX_RADIUS)
            return MalletPlanner.invalid("circle",size,List.of(center),"Choose a radius from 1 to " + MAX_RADIUS);
        if (center.x() < Integer.MIN_VALUE + radius || center.x() > Integer.MAX_VALUE - radius
                || center.z() < Integer.MIN_VALUE + radius || center.z() > Integer.MAX_VALUE - radius)
            return MalletPlanner.invalid("circle",size,List.of(center),"Circle outside world bounds");

        var ring = new LinkedHashSet<Point>();
        int x = radius;
        int error = 1 - radius;
        // Reflect one octant. The set counts the axes and diagonal only once.
        for (int z = 0; z <= x; z++) {
            ring.add(center.offset(x,0,z));
            ring.add(center.offset(z,0,x));
            ring.add(center.offset(-z,0,x));
            ring.add(center.offset(-x,0,z));
            ring.add(center.offset(-x,0,-z));
            ring.add(center.offset(-z,0,-x));
            ring.add(center.offset(z,0,-x));
            ring.add(center.offset(x,0,-z));
            if (error < 0) error += 2*z + 3;
            else {
                error += 2*(z - x) + 5;
                x--;
            }
        }
        return MalletPlanner.construction("circle",size,tier,ring,Piece.create(Role.CIRCLE),
                material,occupied,Map.of(),p -> 0);
    }
}
