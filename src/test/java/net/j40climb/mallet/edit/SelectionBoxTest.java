package net.j40climb.mallet.edit;

import java.util.*;
import net.j40climb.mallet.Tool.Tier;
import org.junit.jupiter.api.Test;
import static net.j40climb.mallet.edit.Plan.*;
import static org.junit.jupiter.api.Assertions.*;

class SelectionBoxTest {
    private static final Point START = new Point(-1,68,-2);
    private static final Cell STONE = new Cell("minecraft:stone",null);
    private static final Cell WOOL = new Cell("minecraft:white_wool",null);

    @Test void boundsApplyToTheEntireVolumeBeforeAnyRead() {
        assertEquals(MAX_CELLS,SelectionBox.between(START,START.offset(MAX_CELLS-1,0,0)).width());
        assertThrows(IllegalStateException.class,() -> SelectionBox.between(START,START.offset(0,MAX_HEIGHT,0)));
        assertThrows(IllegalStateException.class,() -> SelectionBox.between(START,START.offset(31,31,32)));
        assertThrows(IllegalStateException.class,() -> SelectionBox.between(
                new Point(Integer.MIN_VALUE,0,0),new Point(Integer.MAX_VALUE,0,0)));
    }

    @Test void orderedScanIncludesHiddenBlocksAndRejectsUnreadableCells() {
        Point end = START.offset(2,2,2);
        var box = SelectionBox.between(end,START);
        assertEquals(box,SelectionBox.between(START,end));
        Point middle = START.offset(1,1,1);
        var world = Map.of(START,STONE,middle,WOOL,end,STONE);
        var visited = new HashSet<Point>();
        var cells = box.cells(p -> {
            assertTrue(visited.add(p));
            return world.getOrDefault(p,EMPTY);
        });
        assertEquals(27,visited.size());
        assertEquals(List.of(START,middle,end),List.copyOf(cells.keySet()));
        assertEquals(world,cells);
        assertThrows(IllegalStateException.class,() -> box.cells(p -> {
            if (p.equals(middle)) throw new IllegalStateException("Outside loaded world");
            return STONE;
        }));
    }

    @Test void flatFramesLeaveTheMiddleOpenAndCollapseToOneRowOrOneBlock() {
        for (Point d : List.of(new Point(2,0,2),new Point(0,2,2),new Point(2,2,0))) {
            var frame = SelectionBox.between(START,START.offset(d.x(),d.y(),d.z())).frame();
            assertEquals(8,frame.size());
            assertFalse(frame.contains(START.offset(d.x()/2,d.y()/2,d.z()/2)));
        }
        assertEquals(Set.of(START,START.offset(0,1,0),START.offset(0,2,0)),
                SelectionBox.between(START,START.offset(0,2,0)).frame());
        assertEquals(Set.of(START),SelectionBox.between(START,START).frame());
    }

    @Test void outlineBuildsTwelveEdgesOnceAndNeverChargesForAnOccupiedCorner() {
        var box = SelectionBox.between(START,START.offset(2,2,2));
        var preview = MalletPlanner.outline(box,STONE.block(),Tier.BASIC,START::equals);
        assertEquals(20,preview.footprint().size());
        assertFalse(preview.footprint().contains(START.offset(1,1,1)));
        assertFalse(preview.footprint().contains(START.offset(1,1,0)));
        assertEquals(Set.of(START),preview.blocked());
        var plan = preview.requirePlan();
        assertEquals("line",plan.operation());
        assertEquals(Map.of(STONE.block(),19),plan.costs());
        assertEquals(Map.of(STONE.block(),-19),plan.inverse().costs());
        assertTrue(plan.changes().stream().allMatch(c -> !c.point().equals(START)
                && c.before().equals(EMPTY) && c.after().equals(STONE)));
    }

    @Test void extrusionTakesTheOutermostStatePerColumnAndLeavesGapsBehindIt() {
        var front = START.offset(0,0,2);
        var side = START.offset(1,0,0);
        var world = Map.of(START,STONE,side,STONE,front,WOOL);
        var box = SelectionBox.between(front.offset(1,0,0),START);
        var positive = new Point(0,0,1);
        var selected = box.front(positive,p -> world.getOrDefault(p,EMPTY));
        assertEquals(Map.of(front,WOOL,side,STONE),selected);
        assertEquals(Map.of(START,STONE,side,STONE),box.front(new Point(0,0,-1),p -> world.getOrDefault(p,EMPTY)));
        var extrusion = Extrusion.placement(selected,positive,1,world::containsKey);
        assertEquals(Map.of(front.offset(0,0,1),WOOL.block(),side.offset(0,0,1),STONE.block()),extrusion.placements());
    }

    @Test void breakAndMoveUseTheSameBoxAndOnlyRefundDisplacedMaterialsOnMove() {
        var other = START.offset(1,1,0);
        var cells = Map.of(START,STONE,other,WOOL);
        var cut = MalletPlanner.box(START,other,Tier.BASIC,p -> cells.getOrDefault(p,EMPTY));
        assertEquals(cells.keySet(),cut.removed());
        assertEquals(Map.of(STONE.block(),-1,WOOL.block(),-1),cut.requirePlan().costs());
        var destination = START.offset(0,0,1);
        var move = MalletPlanner.moveBox(other,START,new Point(0,0,1),
                p -> p.equals(destination) ? WOOL : cells.getOrDefault(p,EMPTY),p -> Set.of());
        assertEquals(cells,move.sources());
        assertEquals(Set.of(destination),move.replacements());
        assertEquals(Map.of(WOOL.block(),-1),move.preview().requirePlan().costs());
        assertEquals(Map.of(destination,STONE.block(),other.offset(0,0,1),WOOL.block()),move.preview().placements());
    }
}
