package net.j40climb.mallet.brush;

import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import net.j40climb.mallet.Tool;
import net.j40climb.mallet.edit.Extrusion;
import net.j40climb.mallet.edit.Plan.*;
import org.junit.jupiter.api.Test;
import static net.j40climb.mallet.edit.Plan.EMPTY;
import static net.j40climb.mallet.edit.Plan.MAX_CELLS;
import static org.junit.jupiter.api.Assertions.*;

class BrushSelectionTest {
    @Test void shapeFiltersKeepTheOriginalGroupsAndIgnoreOtherMaterialsInGradients() {
        var a = START.offset(0,1,0);
        var b = START.offset(0,2,0);
        var branch = new Cell("minecraft:oak_fence[east=true]",null);
        var mixed = BrushSelection.surface(Map.of(START,WOOL),NORTH)
                .plus(BrushSelection.surface(Map.of(a,branch,b,branch),NORTH));
        var filtered = mixed.filtered(BrushSettings.Shape.FENCE);
        assertEquals(Set.of(a,b),filtered.cells().keySet());
        assertEquals(filtered.cells().keySet(),filtered.normals().keySet());
        assertEquals(filtered.cells().keySet(),filtered.groups().keySet());
        assertTrue(filtered.deselect(a).isEmpty());
        assertThrows(IllegalStateException.class,() -> mixed.filtered(BrushSettings.Shape.LEAVES));
        assertEquals(3,mixed.filtered(BrushSettings.Shape.ALL).cells().size());
        var settings = BrushSettings.defaults("gradient",List.of("minecraft:oak_fence","minecraft:birch_fence"),2)
                .withShape(BrushSettings.Shape.FENCE);
        var colors = Patterns.paint(filtered.cells(),filtered.normals(),settings,p -> false);
        assertEquals(Set.of(a,b),colors.keySet());
        assertNotEquals(colors.get(a),colors.get(b));
    }

    @Test void eachAddedGroupNeedsANearbyMemberEvenAfterAnotherGroupIsAdded() {
        var a = new Point(0,0,0);
        var b = new Point(1,0,0);
        var c = new Point(10,0,0);
        var first = BrushSelection.surface(Map.of(a,WOOL,b,WOOL),NORTH);
        var both = first.plus(BrushSelection.surface(Map.of(c,WOOL),NORTH));
        assertThrows(IllegalStateException.class,() -> both.checkReach(a::equals));
        assertDoesNotThrow(() -> both.checkReach(p -> p.equals(b) || p.equals(c)));
        assertDoesNotThrow(() -> both.deselect(c).orElseThrow().checkReach(a::equals));
    }

    private static final Point NORTH = new Point(0,0,-1);
    private static final Point START = new Point(0,0,0);
    private static final Cell WOOL = new Cell("minecraft:white_wool",null);

    @Test void surfaceCrossesDiagonalsAndPieceBoundariesButStopsAtCoveredFaces() {
        var diagonal = START.offset(1,1,0);
        var end = START.offset(2,2,0);
        var expected = Map.of(START,new Cell("minecraft:oak_log[axis=x]",Piece.create(Role.WALL)),
                diagonal,new Cell("minecraft:oak_log[axis=z]",Piece.create(Role.LINE),2),
                end,new Cell("minecraft:oak_log",null));
        var world = new HashMap<>(expected);
        world.put(START.offset(0,0,1),expected.get(START));
        world.put(START.offset(1,0,0),WOOL);
        world.put(end.offset(1,0,0),expected.get(end));
        world.put(end.offset(1,0,-1),WOOL);
        world.put(end.offset(2,0,0),expected.get(end));
        var found = Extrusion.surface(START,NORTH,p -> world.getOrDefault(p,EMPTY),p -> !world.containsKey(p));
        var patch = BrushSelection.surface(found,NORTH);
        assertEquals(expected,patch.cells());
        assertEquals(Set.of(NORTH),new HashSet<>(patch.normals().values()));
        assertTrue(patch.deselect(diagonal).isEmpty());
        world.put(diagonal,new Cell(expected.get(diagonal).block(),null));
        assertThrows(IllegalStateException.class,() -> patch.check(world::get));
    }

