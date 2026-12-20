package net.j40climb.mallet.storage;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class RecoveryTest {
    @Test void restoredCreditSurvivesReopenAndCanOnlyBeSpentOnce(@TempDir Path directory) {
        var file = directory.resolve("owner.properties");
        var cost = Map.of("minecraft:stone", 3);
        Recovery.save(file, cost);
        var source = new Recovery(file, Recovery.read(file));
        var materials = Materials.fromSources(List.of(source, source));
        assertEquals(cost, materials.stock());
        materials.check(cost);
        assertEquals(cost, Recovery.read(file));
        assertThrows(IllegalArgumentException.class, () -> materials.exchange(cost, () -> {
            assertFalse(Files.exists(file));
            throw new IllegalArgumentException("world edit refused");
        }));
        assertEquals(cost, Recovery.read(file));
        materials.exchange(cost, () -> {});
        assertTrue(Recovery.read(file).isEmpty());
        assertThrows(IllegalStateException.class, () -> materials.exchange(cost, () -> fail("stale balance")));
    }

    @Test void staleSecondBalanceRestoresTheFirstAndRetrySpendsEachOnlyOnce(@TempDir Path directory) {
        var stone = "minecraft:stone";
        var brick = "minecraft:bricks";
        var first = directory.resolve("first.properties");
        var second = directory.resolve("second.properties");
        var initial = Map.of(stone, 64, brick, 5);
        var rest = Map.of(stone, 2, brick, 3);
        Recovery.save(first, initial);
        Recovery.save(second, rest);
        var source = new Recovery(first, Recovery.read(first));
        var stale = new Recovery(second, Recovery.read(second));
        var payment = Map.of(stone, 65, brick, 7);
        var materials = Materials.fromSources(List.of(source, source, stale));
        materials.check(payment);

        // The first draft is already on disk when the second one notices the stale snapshot.
        var changed = Map.of(stone, 1, brick, 3);
        Recovery.save(second, changed);
        var refusal = assertThrows(IllegalStateException.class,
                () -> materials.exchange(payment, () -> fail("Stale credit reached the world")));
        assertEquals("Recovery inventory changed", refusal.getMessage());
        assertEquals(initial, Recovery.read(first));
        assertEquals(changed, Recovery.read(second));

        var retry = Materials.fromSources(List.of(source, new Recovery(second, Recovery.read(second))));
        retry.exchange(payment, () -> {
            assertTrue(Recovery.read(first).isEmpty());
            assertEquals(Map.of(brick, 1), Recovery.read(second));
        });
        assertThrows(IllegalStateException.class, () -> retry.exchange(payment, () -> fail("Double spend")));
        assertTrue(Recovery.read(first).isEmpty());
        assertEquals(Map.of(brick, 1), Recovery.read(second));
    }

    @Test void failedReadNeverReplacesCredits(@TempDir Path directory) throws Exception {
        var file = directory.resolve("owner.properties");
        Files.writeString(file, "bad=non-numeric");
        assertThrows(IllegalStateException.class, () -> Recovery.read(file));
        assertEquals("bad=non-numeric", Files.readString(file));
    }
}
