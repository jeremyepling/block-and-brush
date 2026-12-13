package net.j40climb.mallet.edit;

import java.util.*;
import net.j40climb.mallet.Tool.Tier;
import org.junit.jupiter.api.Test;
import static net.j40climb.mallet.edit.Plan.*;
import static org.junit.jupiter.api.Assertions.*;

class CirclePlannerTest {
    private static final Point CENTER = new Point(-7,64,9);
    private static final String WOOL = "minecraft:white_wool";

    @Test void defaultRingHasTwelveCellsAndAnEmptyCenter() {
        var view = CirclePlanner.build(CENTER,2,WOOL,Tier.BASIC,p -> false);
        assertEquals("circle",view.shape());
        assertEquals(2,view.resolved().width());
        assertEquals(1,view.resolved().height());
        var expected = new HashSet<Point>();
        for (int i = -1; i <= 1; i++) {
            expected.add(CENTER.offset(i,0,2));
            expected.add(CENTER.offset(i,0,-2));
            expected.add(CENTER.offset(2,0,i));
            expected.add(CENTER.offset(-2,0,i));
        }
        assertEquals(expected,view.footprint());
        assertEquals(expected,view.placements().keySet());
        assertEquals(Map.of(WOOL,12),view.requirePlan().costs());
    }

    @Test void largerRingsAreSymmetricOneBlockThickAndBoundedBeforeQueryingTheWorld() {
        for (Tier tier : Tier.values()) {
            for (int r = 1; r <= 24; r++) {
                var view = CirclePlanner.build(CENTER,r,WOOL,tier,p -> false);
                var ring = view.footprint();
                assertEquals(ring.size(),view.requirePlan().changes().size());
                assertTrue(ring.contains(CENTER.offset(r,0,0)));
                assertFalse(ring.contains(CENTER));
                for (Point p : ring) {
                    int x = p.x() - CENTER.x(), z = p.z() - CENTER.z();
                    assertEquals(CENTER.y(),p.y());
                    assertEquals(r,Math.hypot(x,z),0.5);
                    assertTrue(ring.contains(CENTER.offset(-x,0,z)));
                    assertTrue(ring.contains(CENTER.offset(-z,0,x)));
                }
            }
            for (int radius : List.of(0,-1,CirclePlanner.MAX_RADIUS + 1,Integer.MAX_VALUE)) {
                assertFalse(CirclePlanner.build(CENTER,radius,WOOL,tier,p -> {
                    throw new AssertionError("Queried invalid circle");
                }).valid());
            }
        }
        assertFalse(CirclePlanner.build(new Point(0,0,Integer.MIN_VALUE),2,WOOL,Tier.BASIC,p -> false).valid());
    }

    @Test void raisingAPartialRingPreservesSkippedColumnsAndShrinkingRefundsOnlyOwnedLayers() {
        var gap = CENTER.offset(2,0,0);
        var view = CirclePlanner.build(CENTER,2,WOOL,Tier.BASIC,gap::equals);
        assertEquals(Set.of(gap),view.blocked());
        assertEquals(Map.of(WOOL,11),view.costs());
        var original = new LinkedHashMap<Point,Cell>();
        view.requirePlan().changes().forEach(c -> original.put(c.point(),c.after()));
        Piece piece = original.values().iterator().next().piece();
        assertEquals(Role.CIRCLE,piece.role());
        var obstacle = CENTER.offset(-2,1,0);
        var up = PathPlanner.resize(original,3,null,Tier.BASIC,obstacle::equals);
        assertEquals("circle",up.shape());
        assertEquals(Set.of(obstacle),up.blocked());
        assertEquals(Map.of(WOOL,21),up.costs());
        var tall = new LinkedHashMap<>(original);
        for (Change c : up.requirePlan().changes()) {
            assertEquals(new Cell(WOOL,piece,c.point().y() - CENTER.y()),c.after());
            tall.put(c.point(),c.after());
        }
        assertEquals(3,PathPlanner.height(tall));
        for (int layer = 0; layer < 3; layer++) {
            assertFalse(tall.containsKey(gap.offset(0,layer,0)));
            assertFalse(tall.containsKey(CENTER.offset(0,layer,0)));
        }
        var down = PathPlanner.resize(tall,1,null,Tier.BASIC,p -> true);
        assertEquals(original.keySet(),down.footprint());
        assertEquals(Map.of(WOOL,-21),down.requirePlan().costs());
        assertFalse(down.removed().contains(obstacle));
        assertEquals(21,down.removed().size());
    }

    @Test void raisedRingCanExceedTierPresetsButMustFitThePreview() {
        var original = new LinkedHashMap<Point,Cell>();
        CirclePlanner.build(CENTER,5,WOOL,Tier.BASIC,p -> false).requirePlan().changes()
                .forEach(c -> original.put(c.point(),c.after()));
        assertEquals(28,original.size());
        assertFalse(PathPlanner.resize(original,MAX_HEIGHT,null,Tier.BASIC,p -> false).valid());
        assertEquals(Map.of(WOOL,252),PathPlanner.resize(original,10,null,Tier.BASIC,p -> false).requirePlan().costs());
        assertEquals(Map.of(WOOL,28),PathPlanner.resize(original,2,null,Tier.BASIC,p -> false).requirePlan().costs());
    }
}