    @Test void connectedSurfaceSpansAnExtrudedOutlineAndKeepsItsLayers() {
        var outline = Piece.create(Role.LINE);
        var wall = new HashMap<Point,Cell>();
        for (int x = 0; x < 3; x++) wall.put(START.offset(x,0,0),new Cell(WOOL.block(),outline));
        var extrusion = Extrusion.preview(wall,2,Tool.Tier.BASIC,wall::containsKey);
        extrusion.plan().changes().forEach(change -> wall.put(change.point(),change.after()));
        assertEquals(9,wall.size());
        assertEquals(2,wall.get(START.offset(0,2,0)).lineLayer());

        var world = new HashMap<>(wall);
        world.put(START.offset(3,0,0),new Cell(WOOL.block(),Piece.create(Role.LINE)));
        world.put(START.offset(3,1,0),new Cell("minecraft:red_wool",outline,1));

        var surface = BrushSelection.surface(Extrusion.surface(START,NORTH,
                p -> world.getOrDefault(p,EMPTY),p -> true),NORTH);
        var expected = new HashMap<>(wall);
        expected.put(START.offset(3,0,0),world.get(START.offset(3,0,0)));
        assertEquals(expected,surface.cells());
        assertDoesNotThrow(() -> surface.check(world::get));
    }

    @Test void rectanglePicksAcrossAHoleAndAddDoesNotDoubleBill() {
        var world = new HashMap<Point,Cell>();
        var end = new Point(2,2,0);
        world.put(START,WOOL);
        world.put(end,WOOL);
        world.put(new Point(2,1,0),new Cell("minecraft:bricks",null));
        var rectangle = BrushSelection.rectangle(START,end,NORTH,world::get,p -> true);
        assertEquals(Set.of(START,end),rectangle.cells().keySet());
        var all = rectangle.plus(BrushSelection.of(List.of(end),new Point(0,0,1),world::get,"Other"));
        assertEquals(2,all.cells().size());
        assertEquals(NORTH,all.normals().get(end));
        world.put(START,new Cell(WOOL.block(),Piece.create(Role.WALL)));
        assertThrows(IllegalStateException.class,() -> all.check(world::get));
        assertThrows(IllegalStateException.class,
                () -> BrushSelection.rectangle(START,end.offset(0,0,1),NORTH,world::get,p -> true));
    }

    @Test void deselectUsesTheOriginalStrokeAndPreservesOtherNormalsAndSnapshots() {
        var end = START.offset(1,1,0);
        var rectangle = BrushSelection.rectangle(START,end,NORTH,p -> WOOL,p -> true);
        var cap = end.offset(0,1,0);
        var up = new Point(0,1,0);
        var single = BrushSelection.of(List.of(cap),up,p -> WOOL,"Single");
        var both = rectangle.plus(single);
        assertEquals(single,both.deselect(end).orElseThrow());
        assertEquals(rectangle,both.deselect(cap).orElseThrow());
        assertTrue(single.deselect(cap).isEmpty());
        assertEquals(5,both.cells().size());
    }

    @Test void capOfWallUsesViewerSideAndRoofUsesTopEvenWhenClickedFromSide() {
        var up = new Point(0,1,0);
        var row = List.of(START,START.offset(1,0,0));
        assertEquals(NORTH,BrushSelection.pieceNormal(Role.WALL,row,up,NORTH));
        assertEquals(up,BrushSelection.pieceNormal(Role.ROOF,row,NORTH,NORTH));
    }

    @Test void aRemovedOrUnsupportedFirstCornerCannotBecomeAnAirSelection() {
        for (Cell changed : Arrays.asList(null,net.j40climb.mallet.edit.Plan.EMPTY)) {
            assertThrows(IllegalStateException.class, () -> BrushSelection.rectangle(
                    START,START.offset(0,1,0),NORTH,p -> changed,p -> true));
        }
    }

