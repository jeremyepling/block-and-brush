package net.j40climb.mallet.edit;

import java.util.*;
import net.j40climb.mallet.Tool.Tier;
import com.google.gson.Gson;
import org.junit.jupiter.api.Test;
import static net.j40climb.mallet.edit.PathPlanner.*;
import static net.j40climb.mallet.edit.Plan.*;
import static org.junit.jupiter.api.Assertions.*;

class PathPlannerTest {
    private static final Point START = new Point(-3,5,-4);
    private static final String WOOL = "minecraft:white_wool";

    @Test void diagonalIncludesBothEndsAndResolvesTiesTheSameWayInReverse() {
        var expected = List.of(START,new Point(-2,5,-3),new Point(-1,4,-2),
                new Point(0,4,-2),new Point(1,3,-1));
        var ends = List.of(START,expected.getLast());
        assertEquals(expected,List.copyOf(line(ends,Tier.BASIC)));
        assertEquals(expected.reversed(),List.copyOf(line(ends.reversed(),Tier.BASIC)));
    }

    @Test void cornersRetracingAndClosingKeepTheFirstVisitToEachCell() {
        var corner = START.offset(2,0,0);
        var end = corner.offset(0,0,2);
        assertEquals(Set.of(START),line(List.of(START),Tier.BASIC));
        var path = line(List.of(START,corner,corner,end,corner,end,START),Tier.BASIC);
        assertEquals(List.of(START,START.offset(1,0,0),corner,corner.offset(0,0,1),end,
                START.offset(1,0,1)),List.copyOf(path));
    }

    @Test void onlyClosingAtAnExistingVertexMayExceedTheVertexCap() {
        for (Tier tier : Tier.values()) {
            var points = new ArrayList<Point>();
            int limit = Math.min(tier.limit,128);
            for (int i = 0; i < limit; i++) points.add(START.offset(i,0,0));
            points.add(points.get(1));
            assertEquals(limit,line(points,tier).size());
            points.add(START);
            assertThrows(IllegalStateException.class,() -> line(points,tier));
            points.removeLast();
            points.set(limit,START.offset(limit,0,0));
            assertThrows(IllegalStateException.class,() -> line(points,tier));
        }
    }

    @Test void boundsApplyToTheWholePathBeforeAnyWorldQueries() {
        var corner = START.offset(63,0,0);
        assertEquals(64,line(List.of(START,corner,START),Tier.BASIC).size());
        assertThrows(IllegalStateException.class,() -> line(List.of(START,corner,corner.offset(0,1,0)),Tier.BASIC));
        assertThrows(IllegalStateException.class,() -> line(List.of(),Tier.BASIC));
        assertThrows(IllegalStateException.class,() -> line(List.of(
                new Point(Integer.MIN_VALUE,0,0),new Point(Integer.MAX_VALUE,0,0)),Tier.MASTERWORK));
        var large = line(List.of(START,START.offset(64,0,0)),Tier.REINFORCED);
        assertThrows(IllegalStateException.class,() -> build(large,1,WOOL,Tier.BASIC,p -> {
            throw new AssertionError("Read an out-of-tier footprint");
        }));
    }

    @Test void raisingIncludesTheBaseOnceAndCountsOnlyUniqueCellsAgainstTheTier() {
        var vertical = line(List.of(START,START.offset(0,60,0)),Tier.BASIC);
        assertEquals(vertical,raised(vertical,1,Tier.BASIC));
        var wall = raised(vertical,4,Tier.BASIC);
        assertEquals(64,wall.size());
        for (int y = 0; y < 64; y++) assertTrue(wall.contains(START.offset(0,y,0)));
        assertThrows(IllegalStateException.class,() -> raised(wall,2,Tier.BASIC));
        assertThrows(IllegalStateException.class,() -> raised(Set.of(new Point(0,Integer.MAX_VALUE,0)),2,Tier.BASIC));
        for (Tier tier : Tier.values()) {
            assertEquals(tier.wallHeight,raised(Set.of(START),tier.wallHeight,tier).size());
            assertThrows(IllegalStateException.class,() -> raised(Set.of(START),tier.wallHeight + 1,tier));
            assertThrows(IllegalStateException.class,() -> raised(Set.of(START),0,tier));
        }
    }

    @Test void skippedCellsNeverEnterThePiecePaymentOrUndo() {
        var end = START.offset(2,0,0);
        var middle = START.offset(1,0,0);
        var base = line(List.of(START,end),Tier.BASIC);
        for (int height : List.of(1,2)) {
            var view = build(base,height,WOOL,Tier.BASIC,middle::equals);
            var expected = new LinkedHashSet<>(List.of(START,end));
            if (height == 2) expected.addAll(List.of(START.offset(0,1,0),middle.offset(0,1,0),end.offset(0,1,0)));
            assertEquals(Set.of(middle),view.blocked());
            assertEquals(expected,view.placements().keySet());
            assertEquals(Map.of(WOOL,expected.size()),view.costs());
            var plan = view.requirePlan();
            var piece = plan.changes().getFirst().after().piece();
            assertEquals(Role.LINE,piece.role());
            assertEquals(List.copyOf(expected),plan.changes().stream().map(Change::point).toList());
            assertTrue(plan.changes().stream().allMatch(c -> c.before().equals(EMPTY) && c.after().piece().equals(piece)));
            assertEquals(Map.of(WOOL,-expected.size()),plan.inverse().costs());
            assertTrue(plan.inverse().changes().stream().noneMatch(c -> c.point().equals(middle)));
        }
    }

