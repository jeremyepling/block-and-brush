package net.j40climb.mallet.storage;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class RecoveryTests {
    private static final String BRICKS = "minecraft:bricks";

    private RecoveryTests() {}

    public static void run(GameTestHelper helper, ServerPlayer player) {
        var inventory = player.getInventory();
        inventory.clearContent();
        for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) inventory.setItem(slot, new ItemStack(Items.STICK, 64));
        inventory.setItem(Inventory.SLOT_OFFHAND, new ItemStack(Items.STICK, 64));
        helper.assertTrue(!player.isCreative() && Recovery.open(player).stock().isEmpty(),
                "Recovery fixture requires a Survival player with no earlier credit");

        // Inject a partial debit at the provider boundary after the real exchange has staged payment.
        var providerBalance = new AtomicInteger(3);
        var cost = Map.of(BRICKS, 3);
        var provider = new WithdrawalSource(player, new Object(), () -> cost, (sample, amount, simulate, progress) -> {
            helper.assertTrue(sample.is(Items.BRICKS) && amount == 3, "Unexpected provider withdrawal");
            if (simulate) return providerBalance.get();
            providerBalance.addAndGet(-2);
            return 2;
        });
        var exchange = Materials.fromSources(List.of(provider, Recovery.open(player)));
        exchange.check(cost);
        helper.assertTrue(providerBalance.get() == 3 && Recovery.open(player).stock().isEmpty(),
                "Preview mutated provider stock or recovery credit");

        try {
            exchange.exchange(cost, () -> helper.fail("A partially paid edit reached the world callback"));
            helper.fail("The exchange accepted a partial provider withdrawal");
        } catch (Materials.Shortage shortage) {
            helper.assertTrue(shortage.getMessage().equals("Storage changed. Preview again"),
                    "Unexpected partial debit refusal: " + shortage);
        }
        assertCredit(helper, player, 2, 0);
        helper.assertTrue(providerBalance.get() == 1, "Failed exchange debited the provider more than once");

        try {
            PlayerMaterials.recover(player);
            helper.fail("Recovery fit into a full inventory");
        } catch (Materials.Shortage shortage) {
            helper.assertTrue(shortage.getMessage().equals("No storage space for 2 " + BRICKS),
                    "Unexpected full inventory refusal: " + shortage);
        }
        assertCredit(helper, player, 2, 0);
        var stale = Materials.fromSources(List.of(Recovery.open(player)));

        // Keep the same player and credit. Free just one slot after the refusal.
        inventory.setItem(9, ItemStack.EMPTY);
        helper.assertTrue(PlayerMaterials.recover(player), "Recovery failed after freeing a slot");
        helper.assertTrue(ItemStack.matches(inventory.getItem(9), new ItemStack(Items.BRICKS, 2)),
                "Recovery did not fill the only free slot with both bricks");
        assertCredit(helper, player, 0, 2);
        helper.assertTrue(!PlayerMaterials.recover(player), "Repeated recovery collected the same credit again");
        try {
            stale.exchange(Map.of(BRICKS, 2), () -> helper.fail("Stale credit reached the world callback"));
            helper.fail("Stale recovery stock paid after collection");
        } catch (IllegalStateException changed) {
            helper.assertTrue(changed.getMessage().equals("Recovery inventory changed"), "Unexpected stale credit refusal: " + changed);
        }
        assertCredit(helper, player, 0, 2);
        helper.assertTrue(providerBalance.get() == 1, "Recovering the credit changed the provider again");

        interruptedBatches(helper, player);
        oversizedRecovery(helper, player);
        unavailableCredit(helper, player);
    }

    private static void interruptedBatches(GameTestHelper helper, ServerPlayer player) {
        player.getInventory().clearContent();
        Recovery.reserve(player, Map.of(BRICKS, 5));
        assertCredit(helper, player, 5, 0);
        var balance = new AtomicInteger(150);
        var interruption = new IllegalStateException("Third batch interrupted");
        var provider = new WithdrawalSource(player, new Object(), () -> Map.of(BRICKS, balance.get()),
                (sample, amount, simulate, progress) -> {
                    helper.assertTrue(sample.is(Items.BRICKS) && amount == 150, "Unexpected batch request");
                    if (simulate) return balance.get();
                    balance.addAndGet(-64);
                    progress.accept(64);
                    balance.addAndGet(-64);
                    progress.accept(128);
                    throw interruption;
                });
        var exchange = Materials.fromSources(List.of(provider, Recovery.open(player)));
        try {
            exchange.exchange(Map.of(BRICKS, 150), () -> helper.fail("Interrupted withdrawal reached the world"));
            helper.fail("Interrupted withdrawal succeeded");
        } catch (IllegalStateException failure) {
            helper.assertTrue(failure == interruption, "Unexpected batch failure: " + failure);
        }
        helper.assertTrue(balance.get() == 22, "Provider should have released exactly two stacks");
        assertCredit(helper, player, 133, 0);
        helper.assertTrue(PlayerMaterials.recover(player), "Could not collect interrupted batches and prior credit");
        assertCredit(helper, player, 0, 133);
        helper.assertTrue(!PlayerMaterials.recover(player), "Collected interrupted batches twice");
        assertCredit(helper, player, 0, 133);
        helper.assertTrue(balance.get() == 22, "Collecting batches touched provider stock");
    }

    private static void oversizedRecovery(GameTestHelper helper, ServerPlayer player) {
        var inventory = player.getInventory();
        inventory.clearContent();
        for (int slot = 2; slot < Inventory.INVENTORY_SIZE; slot++) inventory.setItem(slot, new ItemStack(Items.STICK, 64));
        inventory.setItem(Inventory.SLOT_OFFHAND, new ItemStack(Items.STICK, 64));
        Recovery.reserve(player, Map.of(BRICKS, 3000));
        assertCredit(helper, player, 3000, 0);
        helper.assertTrue(PlayerMaterials.recover(player), "Recovery larger than inventory should make progress");
        for (int slot = 0; slot < 2; slot++) {
            helper.assertTrue(ItemStack.matches(inventory.getItem(slot), new ItemStack(Items.BRICKS, 64)),
                    "Expected a full stack of recovered bricks in slot " + slot);
        }
        assertCredit(helper, player, 2872, 128);
        try {
            PlayerMaterials.recover(player);
            helper.fail("Repeated recovery fit into the full inventory");
        } catch (Materials.Shortage shortage) {
            helper.assertTrue(shortage.getMessage().equals("No storage space for 2872 " + BRICKS),
                    "Unexpected remaining credit refusal: " + shortage);
        }
        assertCredit(helper, player, 2872, 128);

        // Fill 30 more slots, then move the 32 stacks away to collect the final partial load.
        for (int slot = 2; slot < 32; slot++) inventory.setItem(slot, ItemStack.EMPTY);
        helper.assertTrue(PlayerMaterials.recover(player), "Expected recovery after making space");
        assertCredit(helper, player, 952, 2048);
        for (int slot = 0; slot < 32; slot++) {
            helper.assertTrue(ItemStack.matches(inventory.removeItem(slot, 64), new ItemStack(Items.BRICKS, 64)),
                    "Expected a full recovered stack in slot " + slot);
        }
        helper.assertTrue(PlayerMaterials.recover(player), "Could not collect the remaining 952 bricks");
        assertCredit(helper, player, 0, 952);
        helper.assertTrue(!PlayerMaterials.recover(player), "Collected the final recovery load twice");
        assertCredit(helper, player, 0, 952);
    }

    private static void unavailableCredit(GameTestHelper helper, ServerPlayer player) {
        var inventory = player.getInventory();
        inventory.clearContent();
        String missing = "missing_mod:removed_block";
        Recovery.reserve(player, Map.of(BRICKS, 1, missing, 2));
        helper.assertTrue(PlayerMaterials.recover(player), "Unavailable credit blocked collection of a vanilla brick");
        var remaining = Recovery.open(player);
        helper.assertTrue(remaining.stock().equals(Map.of(missing, 2)) && inventory.countItem(Items.BRICKS) == 1,
                "Expected one loose brick and two unavailable blocks on disk");
        try {
            PlayerMaterials.recover(player);
            helper.fail("Collected unavailable credit");
        } catch (IllegalStateException refusal) {
            helper.assertTrue(refusal.getMessage().contains("unavailable"), "Unexpected missing block refusal: " + refusal);
        }
        helper.assertTrue(Recovery.open(player).stock().equals(Map.of(missing, 2)) && inventory.countItem(Items.BRICKS) == 1,
                "Retry changed unavailable credit or duplicated the vanilla brick");
        remaining.replace(remaining.stock(), Map.of());
    }

    private static void assertCredit(GameTestHelper helper, ServerPlayer player, int credit, int loose) {
        helper.assertTrue(Recovery.open(player).stock().equals(credit == 0 ? Map.of() : Map.of(BRICKS, credit))
                        && player.getInventory().countItem(Items.BRICKS) == loose
                        && PlayerMaterials.resolve(player).stock().getOrDefault(BRICKS, 0) == credit + loose,
                "Expected " + credit + " recovered bricks and " + loose + " loose bricks");
    }
}