    @Test void surfaceAndRectangleAgreeAtTierBoundariesWithoutScanningOtherWalls() {
        var stock = Set.of("minecraft:red_wool", "minecraft:red_terracotta", "minecraft:orange_wool");
        for (var tier : Tool.Tier.values()) for (int count : List.of(tier.limit, tier.limit + 1)) {
            var world = new HashMap<Point,Cell>();
            var row = new HashMap<Point,Cell>();
            for (int x = 0; x < count; x++) row.put(new Point(x, 0, 0), WOOL);
            world.putAll(row);
            for (int i = 1; i <= 5000; i++)
                world.put(new Point(0, 0, i), new Cell(WOOL.block(), Piece.create(Role.WALL)));
            var reads = new AtomicInteger();
            java.util.function.Function<Point, Cell> read = point -> {
                reads.incrementAndGet();
                return world.getOrDefault(point,EMPTY);
            };
            var end = new Point(count - 1, 0, 0);
            var surface = BrushSelection.surface(Extrusion.surface(START,NORTH,read,p -> true),NORTH);
            // The row and its eight-neighbor perimeter, each read once.
            assertEquals(3 * (count + 2),reads.get());
            reads.set(0);
            var rectangle = BrushSelection.rectangle(end, START, NORTH, read, p -> true);
            assertTrue(reads.get() <= 2 * count + 1);
            assertEquals(row, surface.cells());
            assertEquals(row, rectangle.cells());
            var mix = Pigments.mix("minecraft:red_wool", stock, count);
            assertTrue(stock.containsAll(mix) && mix.size() >= 2);
            var style = BrushSettings.defaults("texture", mix, 4183L);
            var stroke = Patterns.paint(surface.cells(), surface.normals(), style, p -> false);
            assertEquals(stroke, Patterns.paint(rectangle.cells(), rectangle.normals(), style, p -> false));
            assertEquals(row.keySet(), stroke.keySet());
            var painted = new HashSet<>(stroke.values());
            assertTrue(painted.remove(WOOL.block()), "The sparse mask must retain untouched cells");
            assertFalse(painted.isEmpty(), "Expected some texture on the white row");
            assertTrue(stock.containsAll(painted));
            // The payment limit counts changes. Flat red must replace every white cell.
            var flat = BrushSettings.defaults("paint", mix, 4183L);
            var full = Patterns.paint(surface.cells(), surface.normals(), flat, p -> false);
            assertEquals(row.keySet(), full.keySet());
            assertEquals(Set.of("minecraft:red_wool"), new HashSet<>(full.values()));
            if (count == tier.limit) assertDoesNotThrow(() -> tier.check(full.size()));
            else assertThrows(IllegalStateException.class, () -> tier.check(full.size()));
        }
    }

    @Test void fullSurfaceCanBeLockedButAnOversizedUnionOrRectangleIsRefused() {
        var found = Extrusion.surface(START,NORTH,
                p -> p.y() == 0 && p.x() >= 0 && p.x() < MAX_CELLS ? WOOL : EMPTY,p -> true);
        var full = BrushSelection.surface(found,NORTH);
        assertEquals(MAX_CELLS,full.cells().size());
        var end = START.offset(MAX_CELLS,0,0);
        var extra = BrushSelection.of(List.of(end),NORTH,p -> WOOL,"Single");
        assertThrows(IllegalStateException.class,() -> full.plus(extra));
        assertEquals(found,full.cells());
        assertThrows(IllegalStateException.class,() -> BrushSelection.rectangle(START,end,NORTH,
                p -> fail("Oversized rectangle must fail before reading terrain"),p -> true));
    }

    @Test void brushLimitsAreCheckedBeforePlanning() {
        assertThrows(IllegalArgumentException.class,
                () -> BrushSettings.defaults("paint", Collections.nCopies(6,WOOL.block()), 0));
        assertThrows(IllegalArgumentException.class,
                () -> BrushSettings.defaults("paint",List.of("minecraft:oak_slab[type=double]"),0));
        assertThrows(IllegalArgumentException.class,
                () -> BrushSettings.defaults("other",List.of(WOOL.block()),0));
    }
}
