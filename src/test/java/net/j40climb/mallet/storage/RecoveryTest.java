package net.j40climb.mallet.storage;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class RecoveryTest {
    private static final class PlayerSave implements Recovery.Claims {
        Map<String,Integer> claimed = Map.of();
        public Map<String,Integer> read() { return claimed; }
        public void write(Map<String,Integer> next) { claimed = Map.copyOf(next); }
        Recovery open(Path file) { return Recovery.open(file, this); }
    }

    @Test void legacyBalanceMigratesOnceAndOnlySavedClaimsSurviveRestart(@TempDir Path directory) {
        var owner = java.util.UUID.randomUUID();
        var legacy = directory.resolve(owner + ".properties");
        var stone = "minecraft:stone";
        var initial = Map.of(stone, 4);
        Recovery.save(legacy, initial);
        var file = Recovery.ledger(directory, owner);
        assertFalse(Files.exists(legacy));
        assertEquals(file, Recovery.ledger(directory, owner));
        var player = new PlayerSave();
        var payment = player.open(file).begin();
        assertEquals(2, payment.extract(stone, 2));
        payment.apply();
        assertEquals(initial, new PlayerSave().open(file).stock());
        assertEquals(Map.of(stone, 2), player.open(file).stock());
        Recovery.save(file, Map.of(stone, 7));
        assertEquals(Map.of(stone, 5), player.open(file).stock());
        Recovery.save(file, Map.of(stone, 1));
        assertThrows(IllegalStateException.class, () -> player.open(file));
        Recovery.save(legacy, initial);
        assertThrows(IllegalStateException.class, () -> Recovery.ledger(directory, owner));
        assertEquals(initial, Recovery.read(legacy));
    }

    @Test void restoredCreditSurvivesReopenAndCanOnlyBeSpentOnce(@TempDir Path directory) {
        var player = new PlayerSave();
        var file = directory.resolve("owner.properties");
        var cost = Map.of("minecraft:stone", 3);
        Recovery.save(file, cost);
        var source = player.open(file);
        var materials = Materials.fromSources(List.of(source, source));
        assertEquals(cost, materials.stock());
        materials.check(cost);
        assertEquals(cost, player.open(file).stock());
        assertThrows(IllegalArgumentException.class, () -> materials.exchange(cost, () -> {
            assertTrue(player.open(file).stock().isEmpty());
            throw new IllegalArgumentException("world edit refused");
        }));
        assertEquals(cost, player.open(file).stock());
        materials.exchange(cost, () -> {});
        assertTrue(player.open(file).stock().isEmpty());
        assertThrows(IllegalStateException.class, () -> materials.exchange(cost, () -> fail("stale balance")));
    }

    @Test void staleSecondBalanceRestoresTheFirstAndRetrySpendsEachOnlyOnce(@TempDir Path directory) {
        var stone = "minecraft:stone";
        var brick = "minecraft:bricks";
        var owner = new PlayerSave();
        var first = directory.resolve("first.properties");
        var other = new PlayerSave();
        var second = directory.resolve("second.properties");
        var initial = Map.of(stone, 64, brick, 5);
        var rest = Map.of(stone, 2, brick, 3);
        Recovery.save(first, initial);
        Recovery.save(second, rest);
        var source = owner.open(first);
        var stale = other.open(second);
        var payment = Map.of(stone, 65, brick, 7);
        var materials = Materials.fromSources(List.of(source, source, stale));
        materials.check(payment);

        // The first draft is already applied when the second one notices the stale snapshot.
        var changed = Map.of(stone, 1, brick, 3);
        Recovery.save(second, changed);
        var refusal = assertThrows(IllegalStateException.class,
                () -> materials.exchange(payment, () -> fail("Stale credit reached the world")));
        assertEquals("Recovery inventory changed", refusal.getMessage());
        assertEquals(initial, owner.open(first).stock());
        assertEquals(changed, other.open(second).stock());

        var retry = Materials.fromSources(List.of(source, other.open(second)));
        retry.exchange(payment, () -> {
            assertTrue(owner.open(first).stock().isEmpty());
            assertEquals(Map.of(brick, 1), other.open(second).stock());
        });
        assertThrows(IllegalStateException.class, () -> retry.exchange(payment, () -> fail("Double spend")));
        assertTrue(owner.open(first).stock().isEmpty());
        assertEquals(Map.of(brick, 1), other.open(second).stock());
    }

    @Test void failedReadNeverReplacesCredits(@TempDir Path directory) throws Exception {
        var file = directory.resolve("owner.properties");
        Files.writeString(file, "bad=non-numeric");
        assertThrows(IllegalStateException.class, () -> Recovery.read(file));
        assertEquals("bad=non-numeric", Files.readString(file));
    }
}
