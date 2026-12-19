package net.j40climb.mallet.edit;

import java.util.*;
import net.j40climb.mallet.Tool.Tier;
import org.junit.jupiter.api.Test;
import static net.j40climb.mallet.edit.Extrusion.*;
import static net.j40climb.mallet.edit.Plan.*;
import static org.junit.jupiter.api.Assertions.*;

class ExtrusionTest {
    private static final Point START = new Point(-9,64,12);
    private static final Cell WHITE = new Cell("minecraft:white_wool",null);
    private static final Cell RED = new Cell("minecraft:red_wool",null);

    @Test void eachFaceExtendsItsOwnEndAndCarvesBackThroughTheSelectedRun() {
        var log = new Cell("minecraft:oak_log[axis=x]",Piece.create(Role.LINE),1);
        for (Point face : List.of(new Point(1,0,0),new Point(-1,0,0),new Point(0,1,0),
                new Point(0,-1,0),new Point(0,0,1),new Point(0,0,-1))) {
            Point behind = START.offset(-face.x(),-face.y(),-face.z());
            Point front = START.offset(face.x(),face.y(),face.z());
            Point next = front.offset(face.x(),face.y(),face.z());
            Point far = next.offset(face.x(),face.y(),face.z());
            var selected = Map.of(behind,RED,START,WHITE,front,log);
            var view = preview(selected,face,2,Tier.BASIC,next::equals);
            assertEquals(Set.of(next),view.blocked());
            assertEquals(Map.of(far,log.block()),view.placements());
            assertEquals(Map.of("minecraft:oak_log",1),view.requirePlan().costs());
            Cell placed = view.requirePlan().changes().getFirst().after();
            if (face.y() == 1) assertEquals(new Cell(log.block(),log.piece(),3),placed);
            else {
                assertEquals(Role.WALL,placed.piece().role());
                assertEquals(0,placed.lineLayer());
            }
            var cut = preview(selected,face,-2,Tier.BASIC,p -> fail("Cannot carve outside the selection"));
            assertEquals(Set.of(front,START),cut.removed());
            assertEquals(Map.of("minecraft:oak_log",-1,WHITE.block(),-1),cut.costs());
            assertEquals(List.of(new Change(START,EMPTY,WHITE),new Change(front,EMPTY,log)),
                    cut.requirePlan().inverse().changes());
        }
    }

    @Test void oneWestwardDistanceAppliesToDisjointRunsAndGroupsWithoutDoubleCharging() {
        Point west = new Point(-1,0,0);
        Point nearer = START.offset(-2,0,0);
        Point other = START.offset(0,0,4);
        var selected = Map.of(START,WHITE,nearer,RED,other,WHITE);
        var view = preview(selected,west,3,Tier.BASIC,p -> false);
        assertEquals(Map.of(START.offset(-1,0,0),WHITE.block(),START.offset(-3,0,0),RED.block(),
                START.offset(-4,0,0),RED.block(),START.offset(-5,0,0),RED.block(),
                other.offset(-1,0,0),WHITE.block(),other.offset(-2,0,0),WHITE.block(),
                other.offset(-3,0,0),WHITE.block()),view.placements());
        assertEquals(Map.of(WHITE.block(),4,RED.block(),3),view.requirePlan().costs());
        assertEquals(selected.keySet(),preview(selected,west,-3,Tier.BASIC,p -> true).removed());
    }

    @Test void invalidNormalsAndHorizontalOverflowNeverReadWrappedDestinations() {
        Point edge = new Point(Integer.MIN_VALUE,64,0);
        var selected = Map.of(edge,WHITE);
        for (Point direction : List.of(new Point(-1,0,0),new Point(0,0,0),new Point(0,2,0),new Point(1,0,1)))
            assertFalse(preview(selected,direction,1,Tier.BASIC,p -> fail("Invalid destination")).valid());
        assertEquals(Set.of(edge),preview(selected,new Point(1,0,0),-2,Tier.BASIC,p -> true).removed());
    }

