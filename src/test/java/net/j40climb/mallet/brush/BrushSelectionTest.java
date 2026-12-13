package net.j40climb.mallet.brush;

import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import net.j40climb.mallet.Tool;
import net.j40climb.mallet.edit.Extrusion;
import net.j40climb.mallet.edit.Plan.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BrushSelectionTest {
    private static final Point NORTH = new Point(0,0,-1);
    private static final Point START = new Point(0,0,0);
    private static final Cell WOOL = new Cell("minecraft:white_wool",null);

    @Test void connectedSurfaceStaysOnOneExposedPlaneAndOffTaggedPieces() {
        var world = new HashMap<Point,Cell>();
        for (int x=0;x<8;x++) world.put(new Point(x,0,0),WOOL);
        world.put(new Point(0,0,1),WOOL);
        world.put(new Point(1,1,0),new Cell(WOOL.block(),Piece.create(Role.ROOF)));
        var patch = BrushSelection.surface(START,NORTH,world::get,p -> p.x()!=3);
        assertEquals(3,patch.cells().size());
        assertFalse(patch.cells().containsKey(new Point(0,0,1)));
        assertFalse(patch.cells().containsKey(new Point(1,1,0)));
        assertThrows(IllegalStateException.class,
                () -> BrushSelection.surface(START,NORTH,p -> WOOL,p -> true));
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

        var surface = BrushSelection.surface(START,NORTH,world::get,p -> true);
        assertEquals(wall,surface.cells());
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
                return world.get(point);
            };
            var end = new Point(count - 1, 0, 0);
            if (count > Tool.Tier.MASTERWORK.limit) {
                assertThrows(IllegalStateException.class, () -> BrushSelection.rectangle(START, end, NORTH, read, p -> true));
                assertEquals(0, reads.get(), "An oversized rectangle should fail before reading terrain");
                assertThrows(IllegalStateException.class, () -> BrushSelection.surface(START, NORTH, read, p -> true));
                assertTrue(reads.get() <= 4 * count + 4);
                continue;
            }
            var surface = BrushSelection.surface(START, NORTH, read, p -> true);
            // A single row, its immediate perimeter, and one more read to snapshot each member.
            assertTrue(reads.get() <= 4 * count + 4, "Surface visited unrelated blocks");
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

    @Test void brushLimitsAreCheckedBeforePlanning() {
        assertThrows(IllegalArgumentException.class,
                () -> BrushSettings.defaults("paint", Collections.nCopies(6,WOOL.block()), 0));
        assertThrows(IllegalArgumentException.class,
                () -> BrushSettings.defaults("paint",List.of("minecraft:oak_slab[type=double]"),0));
        assertThrows(IllegalArgumentException.class,
                () -> BrushSettings.defaults("other",List.of(WOOL.block()),0));
    }
}
