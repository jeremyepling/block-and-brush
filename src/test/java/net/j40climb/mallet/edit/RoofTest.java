package net.j40climb.mallet.edit;

import java.util.*;
import net.j40climb.mallet.Tool.Tier;
import org.junit.jupiter.api.Test;
import static net.j40climb.mallet.edit.Plan.*;
import static net.j40climb.mallet.edit.Roof.Style.*;
import static org.junit.jupiter.api.Assertions.*;

class RoofTest {
    private static final Point A = new Point(-6,70,4), B = A.offset(4,12,6);
    private static final String WOOL = "minecraft:white_wool";

    @Test void defaultGableIncludesBothCornersAndEavesAtTheFirstHeight() {
        var roof = Roof.defaults(A,B,0);
        assertEquals(new Roof(GABLE,3,1,0,0),roof);
        var view = roof.preview(A,B,WOOL,Tier.BASIC,p -> false);
        assertEquals(new MalletPlanner.Settings(7,1,9,3,0,0,0),view.resolved());
        var expected = new HashSet<Point>();
        for (int x = -1; x <= 5; x++) for (int z = -1; z <= 7; z++)
            expected.add(A.offset(x,4 - Math.abs(x - 2),z));
        assertEquals(expected,view.footprint());
        assertEquals(expected,roof.cells(A,B.offset(0,-34,0)));
        assertEquals(Map.of(WOOL,63),view.requirePlan().costs());
        var turned = Roof.defaults(A,B,1).cells(A,B);
        assertEquals(63,turned.size());
        assertTrue(turned.contains(A.offset(-1,5,3)));
        assertTrue(turned.contains(A.offset(5,5,3)));
    }

    @Test void hipSlopesOnAllSidesAndLeavesAHollowRidgeAlongTheLongerAxis() {
        var cells = new Roof(HIP,2,0,0,0).cells(A,B);
        assertEquals(35,cells.size());
        int[] heights = {1,2,3,3,3,2,1};
        for (int z = 0; z <= 6; z++) {
            assertTrue(cells.contains(A.offset(0,1,z)));
            assertTrue(cells.contains(A.offset(4,1,z)));
            assertTrue(cells.contains(A.offset(2,heights[z],z)));
        }
        assertFalse(cells.contains(A.offset(2,2,3)));
    }

    @Test void oldCenterAndEdgeConesReloadAsEquivalentSquareCorners() {
        var roof = new Roof(CONE,5,0,0,0);
        var gson = new com.google.gson.Gson();
        var legacy = Map.of("first",A,"second",A.offset(-3,9,4),"roof",roof);
        var saved = gson.fromJson(gson.toJson(legacy),Roof.Footprint.class);
        assertEquals(new Roof.Footprint(A.offset(-5,0,-5),A.offset(5,0,5),roof),saved);
        assertEquals(saved,gson.fromJson(gson.toJson(saved),Roof.Footprint.class));
        var cells = roof.cells(saved.first(),saved.second());
        assertTrue(cells.contains(A.offset(0,6,0)));
        assertFalse(cells.contains(A.offset(0,5,0)));
        for (int x = -5; x <= 5; x++) for (int z = -5; z <= 5; z++) {
            int distance = (int) Math.round(Math.sqrt(x*x + z*z));
            if (distance <= 5) assertTrue(cells.contains(A.offset(x,6-distance,z)));
            else assertFalse(cells.contains(A.offset(x,1,z)));
        }
        assertTrue(roof.adjust("overhang",1,A,B).cells(saved.first(),saved.second()).contains(A.offset(-6,1,0)));
    }

    @Test void cyclingToConeFitsAllFourEavesForEvenAndOddRectanglesAndSquares() {
        for (int dx : List.of(4,5,14)) for (int dz : List.of(4,5,14)) {
            Point end = A.offset(dx,0,dz);
            var gable = Roof.defaults(A,end,0);
            var cone = gable.adjust("style",2,A,end);
            var view = cone.preview(A,end,WOOL,Tier.BASIC,p -> false);
            assertEquals(gable.preview(A,end,WOOL,Tier.BASIC,p -> false).resolved(),view.resolved());
            var cells = view.footprint();
            assertEquals(cells,cone.cells(end,A));
            assertEquals(cells,cone.adjust("rotation",1,A,end).cells(A,end));
            assertTrue(cells.contains(A.offset(dx/2,1 + cone.rise(),dz/2)));
            assertTrue(cells.contains(A.offset(dx/2,1,-1)));
            assertTrue(cells.contains(A.offset(dx/2,1,dz+1)));
            assertTrue(cells.contains(A.offset(-1,1,dz/2)));
            assertTrue(cells.contains(A.offset(dx+1,1,dz/2)));
            assertFalse(cells.contains(A.offset(-1,1,-1)));
            assertEquals(Map.of(WOOL,cells.size()),view.requirePlan().costs());
        }
    }