    @Test void topFaceFollowsDiagonalLogsButNeverClimbs() {
        Point corner = START.offset(1,0,1);
        Point raised = corner.offset(0,1,0);
        var logX = new Cell("minecraft:oak_log[axis=x]",Piece.create(Role.LINE));
        var logZ = new Cell("minecraft:oak_log[axis=z]",Piece.create(Role.CIRCLE),1);
        var expected = Map.of(START,logX,corner,logZ,START.offset(1,0,0),WHITE);
        var world = new HashMap<>(expected);
        world.put(START.offset(-1,1,0),logX);
        world.put(raised.offset(1,0,0),logZ);
        var reads = new HashSet<Point>();
        var result = surface(START,new Point(0,1,0),p -> {
            assertTrue(reads.add(p));
            return world.getOrDefault(p,EMPTY);
        },p -> !world.containsKey(p));
        assertEquals(expected,result);
        assertThrows(UnsupportedOperationException.class,result::clear);
        assertThrows(IllegalStateException.class,() -> surface(START,new Point(0,1,0),p -> EMPTY,p -> true));
    }

    @Test void surfaceCrossesMaterialsAndKeepsExactStatesButNeverBridgesHolesOrCoveredCells() {
        var up = new Point(0,1,0);
        var log = new Cell("minecraft:oak_log[axis=x]",null);
        var other = new Cell("minecraft:oak_log[axis=z]",null);
        var side = START.offset(1,0,0);
        var corner = START.offset(2,0,1);
        var end = START.offset(3,0,1);
        var covered = START.offset(4,0,1);
        var world = Map.of(START,log,side,other,corner,RED,end,WHITE,covered,RED,
                covered.offset(0,1,0),WHITE,covered.offset(1,0,0),WHITE,START.offset(-2,0,0),WHITE);
        var scanned = new HashSet<Point>();
        var result = survey(START,up,p -> {
            assertTrue(scanned.add(p));
            return world.getOrDefault(p,EMPTY);
        },p -> !world.containsKey(p));
        assertFalse(result.oversized());
        assertEquals(Map.of(START,log,side,other,corner,RED,end,WHITE),result.cells());
        var build = placement(result.cells(),up,1,p -> false);
        assertEquals(log.block(),build.placements().get(START.offset(0,1,0)));
        assertEquals(other.block(),build.placements().get(side.offset(0,1,0)));
        assertEquals(Map.of("minecraft:oak_log",2,RED.block(),1,WHITE.block(),1),build.costs());
    }

    @Test void eachFaceIncludesDiagonalsButCannotWrapOrCrossACoveredBridge() {
        for (Point face : List.of(new Point(1,0,0),new Point(-1,0,0),new Point(0,1,0),
                new Point(0,-1,0),new Point(0,0,1),new Point(0,0,-1))) {
            int x = 1 - Math.abs(face.x()), y = 1 - Math.abs(face.y()), z = 1 - Math.abs(face.z());
            Point diagonal = START.offset(x,y,z);
            Point bridge = START.offset(2*x,2*y,2*z);
            Point cover = bridge.offset(face.x(),face.y(),face.z());
            Point behind = START.offset(-face.x(),-face.y(),-face.z());
            var world = Map.of(START,WHITE,diagonal,WHITE,behind,WHITE,bridge,WHITE,cover,RED,
                    START.offset(3*x,3*y,3*z),WHITE);
            var selected = surface(START,face,p -> world.getOrDefault(p,EMPTY),p -> !world.containsKey(p));
            assertEquals(Set.of(START,diagonal),selected.keySet());
            assertEquals(Set.of(START.offset(face.x(),face.y(),face.z()),
                    diagonal.offset(face.x(),face.y(),face.z())),
                    preview(selected,face,1,Tier.BASIC,world::containsKey).placements().keySet());
        }
    }

