package net.j40climb.mallet.edit;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import org.junit.jupiter.api.Test;


import static net.j40climb.mallet.edit.Plan.*;
import static org.junit.jupiter.api.Assertions.*;

class MoveBoxTest {
    private static MalletPlanner.Preview moveBox(Point first, Point second, Point offset,
            Function<Point,Cell> read, Function<Piece,Set<Point>> members) {
        return MalletPlanner.moveBox(first,second,offset,read,members).preview();
    }

    private static final Point ORIGIN = new Point(2, 64, -8);
    private static final Point EAST = new Point(1, 0, 0);
    private static final Cell LOG = new Cell("minecraft:oak_log[axis=z]", null);
    private static final Cell RED = new Cell("minecraft:red_wool", null);
    private static final Cell WHITE = new Cell("minecraft:white_wool", null);

    private final Map<Point, Cell> world = new HashMap<>();

    @Test
    void overlappingMoveInEveryDirectionIgnoresAirAndReplaysWithoutMaterials() {
        for (var direction : List.of(EAST, new Point(-1, 0, 0), new Point(0, 1, 0),
                new Point(0, -1, 0), new Point(0, 0, 1), new Point(0, 0, -1))) {
            var overlap = along(direction, 1);
            var leading = along(direction, 2);
            var end = along(direction, 3);
            var control = along(direction, 4);
            var before = Map.of(ORIGIN, LOG, overlap, RED, control, WHITE);
            world.clear();
            world.putAll(before);

            var view = moveBox(ORIGIN, end, direction, this::read, this::members);
            assertTrue(view.valid(), () -> direction + ": " + view.error());
            assertTrue(view.blocked().isEmpty());
            assertTrue(view.costs().isEmpty());
            var plan = view.requirePlan();
            assertEquals(3, plan.changes().size());
            assertTrue(plan.costs().isEmpty());
            apply(plan);
            assertEquals(Map.of(overlap, LOG, leading, RED, control, WHITE), world, direction.toString());
            assertTrue(plan.inverse().costs().isEmpty());
            apply(plan.inverse());
            assertEquals(before, world, direction.toString());
        }
    }

    @Test
    void accumulatedOffsetsMoveTogetherAcrossMultipleAxes() {
        var second = ORIGIN.offset(1, 0, 1);
        world.putAll(Map.of(ORIGIN, LOG, second, RED));

        var plan = moveBox(ORIGIN, second, new Point(1, 1, -2), this::read, this::members).requirePlan();
        apply(plan);
        assertEquals(Map.of(ORIGIN.offset(1, 1, -2), LOG, second.offset(1, 1, -2), RED), world);
    }

    @Test
    void occupiedDestinationsAreRefundedAndRestoredAlongsideClearOnes() {
        var second = ORIGIN.offset(0,0,1);
        var occupied = ORIGIN.offset(1,0,0);
        var clear = second.offset(1,0,0);
        var before = Map.of(ORIGIN,LOG,second,RED,occupied,WHITE);
        world.putAll(before);
        var box = MalletPlanner.moveBox(ORIGIN,second,EAST,this::read,this::members);
        assertEquals(Set.of(occupied),box.replacements());
        assertEquals(Set.of(ORIGIN,second),box.sources().keySet());
        assertTrue(box.preview().blocked().isEmpty());
        assertEquals(Map.of(WHITE.block(),-1),box.preview().costs());
        assertEquals(before,world);
        var plan = box.preview().requirePlan();
        apply(plan);
        assertEquals(Map.of(occupied,LOG,clear,RED),world);
        apply(plan.inverse());
        assertEquals(before,world);
    }

