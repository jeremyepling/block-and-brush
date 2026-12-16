package net.j40climb.mallet.edit;

import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import net.j40climb.mallet.edit.Plan.Cell;
import net.j40climb.mallet.edit.Plan.Point;
import static net.j40climb.mallet.edit.Plan.EMPTY;
import static net.j40climb.mallet.edit.Extrusion.Space.*;

class FillTest {
    private static final Point ZERO = new Point(0,0,0), UP = new Point(0,1,0);
    private static final Cell WOOL = new Cell("minecraft:white_wool",null);
    private static final Cell STONE = new Cell("minecraft:cobblestone",null);

    @Test void firstStopOnEachOfSixFacesIsNeverOverwrittenOrReadPast() {
        for (var d : List.of(UP,new Point(0,-1,0),new Point(1,0,0),new Point(-1,0,0),
                new Point(0,0,1),new Point(0,0,-1))) {
            var stop = d.offset(d.x(),d.y(),d.z());
            var fill = Extrusion.fill(Map.of(ZERO,WOOL),d,p -> {
                if (p.equals(d)) return AIR;
                if (p.equals(stop)) return SOLID;
                return fail("Read past stop " + p);
            });
            assertEquals(Set.of(stop),fill.stops());
            assertEquals(Map.of(d,WOOL.block()),fill.preview().placements());
            assertEquals("extrude",fill.preview().requirePlan().operation());
            assertEquals(Map.of(WOOL.block(),1),fill.preview().costs());
        }
    }

    @Test void playerPlaneCapsAllSixDirectionsAndNeverExtendsAwayFromThePlayer() {
        for (var d : List.of(UP,new Point(0,-1,0),new Point(1,0,0),new Point(-1,0,0),
                new Point(0,0,1),new Point(0,0,-1))) {
            int sign = d.x() + d.y() + d.z();
            var second = d.offset(d.x(),d.y(),d.z());
            var fill = Extrusion.fill(Map.of(ZERO,WOOL),d,p -> {
                assertTrue(p.equals(d) || p.equals(second), "Read into the player plane");
                return AIR;
            },3*sign);
            assertEquals(Map.of(d,WOOL.block(),second,WOOL.block()),fill.preview().placements());
            assertTrue(fill.stops().isEmpty());
            assertTrue(fill.open().isEmpty());
            for (int plane : List.of(sign,0,-sign)) {
                var wrongSide = Extrusion.fill(Map.of(ZERO,WOOL),d,p -> fail(),plane);
                assertFalse(wrongSide.preview().valid());
                assertTrue(wrongSide.preview().costs().isEmpty());
            }
        }
    }

    @Test void ceilingColumnsStopAboveThePlayerOrAtAnEarlierObstacleAndSkipUnloadedGaps() {
        var ceiling = Map.of(new Point(-5,15,2),WOOL,new Point(6,15,2),STONE,new Point(7,15,2),WOOL);
        var blocked = new Point(6,13,2);
        var fill = Extrusion.fill(ceiling,new Point(0,-1,0),p -> {
            if (p.x() == 7 && p.y() == 13) return OUTSIDE;
            return p.equals(blocked) ? SOLID : AIR;
        },11);
        assertEquals(Set.of(blocked),fill.stops());
        assertEquals(Set.of(new Point(7,15,2)),fill.open());
        assertEquals(Map.of(new Point(-5,14,2),WOOL.block(),new Point(-5,13,2),WOOL.block(),
                new Point(-5,12,2),WOOL.block(),new Point(6,14,2),STONE.block()),fill.preview().placements());
        assertEquals(Map.of(WOOL.block(),3,STONE.block(),1),fill.preview().requirePlan().costs());
    }

    @Test void separateRunsCopyTheirOwnMaterialAndSkipOpenSpace() {
        Point high = new Point(0,3,0), open = new Point(1,0,0), flush = new Point(2,0,0);
        var fill = Extrusion.fill(Map.of(ZERO,WOOL,high,STONE,open,STONE,flush,WOOL),UP,p -> {
            if (p.x() == 1) return p.y() == 8 ? OUTSIDE : AIR;
            return p.x() == 2 || p.y() == 5 ? SOLID : AIR;
        });
        assertEquals(Set.of(open),fill.open());
        assertEquals(Set.of(high,new Point(0,5,0),new Point(2,1,0)),fill.stops());
        var plan = fill.preview().requirePlan();
        assertEquals(Map.of(UP,WOOL.block(),new Point(0,2,0),WOOL.block(),
                new Point(0,4,0),STONE.block()),fill.preview().placements());
        assertEquals(Map.of(WOOL.block(),2,STONE.block(),1),plan.costs());
        assertTrue(plan.changes().stream().allMatch(c -> c.before().equals(EMPTY) && c.after().piece() == null));
        assertEquals(3,plan.inverse().changes().size());
    }

    @Test void openOrFlushSelectionHasNoCommitAndNoDebit() {
        for (var space : List.of(OUTSIDE,SOLID)) {
            var fill = Extrusion.fill(Map.of(ZERO,WOOL),UP,p -> space);
            assertFalse(fill.preview().valid());
            assertTrue(fill.preview().costs().isEmpty());
            assertEquals(space == OUTSIDE ? Set.of(ZERO) : Set.of(),fill.open());
        }
        assertFalse(Extrusion.fill(Map.of(),UP,p -> fail()).preview().valid());
    }
}