    @Test void planeTilesKeepBreadthFirstOrderAcrossSignedBoundariesOnEveryFace() {
        var start = new Point(-30_000_000,64,29_999_936);
        for (var face : List.of(new Point(1,0,0),new Point(-1,0,0),new Point(0,1,0),
                new Point(0,-1,0),new Point(0,0,1),new Point(0,0,-1))) {
            var expected = new LinkedHashSet<Point>();
            expected.add(start);
            for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++)
                expected.add(start.offset(face.x() == 0 ? a : 0,face.x() != 0 ? a : face.z() != 0 ? b : 0,
                        face.z() == 0 ? b : 0));
            // The same bit index occurs again after 64 steps in both plane coordinates.
            for (int d = 2; d <= 130; d++)
                expected.add(start.offset(face.x() == 0 ? d : 0,face.y() == 0 ? d : 0,face.z() == 0 ? d : 0));
            var seen = new HashSet<Point>();
            var cells = surface(start,face,p -> {
                assertTrue(seen.add(p));
                return expected.contains(p) ? WHITE : EMPTY;
            },p -> true);
            assertEquals(List.copyOf(expected),List.copyOf(cells.keySet()));
        }
    }

    @Test void planeEdgesNeverReadWrappedCoordinates() {
        var edge = new Point(Integer.MIN_VALUE,0,Integer.MAX_VALUE);
        var cells = surface(edge,new Point(0,1,0),p -> p.equals(edge) ? WHITE : EMPTY,p -> {
            assertTrue(p.x() < 0 && p.z() > 0);
            return true;
        });
        assertEquals(Map.of(edge,WHITE),cells);
        assertThrows(IllegalStateException.class,() -> surface(edge,new Point(-1,0,0),
                p -> fail("Wrapped source"),p -> fail("Wrapped exposure")));
    }

    @Test void hoverReuseExpiresEvenWhenCrossingSeams() {
        Point neighbor = START.offset(1,0,1);
        var group = Map.of(START,WHITE,neighbor,WHITE);
        assertTrue(reusable(group,neighbor,9));
        assertFalse(reusable(group,neighbor,10));
        assertFalse(reusable(group,START,-1));
        assertFalse(reusable(group,START.offset(0,1,0),1));
    }

    @Test void oversizedHoverRejectsOnlyProvenMembersAndNeverSuppliesAPartialSelection() {
        Point up = new Point(0,1,0);
        Point hole = START.offset(1,0,0);
        var scanned = new HashSet<Point>();
        var result = survey(START,up,p -> {
            assertTrue(scanned.add(p));
            return p.equals(hole) ? EMPTY : (p.x() & 1) == 0 ? WHITE : RED;
        },p -> true);
        assertEquals(MAX_CELLS + 2,scanned.size());
        assertTrue(result.oversized());
        assertThrows(IllegalStateException.class,result::cells);
        assertFalse(result.reusable(hole,1));
        assertFalse(result.reusable(START.offset(0,1,0),1));
        assertFalse(result.reusable(START.offset(MAX_CELLS,0,0),1));
        assertFalse(result.reusable(START.offset(1 << 25,0,0),1));
        assertFalse(result.reusable(START.offset(0,0,-(1 << 25)),1));
        assertTrue(result.reusable(START.offset(1,0,1),9));
        assertFalse(result.reusable(START,10));
        assertThrows(IllegalStateException.class,result::cells);
        // A live scan after terrain changes must be able to select a smaller group immediately.
        assertEquals(Map.of(START,WHITE),surface(START,up,p -> p.equals(START) ? WHITE : EMPTY,p -> true));
    }

    @Test void ordinaryExtrusionPreservesTheExactCommittedPlanWithoutCreatingTemporaryWalls() {
        Point up = new Point(0,1,0);
        Point side = START.offset(1,0,0);
        Point column = START.offset(2,0,0);
        var selected = Map.of(START,WHITE,side,new Cell("minecraft:oak_log[axis=x]",Piece.create(Role.LINE),3),
                column,new Cell(RED.block(),Piece.create(Role.ROOF)));
        Point obstruction = START.offset(0,1,0);
        for (int height : List.of(-1,2)) {
            var legacy = preview(selected,up,height,Tier.BASIC,obstruction::equals);
            var view = placement(selected,up,height,obstruction::equals);
            assertEquals(legacy.requirePlan().roofsOnly(),view.requirePlan());
            assertSame(view.requirePlan(),view.requirePlan().roofsOnly());
            assertEquals(legacy.placements(),view.placements());
            assertEquals(legacy.blocked(),view.blocked());
            assertEquals(legacy.removed(),view.removed());
            assertEquals(height < 0 ? Map.of(WHITE.block(),-1,"minecraft:oak_log",-1,RED.block(),-1)
                    : Map.of(WHITE.block(),1,"minecraft:oak_log",2,RED.block(),2),view.costs());
        }
    }

    @Test void oversizedSelectionStopsExploringAtTheLimitAndCannotMutateAnExistingSelection() {
        var visited = new HashSet<Point>();
        var failure = assertThrows(IllegalStateException.class,() -> surface(START,new Point(0,1,0),p -> {
            visited.add(p);
            return WHITE;
        },p -> true));
        assertEquals(MAX_CELLS + 1,visited.size());
        assertTrue(failure.getMessage().contains(Integer.toString(MAX_CELLS)));
        var full = new HashMap<Point,Cell>();
        for (int i = 0; i < MAX_CELLS; i++) full.put(START.offset(i,0,0),WHITE);
        var selected = include(Map.of(),full,Tier.BASIC);
        assertThrows(IllegalStateException.class,() -> include(selected,Map.of(START.offset(MAX_CELLS,0,0),RED),Tier.BASIC));
        assertEquals(full,selected);
        assertEquals(full,include(selected,Map.of(START,WHITE),Tier.BASIC));
        assertThrows(IllegalStateException.class,() -> include(selected,
                Map.of(START,new Cell(WHITE.block(),Piece.create(Role.WALL))),Tier.BASIC));
        full.clear();
        assertEquals(MAX_CELLS,selected.size());
    }

    @Test void overlappingRunsAlwaysCopyNearestTopAndNeverReadOrChargeSelectedBlocks() {
        Point top = START.offset(0,1,0);
        Point gap = START.offset(0,2,0);
        Point higher = START.offset(0,3,0);
        Point blocked = START.offset(0,5,0);
        var log = new Cell("minecraft:oak_log[axis=z]",null);
        var selected = new LinkedHashMap<Point,Cell>();
        selected.put(START,WHITE);
        selected.put(top,RED);
        selected.put(higher,log);
        var queried = new HashSet<Point>();
        var view = preview(selected,3,Tier.BASIC,p -> {
            assertFalse(selected.containsKey(p));
            assertTrue(queried.add(p));
            return blocked.equals(p);
        });
        assertEquals("extrude",view.shape());
        assertEquals(3,view.resolved().height());
        assertEquals(Set.of(blocked),view.blocked());
        assertEquals(Set.of(gap,higher.offset(0,1,0),blocked,higher.offset(0,3,0)),queried);
        assertEquals(Map.of(gap,RED.block(),higher.offset(0,1,0),log.block(),
                higher.offset(0,3,0),log.block()),view.placements());
        var plan = view.requirePlan();
        assertEquals("extrude",plan.operation());
        assertEquals(Map.of(RED.block(),1,"minecraft:oak_log",2),plan.costs());
        assertEquals(Map.of(RED.block(),-1,"minecraft:oak_log",-2),plan.inverse().costs());
        assertEquals(view.placements(),preview(selected.reversed(),3,Tier.BASIC,blocked::equals).placements());
    }

    @Test void oneHistoryEntryKeepsDistinctWallsAndExistingLayeredMembership() {
        var line = Piece.create(Role.LINE);
        var circle = Piece.create(Role.CIRCLE);
        Point adjacent = START.offset(1,0,1), other = START.offset(5,0,0);
        Point lineTop = START.offset(3,2,0), ringTop = START.offset(4,2,0);
        var selected = Map.of(START,WHITE,adjacent,WHITE,other,WHITE,
                lineTop,new Cell(RED.block(),line,1),ringTop,new Cell(RED.block(),circle));
        var plan = preview(selected,2,Tier.BASIC,p -> false).requirePlan();
        var cells = new HashMap<Point,Cell>();
        plan.changes().forEach(c -> cells.put(c.point(),c.after()));
        var wall = cells.get(START.offset(0,1,0)).piece();
        assertEquals(Role.WALL,wall.role());
        assertEquals(wall,cells.get(adjacent.offset(0,2,0)).piece());
        assertNotEquals(wall,cells.get(other.offset(0,1,0)).piece());
        assertEquals(new Cell(RED.block(),line,3),cells.get(lineTop.offset(0,2,0)));
        assertEquals(new Cell(RED.block(),circle,2),cells.get(ringTop.offset(0,2,0)));
        assertEquals(Map.of(WHITE.block(),6,RED.block(),4),plan.costs());
    }

    @Test void negativeHeightCarvesOnlySelectedTopsAndRefundsActualStates() {
        Point middle = START.offset(0,1,0), top = START.offset(0,2,0), separate = START.offset(0,4,0);
        var red = new Cell(RED.block(),Piece.create(Role.LINE),1);
        var log = new Cell("minecraft:oak_log[axis=x]",null);
        var selected = Map.of(START,WHITE,middle,red,top,log,separate,WHITE);
        var one = preview(selected,-1,Tier.BASIC,p -> { throw new AssertionError("Only selected sources may be cut"); });
        assertEquals(Set.of(top,separate),one.removed());
        assertEquals(one.removed(),one.footprint());
        assertEquals(Map.of("minecraft:oak_log",-1,WHITE.block(),-1),one.costs());
        assertEquals(-1,one.resolved().height());
        assertTrue(one.placements().isEmpty());
        var two = preview(selected,-2,Tier.BASIC,p -> true);
        assertEquals(Set.of(top,middle,separate),two.removed());
        assertEquals(Map.of("minecraft:oak_log",-1,WHITE.block(),-1,RED.block(),-1),two.costs());
        for (Change c : two.requirePlan().inverse().changes()) {
            assertEquals(EMPTY,c.before());
            assertEquals(selected.get(c.point()),c.after());
        }
        assertEquals(selected.keySet(),preview(selected,-4,Tier.BASIC,p -> true).removed());
    }

    @Test void basicMalletCanRaiseAndCarveTallLinesWithoutLosingStructure() {
        var line = Piece.create(Role.LINE);
        var selected = new HashMap<Point,Cell>();
        selected.put(START,new Cell(WHITE.block(),line));
        var raised = preview(selected,320,Tier.BASIC,p -> false).requirePlan();
        for (var change : raised.changes()) selected.put(change.point(),change.after());
        assertEquals(new Cell(WHITE.block(),line,320),selected.get(START.offset(0,320,0)));
        var carved = preview(selected,-320,Tier.BASIC,p -> true).requirePlan();
        assertEquals(Map.of(WHITE.block(),-320),carved.costs());
        assertEquals(Set.copyOf(raised.inverse().changes()), Set.copyOf(carved.changes()));
    }

    @Test void unavailableAndOverLimitPreviewsCannotBeCommittedAndRetryStaysAvailable() {
        var selected = Map.of(START,WHITE);
        var idle = preview(selected,0,Tier.BASIC,p -> true);
        assertNull(idle.plan());
        assertTrue(idle.error().isEmpty());
        assertTrue(idle.costs().isEmpty());
        for (int height : List.of(-MAX_HEIGHT-1,MAX_HEIGHT+1,Integer.MIN_VALUE,Integer.MAX_VALUE))
            assertFalse(preview(selected,height,Tier.BASIC,p -> false).valid());
        var large = new HashMap<Point,Cell>();
        for (int i = 0; i < 33; i++) large.put(START.offset(i,0,0),WHITE);
        assertEquals(66,preview(large,2,Tier.BASIC,p -> false).requirePlan().changes().size());
        assertFalse(preview(large,1024,Tier.BASIC,p -> { throw new AssertionError("Over limit"); }).valid());
        assertFalse(preview(Map.of(new Point(0,Integer.MAX_VALUE,0),WHITE),1,Tier.BASIC,p -> false).valid());
        var full = preview(selected,2,Tier.BASIC,p -> true);
        assertFalse(full.valid());
        assertTrue(full.costs().isEmpty());
        var denied = preview(selected,2,Tier.BASIC,p -> {
            if (p.y() == START.y() + 1) throw new IllegalStateException("Unavailable");
            return false;
        });
        assertEquals("Unavailable",denied.error());
        assertFalse(denied.valid());
        assertEquals(Map.of(WHITE.block(),2),preview(selected,2,Tier.BASIC,p -> false).requirePlan().costs());
    }
}