    @Test void onlyTheExternalEndOfAnOverlappingRowIsRefunded() {
        var second = ORIGIN.offset(1,0,0);
        var occupied = ORIGIN.offset(2,0,0);
        var before = Map.of(ORIGIN,RED,second,LOG,occupied,WHITE);
        world.putAll(before);
        var box = MalletPlanner.moveBox(ORIGIN,second,EAST,this::read,this::members);
        assertEquals(Set.of(occupied),box.replacements());
        var plan = box.preview().requirePlan();
        assertEquals(Map.of(WHITE.block(),-1),plan.costs());
        apply(plan);
        assertEquals(Map.of(second,RED,occupied,LOG),world);
        apply(plan.inverse());
        assertEquals(before,world);
    }

    @Test
    void unsupportedAndUnloadedSourceAndDestinationCellsBlockTheWholeMove() {
        var second = ORIGIN.offset(0, 0, 1);
        var destination = second.offset(1, 0, 0);
        var before = Map.of(ORIGIN, LOG, second, RED);
        world.putAll(before);

        for (var unavailable : List.of(second, destination)) {
            for (var error : List.of("Unsupported block state", "Outside loaded world")) {
                Function<Point, Cell> read = point -> {
                    if (point.equals(unavailable)) throw new IllegalStateException(error);
                    return read(point);
                };
                var view = moveBox(ORIGIN, second, EAST, read, this::members);
                assertBlocked(view, unavailable);
                assertEquals(error, view.error());
                assertEquals(before, world);
            }
        }
        var recovered = moveBox(ORIGIN, second, EAST, this::read, this::members).requirePlan();
        apply(recovered);
        assertEquals(Map.of(ORIGIN.offset(1, 0, 0), LOG, destination, RED), world);
    }

    @Test
    void zeroOffsetShowsTheOccupiedSelectionWithoutOfferingAMove() {
        world.put(ORIGIN, LOG);
        var view = moveBox(ORIGIN, ORIGIN.offset(1, 0, 0), new Point(0, 0, 0), this::read, this::members);
        assertEquals(Set.of(ORIGIN), view.footprint());
        assertTrue(view.blocked().isEmpty());
        assertTrue(view.removed().isEmpty());
        assertTrue(view.placements().isEmpty());
        assertTrue(view.costs().isEmpty());
        assertThrows(IllegalStateException.class, view::requirePlan);
    }

    @Test
    void overlappingIdenticalBlocksCarryTheirPieceAndLayerAndReplayExactly() {
        var firstPiece = Piece.create(Role.LINE);
        var secondPiece = Piece.create(Role.LINE);
        var first = new Cell(WHITE.block(), firstPiece, 0);
        var middle = new Cell(WHITE.block(), firstPiece, 1);
        var last = new Cell(WHITE.block(), secondPiece, 1);
        var second = ORIGIN.offset(1, 0, 0);
        var third = ORIGIN.offset(2, 0, 0);
        var fourth = ORIGIN.offset(3, 0, 0);
        var before = Map.of(ORIGIN, first, second, middle, third, last);
        world.putAll(before);

        var plan = moveBox(ORIGIN, third, EAST, this::read, this::members).requirePlan();
        assertTrue(plan.costs().isEmpty());
        assertEquals(4, plan.changes().size());
        apply(plan);
        assertEquals(Map.of(second, first, third, middle, fourth, last), world);
        apply(plan.inverse());
        assertEquals(before, world);
    }

    @Test
    void movingWholeRoofTranslatesSavedCornersAndKeepsItsIdentityAndSettings() {
        var roof = new Roof(Roof.Style.FLAT, 0, 0, 1, 2);
        var secondCorner = ORIGIN.offset(1, 0, 1);
        var piece = Piece.roof(new Roof.Footprint(ORIGIN, secondCorner, roof));
        var originalCell = new Cell(WHITE.block(), piece);
        var start = ORIGIN.offset(0, 3, 0);
        var end = start.offset(1, 0, 1);
        var before = Map.of(start, originalCell, start.offset(1, 0, 0), originalCell,
                start.offset(0, 0, 1), originalCell, end, originalCell);
        world.putAll(before);

        var plan = moveBox(start, end, EAST, this::read, this::members).requirePlan().roofsOnly();
        apply(plan);
        var movedFootprint = new Roof.Footprint(ORIGIN.offset(1, 0, 0), secondCorner.offset(1, 0, 0), roof);
        var movedCell = new Cell(WHITE.block(), new Piece(piece.id(), Role.ROOF, movedFootprint));
        assertEquals(Map.of(start.offset(1, 0, 0), movedCell, start.offset(2, 0, 0), movedCell,
                start.offset(1, 0, 1), movedCell, end.offset(1, 0, 0), movedCell), world);
        assertTrue(plan.costs().isEmpty());
        apply(plan.inverse());
        assertEquals(before, world);
    }

