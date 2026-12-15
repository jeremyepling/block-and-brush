package net.j40climb.mallet.client;

import java.util.*;
import java.util.function.Supplier;
import net.j40climb.mallet.MalletPreview;
import net.j40climb.mallet.edit.Plan.Point;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** WORKSHOP_BENCHMARK=1 with --tests '*PreviewBenchmark'. Excludes network, world and rendering. */
class PreviewBenchmark {
    private static final String WOOL = "minecraft:white_wool";
    private static volatile Object sink;

    @Test void previewWork() {
        if (!"1".equals(System.getenv("WORKSHOP_BENCHMARK"))) return;
        int[] reads = {0};
        sample("terrain", List.of(), () -> {
            reads[0] = 0;
            return MalletMeasure.runs(p -> { reads[0]++; return WOOL; }, BlockPos.ZERO);
        });
        System.out.println("terrain reads " + reads[0]);
        for (int size : new int[]{32, 128}) {
            var row = new ArrayList<BlockPos>();
            var wall = new ArrayList<BlockPos>();
            var placements = new LinkedHashMap<Point,String>();
            for (int i = 0; i < size; i++) {
                row.add(new BlockPos(0, 64, i));
                for (int y = 65; y < 65 + size; y++) {
                    placements.put(new Point(0, y, i), WOOL);
                    wall.add(new BlockPos(i, y, 0));
                }
            }
            var added = placements.keySet().stream().map(p -> new BlockPos(p.x(), p.y(), p.z())).toList();
            sample("raise " + wall.size(), new MalletMeasure.Height(size + 1, size + 1), () ->
                    MalletMeasure.height(p -> p.getY() == 64 ? WOOL : null, id -> id,
                            preview(row, added, List.of(), placements, size)));
            sample("carve " + wall.size(), new MalletMeasure.Height(0, 0), () ->
                    MalletMeasure.height(p -> p.getY() > 64 && p.getY() <= 64 + size ? WOOL : null, id -> id,
                            preview(wall, wall, wall, Map.of(), -size)));
            var cells = new HashSet<>(wall);
            cells.remove(new BlockPos(size / 2, 65 + size / 2, 0));
            sample("outline " + cells.size(), 24, () -> {
                var lines = new ArrayList<WorkshopTarget.Line>();
                new OutlineEdges.Cache().trace(lines, cells, 42);
                return lines.size();
            });
        }
    }

    private static MalletPreview preview(List<BlockPos> selected, List<BlockPos> footprint, List<BlockPos> removed,
                                         Map<Point,String> placements, int distance) {
        return new MalletPreview("extrude", "extrude", Direction.NORTH, selected.size(), distance, 1, 0,
                0, 0, 0, footprint, removed, List.of(), placements, Map.of(), Map.of(), true, "",
                List.of(), List.of(), false, selected, List.of(), Map.of(selected.getFirst(), Direction.UP), null);
    }

    private static void sample(String name, Object expected, Supplier<?> operation) {
        long[] times = new long[21];
        for (int i = -8; i < times.length; i++) {
            long before = System.nanoTime();
            sink = operation.get();
            long elapsed = System.nanoTime() - before;
            assertEquals(expected, sink);
            if (i >= 0) times[i] = elapsed;
        }
        Arrays.sort(times);
        System.out.printf(Locale.ROOT, "preview %s median %.3f ms p95 %.3f ms%n",
                name, times[10] / 1e6, times[19] / 1e6);
    }
}
