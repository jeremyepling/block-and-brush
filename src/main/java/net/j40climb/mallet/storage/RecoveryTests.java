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
        var provider = new WithdrawalSource(player, new Object(), () -> cost, (sample, amount, simulate) -> {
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
    }

    private static void assertCredit(GameTestHelper helper, ServerPlayer player, int credit, int loose) {
        helper.assertTrue(Recovery.open(player).stock().equals(credit == 0 ? Map.of() : Map.of(BRICKS, credit))
                        && player.getInventory().countItem(Items.BRICKS) == loose
                        && PlayerMaterials.resolve(player).stock().getOrDefault(BRICKS, 0) == credit + loose,
                "Expected " + credit + " recovered bricks and " + loose + " loose bricks");
    }
}
