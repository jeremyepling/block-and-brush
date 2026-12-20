//? if has_sophisticated_backpacks {
package net.j40climb.mallet;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
//? if >=26.1 {
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
//?}
import net.p3pp3rf1y.sophisticatedbackpacks.backpack.wrapper.BackpackWrapper;
import net.p3pp3rf1y.sophisticatedcore.init.ModCoreDataComponents;

final class LifecycleBackpack {
    static final String MATERIAL = "minecraft:lapis_block";
    private static final int SLOT = 27;

    // Tie the reserved stack to the original pack's storage identity, including after restart.
    private static ItemStack reserve(ItemStack backpack) {
        var uuid = backpack.get(ModCoreDataComponents.STORAGE_UUID);
        if (uuid == null) throw new AssertionError("Backpack has no storage identity");
        var reserve = new ItemStack(Items.LAPIS_BLOCK);
        reserve.set(DataComponents.CUSTOM_NAME, Component.literal("Reserved for " + uuid));
        return reserve;
    }

    static void seed(ServerPlayer player, int count) {
        if (!player.getInventory().getItem(SLOT).isEmpty()) throw new AssertionError("Backpack slot occupied");
        var id = Identifier.fromNamespaceAndPath("sophisticatedbackpacks", "backpack");
        var backpack = new ItemStack(BuiltInRegistries.ITEM.getOptional(id).orElseThrow());
        var pack = BackpackWrapper.fromStack(backpack).getInventoryHandler();
        var plain = new ItemStack(Items.LAPIS_BLOCK, count);
        //? if >=26.1 {
        try (var transaction = Transaction.openRoot()) {
            if (pack.insert(0, ItemResource.of(plain), count, transaction) != count
                    || pack.insert(1, ItemResource.of(reserve(backpack)), 1, transaction) != 1) {
                throw new AssertionError("Backpack rejected stock");
            }
            transaction.commit();
        }
        //?} else {
        /*if (!pack.insertItem(0, plain, false).isEmpty()
                || !pack.insertItem(1, reserve(backpack), false).isEmpty()) {
            throw new AssertionError("Backpack rejected stock");
        }
        *///?}
        player.getInventory().setItem(SLOT, backpack);
        verify(player, count);
    }

    static void verify(ServerPlayer player, int expected) {
        var backpack = player.getInventory().getItem(SLOT);
        var reserved = reserve(backpack);
        var pack = BackpackWrapper.fromStack(backpack).getInventoryHandler();
        if (!ItemStack.matches(pack.getStackInSlot(0), new ItemStack(Items.LAPIS_BLOCK, expected))
                || !ItemStack.matches(pack.getStackInSlot(1), reserved)
                || player.getInventory().countItem(Items.LAPIS_BLOCK) != 0) {
            throw new AssertionError("Expected " + expected + " plain lapis blocks and one named reserve in pack");
        }
    }
}
//?}
