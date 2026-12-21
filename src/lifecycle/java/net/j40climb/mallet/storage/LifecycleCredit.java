package net.j40climb.mallet.storage;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;

/** Create restitution through a real aborted exchange without relying on an installed network. */
public final class LifecycleCredit {
    private static final String BLOCK = "minecraft:diamond_block";
    private LifecycleCredit() {}

    public static void abort(ServerPlayer player) {
        check(player, 0, 0);
        var external = new AtomicInteger(4);
        var provider = new WithdrawalSource(player, new Object(), () -> Map.of(BLOCK, external.get()),
                (sample, request, simulate, progress) -> simulate ? 4 : external.getAndSet(0));
        var stop = new IllegalStateException("Injected world refusal");
        try {
            Materials.fromSources(List.of(provider)).exchange(Map.of(BLOCK, 4), () -> { throw stop; });
            throw new AssertionError("Unexpected payment");
        } catch (IllegalStateException failure) {
            if (failure != stop) throw failure;
        }
        if (external.get() != 0) throw new AssertionError("No withdrawal");
        check(player, 4, 0);
    }

    public static void refused(ServerPlayer departed) {
        try {
            if (PlayerMaterials.recover(departed)) throw new AssertionError("Discarded player collected credit");
        } catch (IllegalStateException expected) {
            if (!expected.getMessage().contains("unavailable")) throw expected;
        }
        if (departed.getInventory().countItem(Items.DIAMOND_BLOCK) != 0) throw new AssertionError("Paid dead player");
    }

    public static void check(ServerPlayer player, int saved, int loose) {
        var actual = Recovery.open(player).stock();
        var expected = saved == 0 ? Map.of() : Map.of(BLOCK, saved);
        int inventory = player.getInventory().countItem(Items.DIAMOND_BLOCK);
        if (!actual.equals(expected) || inventory != loose) {
            throw new AssertionError("Expected " + saved + " saved, " + loose + " loose, got " + actual + ", " + inventory);
        }
    }

    public static void collect(ServerPlayer player) {
        check(player, 4, 0);
        if (!PlayerMaterials.recover(player) || PlayerMaterials.recover(player)) throw new AssertionError("Recovery count");
        check(player, 0, 4);
    }

    public static void missingReceipt(ServerPlayer player) {
        var actual = RecoveryReceipts.read(player);
        if (!actual.equals(Map.of(BLOCK, 4))) throw new AssertionError("Wrong saved receipt " + actual);
        RecoveryReceipts.write(player, Map.of());
        try {
            PlayerMaterials.recover(player);
            throw new AssertionError("Lost receipt reopened a settled claim");
        } catch (IllegalStateException expected) {
            if (!"Missing Block & Brush recovery receipts".equals(expected.getMessage())) throw expected;
        } finally {
            RecoveryReceipts.write(player, actual);
        }
        check(player, 0, 4);
    }

    public static void interrupt(ServerPlayer player, Runnable halt) {
        // The player has four saved credits and loose bricks. Interrupt after both debits, before the world write.
        PlayerMaterials.resolve(player).exchange(Map.of(BLOCK, 2, "minecraft:bricks", 1), () -> {
            check(player, 2, 0);
            if (player.getInventory().countItem(Items.BRICKS) != 3) throw new AssertionError("Missing loose debit");
            halt.run();
        });
        throw new AssertionError("Server did not stop during payment");
    }
}
