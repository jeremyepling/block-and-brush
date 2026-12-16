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
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import static net.j40climb.mallet.ExtrudeStop.*;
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
        var mixed = strip.adjust(new FaceMotion(UP, 2), 0, OBSTACLE,
                List.of(new Step("rows", 1), FaceMotion.choose(WEST)), 384);
        assertEquals(new FillStrip.Adjustment(new FaceMotion(WEST, 2), 1, OBSTACLE), mixed);
        var extra = new LinkedHashMap<>(FLOOR);
        var sameRow = CLICK.offset(5, 0, 0);
        extra.put(sameRow, STONE);
        extra.put(CLICK.offset(1, 0, 7), STONE);
        var expanded = strip.expanded(extra);
        assertEquals(4, expanded.maxRows());
        assertEquals(Set.of(CLICK, RIGHT, sameRow), expanded.select(extra, mixed.rows()).keySet());
        assertEquals(3, expanded.adjust(mixed.motion(), 1, OBSTACLE,
                List.of(new Step("rows", 100), new Step("rows", -1)), 384).rows());
        assertEquals(0, expanded.adjust(mixed.motion(), 1, PLAYER, List.of(new Step("rows", -1)), 384).rows());
        assertEquals(FLOOR, strip.select(FLOOR, 0));
    }

    @Test void automaticStopsKeepSignedDistanceButRejectHiddenControls() {
        var strip = FillStrip.start(BLOCK, UP, CENTER, NORTH, FLOOR);
        var start = new FaceMotion(UP, 0);
        var auto = strip.adjust(start, 0, MANUAL, List.of(new Step("height", -3), new Step("stop", 2),
                new Step("rows", 1), new Step("stop", 3)), 384);
        assertEquals(new FillStrip.Adjustment(new FaceMotion(UP, -3), 1, PLAYER), auto);
        assertEquals(new FillStrip.Adjustment(new FaceMotion(UP, -2), 1, MANUAL),
                strip.adjust(auto.motion(), auto.rows(), auto.stop(),
                        List.of(new Step("stop", 1), new Step("height", 1)), 384));
        for (var stop : List.of(OBSTACLE, PLAYER))
            assertThrows(IllegalArgumentException.class, () -> strip.adjust(start, 0, stop,
                    List.of(new Step("rows", 1), new Step("height", 1)), 384));
        assertThrows(IllegalArgumentException.class,
                () -> strip.adjust(start, 0, MANUAL, List.of(new Step("stop", 4)), 384));
    }

    @Test void manualExtensionAndCarvingUseOnlyTheVisibleRow() {
        var strip = FillStrip.start(BLOCK, UP, CENTER, NORTH, FLOOR);
        var row = strip.select(FLOOR, 1);
        var up = new Point(0, 1, 0);
        var add = Extrusion.placement(row, up, 1, p -> false);
        assertEquals(Map.of(CLICK.offset(0, 1, 0), WOOL.block(), RIGHT.offset(0, 1, 0), STONE.block()),
                add.placements());
        var cut = Extrusion.placement(row, up, -3, p -> fail());
        assertEquals(Set.of(CLICK, RIGHT), cut.removed());
        assertEquals(Map.of(WOOL.block(), -1, STONE.block(), -1), cut.requirePlan().costs());
    }

    @Test void playerPlaneUsesTheNearSideOfTheBodyAndExcludesExactTouchingEdges() {
        var box = new AABB(-1.25, 10.25, 3, -.65, 12, 3.6);
        assertEquals(-2, playerPlane(EAST, box));
        assertEquals(-1, playerPlane(WEST, box));
        assertEquals(10, playerPlane(UP, box));
        assertEquals(11, playerPlane(DOWN, box));
        assertEquals(3, playerPlane(SOUTH, box));
        assertEquals(3, playerPlane(NORTH, box));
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
