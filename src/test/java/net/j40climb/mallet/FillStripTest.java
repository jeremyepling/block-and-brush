package net.j40climb.mallet;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.j40climb.mallet.BrushPackets.Step;
import net.j40climb.mallet.edit.Extrusion;
import net.j40climb.mallet.edit.Plan.Cell;
import net.j40climb.mallet.edit.Plan.Point;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import static net.j40climb.mallet.edit.Extrusion.Space.*;
import static net.minecraft.core.Direction.*;
import static org.junit.jupiter.api.Assertions.*;

class FillStripTest {
    private static final BlockPos BLOCK = new BlockPos(-6, 8, 15);
    private static final Vec3 CENTER = Vec3.atCenterOf(BLOCK);
    private static final Cell WOOL = new Cell("minecraft:white_wool", null);
    private static final Cell STONE = new Cell("minecraft:stone", null);
    private static final Point CLICK = new Point(-6, 8, 15);
    private static final Point RIGHT = new Point(-5, 8, 15);
    private static final Point NEAR = new Point(-6, 8, 14);
    private static final Point FAR = new Point(-6, 8, 16);
    private static final Map<Point, Cell> FLOOR = Map.of(CLICK, WOOL, RIGHT, STONE, NEAR, STONE, FAR, WOOL);

    @Test void nearestEdgeOnEveryFaceDeterminesTheParallelStrip() {
        for (var face : List.of(UP, DOWN)) {
            var floor = FillStrip.start(BLOCK, face, CENTER.add(0, .5, -.45), EAST, FLOOR);
            assertEquals(Direction.Axis.X, floor.along());
            assertEquals(Set.of(CLICK, RIGHT), floor.select(FLOOR, 1).keySet());
            assertEquals(Set.of(CLICK, RIGHT, FAR), floor.select(FLOOR, 2).keySet());
            assertEquals(FLOOR, floor.select(FLOOR, 3));
            assertEquals(FLOOR, floor.select(FLOOR, 0));
            var cross = FillStrip.start(BLOCK, face, CENTER.add(.45, -.5, .05), NORTH, FLOOR);
            assertEquals(Direction.Axis.Z, cross.along());
            assertEquals(Set.of(CLICK, NEAR, FAR), cross.select(FLOOR, 1).keySet());
        }
        var above = CLICK.offset(0, 1, 0);
        for (var face : List.of(EAST, WEST, NORTH, SOUTH)) {
            var side = face.getAxis() == Direction.Axis.X ? FAR : RIGHT;
            var wall = Map.of(CLICK, WOOL, above, STONE, side, WOOL);
            var top = FillStrip.start(BLOCK, face, CENTER.add(.1, .45, .1), NORTH, wall);
            var edge = FillStrip.start(BLOCK, face, CENTER.add(.45, .1, .45), NORTH, wall);
            assertEquals(Set.of(CLICK, side), top.select(wall, 1).keySet());
            assertEquals(Set.of(CLICK, above), edge.select(wall, 1).keySet());
        }
    }

    @Test void firstClickAndRowCountSurviveAddedSurfacesAndDirectionChanges() {
        var strip = FillStrip.start(BLOCK, UP, CENTER, NORTH, FLOOR);
        assertEquals(Direction.Axis.X, strip.along());
        assertEquals(3, strip.maxRows());
        var mixed = strip.adjust(UP, 0, List.of(new Step("rows", 1), FaceMotion.choose(WEST)));
        assertEquals(new FillStrip.Adjustment(WEST, 1), mixed);
        var extra = new LinkedHashMap<>(FLOOR);
        var sameRow = CLICK.offset(5, 0, 0);
        extra.put(sameRow, STONE);
        extra.put(CLICK.offset(1, 0, 7), STONE);
        var expanded = strip.expanded(extra);
        assertEquals(4, expanded.maxRows());
        assertEquals(Set.of(CLICK, RIGHT, sameRow), expanded.select(extra, mixed.rows()).keySet());
        assertEquals(3, expanded.adjust(WEST, 1, List.of(new Step("rows", 100), new Step("rows", -1))).rows());
        assertEquals(0, expanded.adjust(WEST, 1, List.of(new Step("rows", -1))).rows());
        assertThrows(IllegalArgumentException.class,
                () -> strip.adjust(UP, 0, List.of(new Step("rows", 1), new Step("height", 1))));
        assertEquals(FLOOR, strip.select(FLOOR, 0));
    }

    @Test void stripChargesOnlyItsOwnColumnsAndEachStopsIndependently() {
        var strip = FillStrip.start(BLOCK, UP, CENTER.add(0, .5, .45), NORTH, FLOOR);
        assertEquals(Set.of(CLICK, RIGHT, NEAR), strip.select(FLOOR, 2).keySet());
        var fill = Extrusion.fill(strip.select(FLOOR, 1), new Point(0, 1, 0), p -> {
            assertEquals(15, p.z(), "Read an excluded row");
            return p.y() == (p.x() == -6 ? 10 : 11) ? SOLID : AIR;
        });
        assertEquals(Set.of(new Point(-6, 10, 15), new Point(-5, 11, 15)), fill.stops());
        assertEquals(Map.of(new Point(-6, 9, 15), WOOL.block(), new Point(-5, 9, 15), STONE.block(),
                new Point(-5, 10, 15), STONE.block()), fill.preview().placements());
        assertEquals(Map.of(WOOL.block(), 1, STONE.block(), 2), fill.preview().requirePlan().costs());
    }
}