    @Test void shedHighSideRotatesClockwiseAndElevationMovesTheEntireShell() {
        var roof = new Roof(SHED,4,0,0,0).adjust("elevation",-2,A,B);
        var high = List.of(A.offset(2,3,0),A.offset(4,3,2),A.offset(2,3,4),A.offset(0,3,2));
        for (int i = 0; i < 4; i++) {
            var cells = roof.cells(A,A.offset(4,0,4));
            assertEquals(25,cells.size());
            assertTrue(cells.contains(high.get(i)));
            assertTrue(cells.contains(high.get((i + 2) % 4).offset(0,-4,0)));
            roof = roof.adjust("rotation",1,A,B);
        }
        assertEquals(0,roof.rotation());
    }

    @Test void flatStartsWithoutARimAndRaisesOnlyBoundaryColumns() {
        var flat = Roof.defaults(A,B,0).adjust("style",-1,A,B).adjust("overhang",-1,A,B);
        assertEquals(new Roof(FLAT,0,0,0,0),flat);
        assertEquals(35,flat.cells(A,B).size());
        var cells = flat.adjust("rise",2,A,B).cells(A,B);
        assertEquals(35 + 2 * 20,cells.size());
        assertTrue(cells.contains(A.offset(4,3,6)));
        assertTrue(cells.contains(A.offset(0,2,0)));
        assertFalse(cells.contains(A.offset(1,2,1)));
        assertEquals(new Roof(GABLE,2,0,0,0),flat.adjust("style",1,A,B));
    }

    @Test void steepGableBridgesEachVerticalJumpWithoutFillingTheInterior() {
        var cells = new Roof(GABLE,6,0,0,0).cells(A,A.offset(4,0,0));
        var expected = new HashSet<Point>();
        for (int x : List.of(0,4)) expected.add(A.offset(x,1,0));
        for (int x : List.of(1,3)) for (int y = 2; y <= 4; y++) expected.add(A.offset(x,y,0));
        for (int y = 5; y <= 7; y++) expected.add(A.offset(2,y,0));
        assertEquals(expected,cells);
    }

    @Test void rememberedDesignSurvivesSkippedBlocksWithoutChargingOrUndoingThem() {
        var roof = new Roof(HIP,2,0,0,0);
        Point occupied = A.offset(2,3,3);
        var preview = roof.preview(A,B,WOOL,Tier.BASIC,occupied::equals);
        assertEquals(Set.of(occupied),preview.blocked());
        var plan = preview.requirePlan();
        var piece = plan.changes().getFirst().after().piece();
        assertEquals(Role.ROOF,piece.role());
        assertEquals(new Roof.Footprint(A,B,roof),piece.roof());
        assertEquals(Map.of(WOOL,34),plan.costs());
        assertEquals(Map.of(WOOL,-34),plan.inverse().costs());
        for (Change undo : plan.inverse().changes()) {
            assertNotEquals(occupied,undo.point());
            assertEquals(piece,undo.before().piece());
            assertEquals(EMPTY,undo.after());
        }
    }

    @Test void oversizedFootprintsAndSteepShellsAreRejectedBeforeOccupancyChecks() {
        var flat = new Roof(FLAT,0,0,0,0);
        var cone = new Roof(CONE,1,0,0,0);
        var tall = new Roof(GABLE,MAX_HEIGHT - 1,0,0,0);
        assertTrue(flat.cells(A,new Point(Integer.MAX_VALUE,70,Integer.MIN_VALUE)).isEmpty());
        assertTrue(cone.cells(A,new Point(Integer.MIN_VALUE,0,0)).isEmpty());
        assertEquals(MAX_CELLS,flat.cells(A,A.offset(255,0,127)).size());
        for (Roof roof : List.of(flat,cone,tall)) {
            var end = roof == tall ? B : A.offset(255,0,200);
            var view = roof.preview(A,end,WOOL,Tier.BASIC,p -> fail("Read outside preview limit"));
            assertFalse(view.valid());
            assertTrue(view.costs().isEmpty());
        }
    }
}
