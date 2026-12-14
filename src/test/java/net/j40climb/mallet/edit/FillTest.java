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
            assertEquals("fill",fill.preview().requirePlan().operation());
            assertEquals(Map.of(WOOL.block(),1),fill.preview().costs());
        }
    }

    @Test void separateRunsCopyTheirOwnMaterialAndSkipOpenSpace() {
        Point high = new Point(0,3,0), open = new Point(1,0,0), flush = new Point(2,0,0);
        var fill = Extrusion.fill(Map.of(ZERO,WOOL,high,STONE,open,STONE,flush,WOOL),UP,p -> {
            if (p.x() == 1) return p.y() == 8 ? OUTSIDE : AIR;
            return p.x() == 2 || p.y() == 5 ? SOLID : AIR;
        });
        assertEquals(Set.of(open),fill.open());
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
