package net.j40climb.mallet.brush;

import java.util.*;
import org.junit.jupiter.api.Test;
import static net.j40climb.mallet.edit.Plan.*;
import static org.junit.jupiter.api.Assertions.*;

class SurfacePaintTest {
    private static final Point NORTH = new Point(0,0,-1), SOUTH = new Point(0,0,1);
    private static final Cell BASE = new Cell("minecraft:stone",null);
    private static final Cell DARK = new Cell("minecraft:tuff",null);
    private static final BrushPreset LOOK = BrushPreset.sampled(
            BrushSettings.defaults("texture",List.of(BASE.block(),DARK.block()),23));

    private Map<Point,Cell> wall(int z) {
        var cells = new LinkedHashMap<Point,Cell>();
        for (int x = 0; x < 80; x++) cells.put(new Point(x,65,z),BASE);
        return cells;
    }

    @Test void sparsePaintChecksBothTheSurfaceAndTheSurvivingPaint() {
        var cells = wall(0);
        var north = BrushSelection.surface(cells,NORTH);
        var changes = new ArrayList<Change>();
        for (int x = 0; x < 4; x++) {
            var p = new Point(x,65,0);
            changes.add(new Change(p,BASE,DARK));
            cells.put(p,DARK);
        }
        var saved = SurfacePaint.capture(LOOK,north,false,changes);
        assertTrue(saved.surfaces().getFirst().positions().size() < cells.size());
        assertFalse(saved.matches(north,false));
        assertFalse(saved.matches(BrushSelection.surface(cells,SOUTH),false));
        assertFalse(saved.matches(BrushSelection.surface(cells,NORTH),true));
        cells.put(new Point(0,65,0),new Cell("minecraft:bricks",null));
        cells.remove(new Point(6,65,0));
        assertTrue(saved.matches(BrushSelection.surface(cells,NORTH),false));
        var other = new LinkedHashMap<Point,Cell>();
        cells.forEach((p,cell) -> other.put(p.offset(0,0,1),cell));
        assertFalse(saved.matches(BrushSelection.surface(other,NORTH),false));
        assertFalse(saved.matches(BrushSelection.surface(Map.of(new Point(2,65,0),DARK),NORTH),false));
    }

    @Test void addingAnotherWallOnlyPreviewsTheNewGroupUntilAnEdit() {
        var first = BrushSelection.surface(wall(0),NORTH);
        var second = BrushSelection.surface(wall(2),SOUTH);
        var both = first.plus(second);
        var reopened = new SurfacePaint.Recalled(LOOK.settings(),first.cells().keySet().iterator().next());
        assertTrue(reopened.targets(first,LOOK.settings()).isEmpty());
        assertEquals(second,reopened.targets(both,LOOK.settings()).orElseThrow());
        assertEquals(both,reopened.targets(both,LOOK.settings().withMix(List.of(BASE.block()))).orElseThrow());
    }

    @Test void eachAddedWallCanBeRevisitedOnItsOwn() {
        var a = wall(0);
        var b = wall(6);
        var selected = BrushSelection.surface(a,NORTH).plus(BrushSelection.surface(b,SOUTH));
        var changes = new ArrayList<Change>();
        for (var cells : List.of(a,b)) cells.replaceAll((p,before) -> {
            changes.add(new Change(p,before,DARK));
            return DARK;
        });
        var saved = SurfacePaint.capture(LOOK,selected,false,changes);
        assertTrue(saved.matches(BrushSelection.surface(a,NORTH),false));
        assertTrue(saved.matches(BrushSelection.surface(b,SOUTH),false));
    }
}
