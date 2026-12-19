package net.j40climb.mallet.client;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.j40climb.mallet.MalletPreview;
import net.j40climb.mallet.ExtrudeStop;
import net.j40climb.mallet.Tool.Tier;
import net.j40climb.mallet.client.MalletMeasure.Height;
import net.j40climb.mallet.client.MalletMeasure.Run;
import net.j40climb.mallet.edit.Extrusion;
import net.j40climb.mallet.edit.Plan.Cell;
import net.j40climb.mallet.edit.Plan.Point;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MalletMeasureTest {
    private static final BlockPos START = new BlockPos(-5, 60, -9);
    private static final String BLUE = "minecraft:blue_wool", RED = "minecraft:red_wool";
    private final Map<BlockPos,String> world = new HashMap<>();

    @Test void endpointsCountAndCentersUpdateAfterBreakingOrReplacingABlock() {
        for (int i = 0; i < 7; i++) world.put(START.east(i), BLUE);
        world.put(START.west().north(), BLUE);
        var seven = new Run(Axis.X, START, START.east(6));
        assertEquals(List.of(seven), MalletMeasure.runs(world::get, START.east(6)));
        assertEquals(7, seven.length());
        assertEquals(List.of(START.east(3)), seven.centers());
        world.remove(START.east(4));
        assertEquals(List.of(START.east(), START.east(2)),
                MalletMeasure.runs(world::get, START.east()).getFirst().centers());
        world.put(START.east(4), RED);
        assertEquals(List.of(seven), MalletMeasure.runs(world::get, START.east(5)));
        world.put(START.east(7), RED);
        assertEquals(List.of(new Run(Axis.X, START, START.east(7))), MalletMeasure.runs(world::get, START.east(7)));
        assertTrue(MalletMeasure.runs(world::get, START.west().north()).isEmpty());
        assertTrue(MalletMeasure.runs(world::get, null).isEmpty());
    }

    @Test void cornersIncludeBothArmsAndSideBranchesLeaveTheRowIntact() {
        for (int i = 0; i < 9; i++) world.put(START.east(i), BLUE);
        for (int i = 1; i <= 3; i++) {
            world.put(START.south(i), BLUE);
            world.put(START.east(4).south(i), BLUE);
        }
        var segment = new Run(Axis.X, START, START.east(8));
        var side = new Run(Axis.Z, START, START.south(3));
        assertEquals(List.of(segment, side), MalletMeasure.runs(world::get, START));
        assertEquals(List.of(segment), MalletMeasure.runs(world::get, START.east(3)));
        assertEquals(List.of(segment), MalletMeasure.runs(world::get, START.east(8)));
        assertEquals(List.of(segment, new Run(Axis.Z, START.east(4), START.east(4).south(3))),
                MalletMeasure.runs(world::get, START.east(4)));
        assertEquals(List.of(START.south(), START.south(2)), side.centers());
    }

    @Test void bothRowsAboveTheWindowsStayCenteredDespiteThePillarAtColumnNine() {
        var rows = List.of(START, START.above());
        for (var row : rows) for (int x = 0; x < 11; x++) world.put(row.east(x), BLUE);
        for (int y = 1; y <= 3; y++) world.put(START.east(8).below(y), BLUE);

        for (var row : rows) {
            for (int x = 0; x < 11; x++) {
                var run = MalletMeasure.runs(world::get, row.east(x)).getFirst();
                assertEquals(new Run(Axis.X, row, row.east(10)), run);
                assertEquals(11, run.length());
                assertEquals(List.of(row.east(5)), run.centers());
            }
        }
    }

    @Test void readsOnlyTheThreeAxesThroughTheTarget() {
        for (var axis : Axis.values())
            for (int i = -3; i <= 3; i++) world.put(START.relative(axis, i), i % 2 == 0 ? BLUE : RED);
        var runs = MalletMeasure.runs(pos -> {
            int changed = (pos.getX() == START.getX() ? 0 : 1) + (pos.getY() == START.getY() ? 0 : 1)
                    + (pos.getZ() == START.getZ() ? 0 : 1);
            assertTrue(changed <= 1, () -> "Off-axis lookup at " + pos);
            return world.get(pos);
        }, START);
        assertEquals(3, runs.size());
        assertTrue(runs.stream().allMatch(run -> run.length() == 7));
    }

    @Test void parallelRowsMakeAWallInsteadOfManyShortBranches() {
        for (int x = 0; x < 5; x++) for (int y = 0; y < 3; y++) world.put(START.east(x).above(y), BLUE);
        var hit = START.east(2).above();
        var row = new Run(Axis.X, START.above(), START.above().east(4));
        var column = new Run(Axis.Y, START.east(2), START.east(2).above(2));
        assertEquals(List.of(row, column), MalletMeasure.runs(world::get, hit));
        assertEquals(List.of(hit), column.centers());
    }

    @Test void terrainAndUnloadedEdgesNeverProduceFalseCenters() {
        int[] reads = {0};
        assertTrue(MalletMeasure.runs(p -> {
            assertTrue(++reads[0] < MalletMeasure.MAX_RUN * 16);
            return BLUE;
        }, START).isEmpty());
        world.put(START, BLUE);
        world.put(START.east(), BLUE);
        assertTrue(MalletMeasure.runs(p -> p.equals(START.east(2)) ? MalletMeasure.UNLOADED : world.get(p),
                START).isEmpty());
    }

    @Test void aRunSharesItsBudgetAcrossBothDirectionsEvenWithASideBranch() {
        for (int x = 0; x < 256; x++) world.put(START.east(x), BLUE);
        var hit = START.east(128);
        var expected = List.of(new Run(Axis.X, START, START.east(255)));
        assertEquals(expected, MalletMeasure.runs(world::get, hit));
        world.put(START.east(256), BLUE);
        assertTrue(MalletMeasure.runs(world::get, hit).isEmpty());
        world.put(START.east(255).south(), BLUE);
        assertTrue(MalletMeasure.runs(world::get, hit).isEmpty());
    }

    @Test void projectingATallColumnReadsEachSourceOnlyOnce() {
        for (int y = 0; y < 100; y++) world.put(START.above(y), BLUE);
        var view = new MalletPreview("extrude", "extrude", Direction.NORTH, 1, 0, 1, 0,
                0, 0, 0, List.of(), List.of(), List.of(), Map.of(), Map.of(), Map.of(), true, "",
                List.of(), List.of(), false, List.of(START.above(99), START), List.of(), Map.of(), null);
        var reads = new HashMap<BlockPos,Integer>();
        assertEquals(new Height(100, 100), MalletMeasure.height(p -> {
            reads.merge(p, 1, Integer::sum);
            return world.get(p);
        }, view));
        assertEquals(102, reads.size());
        assertTrue(reads.values().stream().allMatch(n -> n == 1));
    }

    @Test void mixedWallStopsAtBuriedGround() {
        for (var side : Direction.values()) world.put(START.relative(side), BLUE);
        world.put(START, RED);
        world.put(START.above(2), RED);
        world.put(START.above(3), BLUE);
        assertEquals(List.of(new Run(Axis.Y, START.above(), START.above(3))),
                MalletMeasure.runs(p -> MalletMeasure.exposed(world::get,p), START.above(2)));
    }

    @Test void extrudeMeasuresActualProjectedColumnsNotDistanceOrCandidate() {
        for (int y = 0; y < 3; y++) world.put(START.above(y), BLUE);
        var top = START.above(2);
        world.put(top.east(), RED);
        assertEquals(new Height(3, 3), height(Direction.UP, 0, top));
        assertEquals(new Height(5, 5), height(Direction.UP, 2, top));
        assertEquals(new Height(5, 5), height(Direction.DOWN, 2, START));
        assertEquals(new Height(3, 3), height(Direction.NORTH, 2, top));
        assertEquals(new Height(3, 5), height(Direction.UP, 2, top, top.east()));
        world.put(top.above(), RED);
        assertEquals(new Height(5, 5), height(Direction.UP, 2, top));
    }

    @Test void automaticStopsMeasureProjectedBlocksEvenWithANegativeStoredDistance() {
        world.put(START, BLUE);
        world.put(START.east(), BLUE);
        var added = new Point(START.getX(), START.getY() + 1, START.getZ());
        for (var stop : List.of(ExtrudeStop.OBSTACLE, ExtrudeStop.PLAYER)) {
            var preview = new MalletPreview("extrude", "extrude", Direction.EAST, 2, -3, 1, 2,
                    0, 0, 0, List.of(START.above()), List.of(), List.of(), Map.of(added, BLUE),
                    Map.of(), Map.of(), true, "", List.of(), List.of(), false,
                    List.of(START, START.east()), List.of(), Map.of(START, Direction.UP), null, null, stop);
            assertEquals(new Height(1, 2), MalletMeasure.height(world::get, preview));
            assertFalse(MalletGhost.airGuide(preview));
        }
    }

    @Test void mixedCarveIncludesTheColumnThatDisappears() {
        for (int y = 0; y < 3; y++) world.put(START.below(y), BLUE);
        world.put(START.east(), BLUE);
        assertEquals(new Height(0, 2), height(Direction.UP, -1, START, START.east()));
    }

    @Test void deepCarveCountsOnlySelectedRemovalsAndDoesNotBridgeGaps() {
        for (int y = 0; y < 4; y++) world.put(START.above(y), BLUE);
        assertEquals(new Height(3, 3), height(Direction.UP, -8, START.above(3)));
        assertEquals(new Height(2, 2), height(Direction.UP, -8, START.above(3), START.above(2)));
        assertEquals(new Height(1, 2), height(Direction.UP, -1, START.above()));
        assertEquals(new Height(0, 0), height(Direction.UP, -8, START, START.above(), START.above(2), START.above(3)));
    }

    private Height height(Direction face, int distance, BlockPos... selection) {
        var selected = new HashMap<Point,Cell>();
        for (var p : selection) selected.put(new Point(p.getX(), p.getY(), p.getZ()), new Cell(world.get(p), null));
        var normal = new Point(face.getStepX(), face.getStepY(), face.getStepZ());
        var plan = Extrusion.preview(selected, normal, distance, Tier.BASIC, p -> world.containsKey(pos(p)));
        var view = new MalletPreview("extrude", "extrude", Direction.NORTH, selected.size(), distance, 1, 0,
                0, 0, 0, positions(plan.footprint()), positions(plan.removed()), positions(plan.blocked()),
                plan.placements(), plan.costs(), Map.of(), true, plan.error(), List.of(), List.of(), false,
                List.of(selection), List.of(START.west()), Map.of(selection[0], face), null);
        return MalletMeasure.height(world::get, view);
    }

    private static List<BlockPos> positions(Set<Point> points) {
        return points.stream().map(MalletMeasureTest::pos).toList();
    }

    private static BlockPos pos(Point p) { return new BlockPos(p.x(), p.y(), p.z()); }
}
