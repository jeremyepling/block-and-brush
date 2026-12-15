package net.j40climb.mallet.edit;

import java.util.BitSet;
import net.j40climb.mallet.edit.Plan.Point;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PointHashTest {
    @Test void densePreviewsSpreadAcrossTheTableInEveryOrientation() {
        int count = 128 * 128;
        // Measure distinct initial buckets at 50% load without a machine-dependent timing limit.
        for (int axis = 0; axis < 3; axis++) {
            var buckets = new BitSet(2 * count);
            for (int a = -64; a < 64; a++) for (int b = 0; b < 128; b++) {
                var p = switch (axis) {
                    case 0 -> new Point(7, a, b);
                    case 1 -> new Point(a, 7, b);
                    default -> new Point(a, b, 7);
                };
                buckets.set(Math.floorMod(p.hashCode(), 2 * count));
            }
            assertTrue(buckets.cardinality() > count * .70, "Clustered plane on axis " + axis);
        }
    }
}