    @Test void unavailableCellsVetoPartialBuildsAndFullyOccupiedPathsCostNothing() {
        var footprint = line(List.of(START,START.offset(2,0,0)),Tier.BASIC);
        var full = build(footprint,1,WOOL,Tier.BASIC,p -> true);
        assertFalse(full.valid());
        assertEquals(footprint,full.blocked());
        assertTrue(full.costs().isEmpty());
        var unavailable = build(footprint,1,WOOL,Tier.BASIC,p -> {
            if (p.equals(START)) throw new IllegalStateException("Chunk unavailable");
            return false;
        });
        assertFalse(unavailable.valid());
        assertEquals("Chunk unavailable",unavailable.error());
        assertFalse(build(footprint,1,null,Tier.BASIC,p -> false).valid());
        assertTrue(build(footprint,1,WOOL,Tier.BASIC,p -> false).valid());
    }

    @Test void resizePreservesSteppedOriginsOpeningsAndPaintAndOnlyQueriesNewLayers() {
        var step = START.offset(1,1,0);
        var hole = START.offset(0,1,0);
        var original = new LinkedHashMap<Point,Cell>();
        build(Set.of(START,step),3,WOOL,Tier.BASIC,hole::equals).requirePlan().changes()
                .forEach(c -> original.put(c.point(),c.after()));
        var piece = original.get(START).piece();
        var top = step.offset(0,2,0);
        original.put(top,original.get(top).painted("minecraft:red_wool"));
        assertEquals(new Cell("minecraft:red_wool",piece,2),original.get(top));
        assertEquals(3,height(original));
        var extra = START.offset(0,3,0);
        var blocked = step.offset(0,3,0);
        var up = resize(original,4,"minecraft:bricks",Tier.BASIC,p -> {
            assertTrue(p.equals(extra) || p.equals(blocked));
            return p.equals(blocked);
        });
        assertEquals(Set.of(blocked),up.blocked());
        assertEquals(Map.of("minecraft:bricks",1),up.costs());
        assertEquals(List.of(new Change(extra,EMPTY,new Cell("minecraft:bricks",piece,3))),
                up.requirePlan().changes());
        assertTrue(up.footprint().containsAll(original.keySet()));
        assertFalse(up.footprint().contains(hole));

        var down = resize(original,1,null,Tier.BASIC,p -> { throw new AssertionError("No new positions"); });
        assertEquals(Set.of(START,step),down.footprint());
        assertEquals(Set.of(START.offset(0,2,0),step.offset(0,1,0),top),down.removed());
        assertEquals(Map.of(WOOL,-2,"minecraft:red_wool",-1),down.costs());
        assertTrue(down.placements().isEmpty());
        assertEquals(Map.of(WOOL,2),resize(original,4,null,Tier.BASIC,p -> false).requirePlan().costs());
    }

    @Test void verticalPathSurvivesShrinkAndOldJournalCellsDefaultToLayerZero() {
        var base = line(List.of(START,START.offset(0,3,0)),Tier.BASIC);
        var original = new LinkedHashMap<Point,Cell>();
        build(base,3,WOOL,Tier.BASIC,p -> false).requirePlan().changes()
                .forEach(c -> original.put(c.point(),c.after()));
        assertEquals(3,height(original));
        var down = resize(original,1,null,Tier.BASIC,p -> true);
        assertEquals(base,down.footprint());
        assertEquals(Map.of(WOOL,-2),down.requirePlan().costs());
        var old = new Gson().fromJson("{\"block\":\"minecraft:white_wool\"}",Cell.class);
        assertEquals(new Cell(WOOL,null,0),old);
    }

    @Test void invalidHeightsMissingBasesAndMixedMembershipCannotRemoveThePiece() {
        var piece = Piece.create(Role.LINE);
        var base = new Cell(WOOL,piece);
        var point = START.offset(0,1,0);
        assertFalse(resize(Map.of(point,new Cell(WOOL,piece,1)),1,null,Tier.BASIC,p -> false).valid());
        assertFalse(resize(Map.of(START,base,point,new Cell(WOOL,Piece.create(Role.LINE))),
                2,null,Tier.BASIC,p -> false).valid());
        for (int height : List.of(0,1,5)) {
            var invalid = resize(Map.of(START,base),height,null,Tier.BASIC,p -> false);
            assertFalse(invalid.valid());
            assertTrue(invalid.costs().isEmpty());
        }
        assertTrue(resize(Map.of(START,base),2,null,Tier.BASIC,p -> false).valid());
    }
}