    @Test
    void quarterTurnSwapsDimensionsAndOverlappingMoveRefundsOnlyExternalBlock() {
        Point second = ORIGIN.offset(2,0,1);
        Point east = ORIGIN.offset(1,0,0);
        Point south = ORIGIN.offset(0,0,2);
        var before = Map.of(ORIGIN,LOG,east,RED,second,WHITE,south,RED);
        world.putAll(before);
        var box = MalletPlanner.moveBox(second,ORIGIN,new Point(0,0,0),this::read,this::members,
                new BoxTransform(1,0),state -> state.replace("axis=z","axis=x"));
        assertEquals(new MalletPlanner.Settings(2,1,3,0,0,0,0),box.preview().resolved());
        assertEquals(Set.of(south),box.replacements());
        assertEquals(Map.of(RED.block(),-1),box.preview().costs());
        Plan plan = box.preview().requirePlan();
        apply(plan);
        assertEquals(Map.of(east,new Cell("minecraft:oak_log[axis=x]",null),east.offset(0,0,1),RED,south,WHITE),world);
        apply(plan.inverse());
        assertEquals(before,world);
    }

    @Test
    void pasteMirrorsAfterRotationAndDoesNotReadOriginalOrClearAirGaps() {
        var end = ORIGIN.offset(2,0,1);
        var snapshot = Map.of(ORIGIN,LOG,end,WHITE);
        var start = ORIGIN.offset(10,1,0);
        var gap = start.offset(0,0,1);
        var last = start.offset(1,0,2);
        var before = Map.of(ORIGIN,RED,gap,RED,last,RED);
        world.putAll(before);
        var box = MalletPlanner.pasteBox(ORIGIN,end,snapshot,new Point(10,1,0),p -> {
            assertTrue(p.equals(start) || p.equals(last));
            return read(p);
        },new BoxTransform(1,1),state -> state.replace("axis=z","axis=x"));
        assertTrue(box.sources().isEmpty());
        assertEquals(Set.of(last),box.replacements());
        Plan plan = box.preview().requirePlan();
        assertEquals(Map.of("minecraft:oak_log",1,WHITE.block(),1,RED.block(),-1),plan.costs());
        apply(plan);
        assertEquals(Map.of(ORIGIN,RED,gap,RED,start,new Cell("minecraft:oak_log[axis=x]",null),last,WHITE),world);
        apply(plan.inverse());
        assertEquals(before,world);
    }

