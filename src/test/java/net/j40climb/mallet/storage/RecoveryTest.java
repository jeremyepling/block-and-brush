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

    @Test void failedReadNeverReplacesCredits(@TempDir Path directory) throws Exception {
        var file = directory.resolve("owner.properties");
        Files.writeString(file, "bad=non-numeric");
        assertThrows(IllegalStateException.class, () -> Recovery.read(file));
        assertEquals("bad=non-numeric", Files.readString(file));
    }
}
