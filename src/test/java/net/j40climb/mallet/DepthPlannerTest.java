package net.j40climb.mallet;

import java.util.*;
import net.j40climb.mallet.edit.Planner;
import net.j40climb.mallet.edit.Plan.Point;
import org.junit.jupiter.api.Test;
import static net.j40climb.mallet.edit.Plan.EMPTY;
import static org.junit.jupiter.api.Assertions.*;

class DepthPlannerTest {
    @Test
    void matchUsesTheExactFamilyBeforeTryingNearbyShades() {
        assertEquals("minecraft:oak_planks",
                DepthPlanner.full("minecraft:oak_stairs[facing=north,half=top,shape=straight,waterlogged=false]"));
        assertEquals("minecraft:deepslate_tiles", DepthPlanner.full("minecraft:deepslate_tile_slab"));
        assertEquals("minecraft:stone_bricks", DepthPlanner.full("minecraft:stone_brick_wall"));
        assertEquals("minecraft:quartz_block", DepthPlanner.full("minecraft:quartz_slab"));
        assertEquals("minecraft:smooth_quartz", DepthPlanner.full("minecraft:smooth_quartz_slab"));
        assertEquals("minecraft:stone", DepthPlanner.full("minecraft:stone"));
        var shapes = List.of("minecraft:stone_stairs", "minecraft:quartz_stairs", "minecraft:stone_brick_stairs");
        assertEquals("minecraft:stone_brick_stairs", DepthPlanner.match("minecraft:stone_bricks", shapes, true));
        assertNull(DepthPlanner.match("minecraft:white_wool", shapes, false));
        assertEquals("minecraft:quartz_stairs", DepthPlanner.match("minecraft:white_wool", shapes, true));
        assertNull(DepthPlanner.match("minecraft:red_concrete", shapes, true));
    }

    @Test
    void cornersStayWholeAndBothRoofSlopesFaceTheRidge() {
        Point origin = new Point(-5, 27, -17);
        for (Point axis : List.of(new Point(1,0,0), new Point(0,0,-1))) {
            var wall = new HashSet<Point>();
            Planner.build("wall", origin, axis.x(), axis.z(), "minecraft:bricks", p -> EMPTY)
                    .changes().forEach(change -> wall.add(change.point()));
            assertEquals(4, wall.stream().filter(p -> DepthPlanner.corner(wall, p, axis)).count());
            var roof = new HashSet<Point>();
            Planner.build("roof", origin, axis.x(), axis.z(), "minecraft:bricks", p -> EMPTY)
                    .changes().forEach(change -> roof.add(change.point()));
            for (Point p : roof) {
                Point pitch = DepthPlanner.uphill(roof, p);
                if (p.y() == origin.y() + 2) {
                    assertNull(pitch);
                } else {
                    assertNotNull(pitch);
                    assertEquals(0, pitch.x() * axis.x() + pitch.z() * axis.z());
                    assertTrue(roof.contains(p.offset(pitch.x(), 1, pitch.z())));
                }
            }
        }
    }
}