    @Test
    void shedFacingAndCornersFollowEveryTransformWithIndependentIdentitiesForCopies() {
        var end = ORIGIN.offset(2,0,3);
        var roof = new Roof(Roof.Style.SHED,2,0,0,0);
        var piece = Piece.roof(new Roof.Footprint(ORIGIN,end,roof));
        var start = ORIGIN.offset(0,1,0);
        var top = end.offset(0,3,0);
        roof.cells(ORIGIN,end).forEach(p -> world.put(p,new Cell(WHITE.block(),piece)));
        var before = Map.copyOf(world);
        var ids = new HashSet<>(Set.of(piece.id()));
        for (int turns = 0; turns < 4; turns++) {
            for (int flip = 0; flip < 3; flip++) {
                var transform = new BoxTransform(turns,flip);
                var offset = new Point(1,0,0);
                var move = MalletPlanner.moveBox(start,top,offset,this::read,this::members,transform,s -> s);
                apply(move.preview().requirePlan());
                var moved = world.values().iterator().next().piece();
                assertEquals(piece.id(),moved.id());
                var footprint = moved.roof();
                assertEquals(footprint.roof().cells(footprint.first(),footprint.second()),members(moved));
                assertEquals(world.keySet(),members(moved));
                apply(move.preview().requirePlan().inverse());
                assertEquals(before,world);
                var paste = MalletPlanner.pasteBox(start,top,before,offset,p -> EMPTY,transform,s -> s);
                var copy = paste.preview().requirePlan().changes().getFirst().after().piece();
                assertTrue(ids.add(copy.id()));
                assertEquals(footprint,copy.roof());
                assertEquals(Map.of(WHITE.block(),before.size()),paste.preview().costs());
            }
        }
    }

    @Test
    void upsideDownShedIsOrdinaryAndUndoRestoresTheOriginalPiece() {
        var end = ORIGIN.offset(1,0,1);
        var roof = new Roof(Roof.Style.SHED,1,0,0,0);
        var piece = Piece.roof(new Roof.Footprint(ORIGIN,end,roof));
        roof.cells(ORIGIN,end).forEach(p -> world.put(p,new Cell(WHITE.block(),piece)));
        var before = Map.copyOf(world);
        var start = ORIGIN.offset(0,1,0);
        var top = end.offset(0,2,0);
        var transform = new BoxTransform(0,3);
        var move = MalletPlanner.moveBox(top,start,new Point(0,0,0),this::read,this::members,transform,s -> s);
        var plan = move.preview().requirePlan().roofsOnly();
        assertTrue(plan.costs().isEmpty());
        apply(plan);
        assertEquals(Map.of(start,WHITE,start.offset(1,0,0),WHITE,top,WHITE,top.offset(-1,0,0),WHITE),world);
        apply(plan.inverse());
        assertEquals(before,world);

        var copy = MalletPlanner.pasteBox(start,top,before,EAST,p -> EMPTY,new BoxTransform(1,3),s -> s);
        assertEquals(Set.of(start.offset(2,0,0),start.offset(2,0,1),start.offset(1,1,0),top),copy.preview().footprint());
        assertTrue(copy.preview().requirePlan().changes().stream().allMatch(c -> c.after().equals(WHITE)));
    }

    @Test
    void impossibleInversionBlocksTheWholeOperation() {
        var top = ORIGIN.offset(0,1,0);
        var before = Map.of(ORIGIN,WHITE,top,RED);
        world.putAll(before);
        var move = MalletPlanner.moveBox(ORIGIN,top,EAST,this::read,this::members,new BoxTransform(0,3),s -> {
            if (s.equals(RED.block())) throw new IllegalStateException("Cannot invert");
            return s;
        });
        assertBlocked(move.preview(),ORIGIN.offset(1,0,0));
        assertEquals(before,world);
    }

    private static Point along(Point direction, int distance) {
        return ORIGIN.offset(direction.x() * distance, direction.y() * distance, direction.z() * distance);
    }

    private static void assertBlocked(MalletPlanner.Preview view, Point blocked) {
        assertEquals(Set.of(blocked), view.blocked());
        assertFalse(view.valid());
        assertThrows(IllegalStateException.class, view::requirePlan);
    }

    private Cell read(Point point) {
        return world.getOrDefault(point, EMPTY);
    }

    private Set<Point> members(Piece piece) {
        var result = new HashSet<Point>();
        world.forEach((point, cell) -> {
            if (piece.equals(cell.piece())) result.add(point);
        });
        return result;
    }

    private void apply(Plan plan) {
        for (var change : plan.changes()) {
            assertEquals(change.before(), read(change.point()), change.point().toString());
            if (change.after().equals(EMPTY)) world.remove(change.point());
            else world.put(change.point(), change.after());
        }
    }
}
