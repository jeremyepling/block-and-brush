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
        assertEquals(Set.of(BrushSettings.Shape.FULL,BrushSettings.Shape.FENCE),mixed.shapes());
        assertSame(settings,settings.forTargets(mixed.shapes()));
        assertEquals(BrushSettings.Shape.ALL,settings.forTargets(filtered.shapes()).shape());
        assertEquals(BrushSettings.Shape.ALL,settings.withShape(BrushSettings.Shape.WALL).forTargets(mixed.shapes()).shape());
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

    @Test void reverseBoxIncludesHiddenBlocksSkipsAirAndSamplesTheFirstClick() {
        var first = START.offset(2,2,2);
        var hidden = START.offset(1,1,1);
        var log = new Cell("minecraft:oak_log[axis=y]",null);
        var world = new HashMap<Point,Cell>();
        for (int x=0; x<3; x++) for (int y=0; y<3; y++) for (int z=0; z<3; z++)
            world.put(new Point(x,y,z),WOOL);
        world.put(first,log);
        world.remove(START.offset(1,2,2));
        var expected = Map.copyOf(world);
        world.put(first.offset(1,0,0),WOOL);
        var corner = new BrushSelection.Corner(1,first,log,NORTH);
        var selected = corner.finish(START,p -> world.getOrDefault(p,EMPTY));
        assertEquals(expected,selected.cells());
        assertEquals(first,selected.cells().keySet().iterator().next());
        assertEquals(Set.of(NORTH),new HashSet<>(selected.normals().values()));
        assertTrue(selected.deselect(hidden).isEmpty());
        world.put(hidden,log);
        assertThrows(IllegalStateException.class,() -> selected.check(world::get));
    }

    @Test void overlappingBoxesCanEndOnAnEarlierGroupAndStillBeRemovedIndependently() {
        var shared = START.offset(1,0,0);
        var end = START.offset(2,0,0);
        var up = new Point(0,1,0);
        var first = new BrushSelection.Corner(1,START,WOOL,NORTH).finish(shared,p -> WOOL);
        var second = new BrushSelection.Corner(3,end,WOOL,up).finish(shared,p -> WOOL);
        var both = first.plus(second);
        assertEquals("Box",first.label(true));
        assertEquals("Boxes",both.label(true));
        assertEquals(Map.of(START,NORTH,shared,NORTH,end,up),both.normals());
        assertEquals(first,both.deselect(end).orElseThrow());
        assertEquals(Map.of(end,WOOL),both.deselect(shared).orElseThrow().cells());
    }

    @Test void changedFirstCornerIsRejectedBeforeItCanJoinTheStroke() {
        var start = new BrushSelection.Corner(1,START,WOOL,NORTH);
        var end = START.offset(0,0,1);
        assertThrows(IllegalStateException.class,() -> start.finish(end,p -> p.equals(START) ? EMPTY : WOOL));
        assertThrows(IllegalStateException.class,() -> start.finish(end,p -> new Cell(WOOL.block(),Piece.create(Role.LINE))));
        assertEquals(Map.of(START,WOOL),start.finish(START,p -> WOOL).cells());
    }

    @Test void surfaceCrossesDiagonalsAndPieceBoundariesButStopsAtCoveredFaces() {
        var diagonal = START.offset(1,1,0);
        var end = START.offset(2,2,0);
        var expected = Map.of(START,new Cell("minecraft:oak_log[axis=x]",Piece.create(Role.WALL)),
                diagonal,new Cell("minecraft:oak_log[axis=z]",Piece.create(Role.LINE),2),
                end,new Cell("minecraft:oak_log",null),START.offset(1,0,0),WOOL);
        var world = new HashMap<>(expected);
        world.put(START.offset(0,0,1),expected.get(START));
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
        assertEquals(world,surface.cells());
        assertDoesNotThrow(() -> surface.check(world::get));
    }

    @Test void addingAnotherFaceKeepsEachBlockInItsFirstGroupAndNeverBillsTwice() {
        var edge = START.offset(1,1,0);
        var top = edge.offset(0,0,1);
        var up = new Point(0,1,0);
        var world = Map.of(START,WOOL,edge,WOOL,top,WOOL);
        var wall = BrushSelection.surface(Extrusion.surface(START,NORTH,p -> world.getOrDefault(p,EMPTY),p -> true),NORTH);
        var both = wall.plus(BrushSelection.surface(Extrusion.surface(top,up,p -> world.getOrDefault(p,EMPTY),p -> true),up));
        assertEquals(Set.of(START,edge,top),both.cells().keySet());
        assertEquals(NORTH,both.normals().get(edge));
        assertEquals(wall,both.deselect(top).orElseThrow());
        var remaining = both.deselect(edge).orElseThrow();
        assertEquals(Map.of(top,WOOL),remaining.cells());
        assertEquals(Map.of(top,up),remaining.normals());
        assertTrue(remaining.deselect(top).isEmpty());
    }

    @Test void materialChangesJoinOneSurfaceAndAirGapsRequireAnotherClick() {
        var end = START.offset(2,0,0);
        var middle = START.offset(1,0,0);
        var world = new HashMap<>(Map.of(START,WOOL,middle,new Cell("minecraft:bricks",null),end,WOOL));
        java.util.function.Function<Point,BrushSelection> click = hit -> BrushSelection.surface(
                Extrusion.surface(hit,NORTH,p -> world.getOrDefault(p,EMPTY),p -> true),NORTH);
        assertEquals(world,click.apply(START).cells());
        world.remove(middle);
        var first = click.apply(START);
        assertEquals(Set.of(START),first.cells().keySet());
        var both = first.plus(click.apply(end));
        assertEquals(Set.of(START,end),both.cells().keySet());
        assertEquals(first,both.deselect(end).orElseThrow());
        assertThrows(IllegalStateException.class,() -> both.check(p -> p.equals(START) ? EMPTY : WOOL));
    }

    @Test void connectedSelectionRespectsTierBoundariesWithoutScanningOtherWalls() {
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
            var surface = BrushSelection.surface(Extrusion.surface(START,NORTH,read,p -> true),NORTH);
            // The row and its eight-neighbor perimeter, each read once.
            assertEquals(3 * (count + 2),reads.get());
            assertEquals(row, surface.cells());
            var mix = Pigments.mix("minecraft:red_wool", stock, count);
            assertTrue(stock.containsAll(mix) && mix.size() >= 2);
            var style = new BrushSettings("texture","patches",mix,false,45,3,4,4183L,0,7,
                    false,"","","",BrushSettings.Shape.ALL,BrushSettings.Tuning.DEFAULT);
            var stroke = Patterns.paint(surface.cells(), surface.normals(), style, p -> false);
            assertEquals(row.keySet(), stroke.keySet());
            var painted = new HashSet<>(stroke.values());
            assertFalse(painted.contains(WOOL.block()), "Legacy coverage must not leave gaps in the row");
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

    @Test void fullSurfaceCanBeLockedButAnOversizedUnionIsRefused() {
        var found = Extrusion.surface(START,NORTH,
                p -> p.y() == 0 && p.x() >= 0 && p.x() < MAX_CELLS ? WOOL : EMPTY,p -> true);
        var full = BrushSelection.surface(found,NORTH);
        assertEquals(MAX_CELLS,full.cells().size());
        var end = START.offset(MAX_CELLS,0,0);
        var extra = BrushSelection.surface(Map.of(end,WOOL),NORTH);
        assertThrows(IllegalStateException.class,() -> full.plus(extra));
        assertEquals(found,full.cells());
    }

    @Test void brushLimitsAreCheckedBeforePlanning() {
        assertThrows(IllegalArgumentException.class,
                () -> BrushSettings.defaults("paint", Collections.nCopies(BrushSettings.MAX_MIX + 1,WOOL.block()), 0));
        assertThrows(IllegalArgumentException.class,
                () -> BrushSettings.defaults("paint",List.of("minecraft:oak_slab[type=double]"),0));
        assertThrows(IllegalArgumentException.class,
                () -> BrushSettings.defaults("other",List.of(WOOL.block()),0));
    }
}
