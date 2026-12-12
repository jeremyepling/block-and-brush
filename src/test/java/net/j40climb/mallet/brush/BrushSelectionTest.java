package net.j40climb.mallet.brush;

import java.util.*;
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

    @Test void brushLimitsAreCheckedBeforePlanning() {
        assertThrows(IllegalArgumentException.class,
                () -> BrushSettings.defaults("paint", Collections.nCopies(6,WOOL.block()), 0));
        assertThrows(IllegalArgumentException.class,
                () -> BrushSettings.defaults("paint",List.of("minecraft:oak_slab[type=double]"),0));
        assertThrows(IllegalArgumentException.class,
                () -> BrushSettings.defaults("other",List.of(WOOL.block()),0));
    }
}
