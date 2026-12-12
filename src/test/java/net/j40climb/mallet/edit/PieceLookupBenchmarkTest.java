package net.j40climb.mallet.edit;

import org.junit.jupiter.api.Test;

import java.util.*;
import java.util.function.Supplier;

import static net.j40climb.mallet.edit.Plan.*;
import static org.junit.jupiter.api.Assertions.*;

/** Compare identical queries on the same loaded snapshot. Time is diagnostic, work counts are the budget. */
class PieceLookupBenchmarkTest {
    private static final String WHITE = "minecraft:white_wool";
    private static final Piece TARGET = new Piece(new UUID(0, 0), Role.WALL);

    @Test void onlyTheSelectedWallIsVisitedAsTheDimensionGrows() {
        for (int unrelated : List.of(0, 100, 5000)) {
            Journal state = walls(unrelated);
            Engine engine = new Engine(new Engine.Store() {
                public Journal load() { return state; }
                public void save(Journal next) { fail("Lookup must be read-only"); }
            });
            var world = new Grid();
            Supplier<List<Point>> scan = () -> state.members().stream()
                    .filter(m -> TARGET.equals(m.cell().piece()))
                    .map(Journal.Member::point)
                    .filter(p -> TARGET.equals(engine.read(world, p).piece()))
                    .toList();
            Supplier<List<Point>> indexed = () -> engine.members(world, TARGET);
            var expected = scan.get();
            assertEquals(19, expected.size()); // One vanilla replacement in a 5x4 wall.
            assertEquals((unrelated + 1) * 20, state.members().size());
            assertEquals(20, engine.indexedMembers(TARGET).size());
            world.reads = 0;
            assertEquals(expected, indexed.get());
            assertEquals(20, world.reads);

            for (int i = 0; i < 10; i++) {
                assertEquals(expected, scan.get());
                assertEquals(expected, indexed.get());
            }
            System.out.printf(Locale.ROOT,
                    "Unrelated walls %d, scan/index candidates %d/%d, median ns per lookup %d/%d%n",
                    unrelated, state.members().size(), engine.indexedMembers(TARGET).size(),
                    medianNanos(scan, expected), medianNanos(indexed, expected));
        }
    }

    private static long medianNanos(Supplier<List<Point>> lookup, List<Point> expected) {
        long[] samples = new long[31];
        for (int i = 0; i < samples.length; i++) {
            long start = System.nanoTime();
            List<Point> result = lookup.get();
            samples[i] = System.nanoTime() - start;
            assertEquals(expected, result);
        }
        Arrays.sort(samples);
        return samples[samples.length / 2];
    }

    private static Journal walls(int unrelated) {
        var members = new ArrayList<Journal.Member>();
        for (int z = 0; z <= unrelated; z++) {
            var cell = new Cell(WHITE, new Piece(new UUID(0, z), Role.WALL));
            for (int x = 0; x < 5; x++) for (int y = 0; y < 4; y++) {
                members.add(new Journal.Member(new Point(x, y, z), cell));
            }
        }
        return new Journal(1, members, Map.of(), Map.of());
    }

    private static final class Grid implements Engine.World {
        int reads;
        public String block(Point p) {
            reads++;
            return p.x() == 1 && p.y() == 1 ? "minecraft:red_wool" : WHITE;
        }
        public void set(Point point, String block) { fail("Unexpected write"); }
        public void validate(Plan plan) { fail("Unexpected edit"); }
    }
}
