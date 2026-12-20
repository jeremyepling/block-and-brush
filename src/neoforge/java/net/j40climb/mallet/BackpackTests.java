//? if has_sophisticated_backpacks {
package net.j40climb.mallet;

import java.util.Map;
import net.j40climb.mallet.storage.Materials;
import net.j40climb.mallet.storage.PlayerMaterials;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
//? if >=26.1 {
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
//?}
import net.p3pp3rf1y.sophisticatedbackpacks.backpack.wrapper.BackpackWrapper;
import top.theillusivec4.curios.api.CuriosApi;

final class BackpackTests {
    private static ItemStack reserve() {
        var reserve = new ItemStack(Items.BRICKS);
        reserve.set(DataComponents.CUSTOM_NAME, Component.literal("Reserved provider brick"));
        return reserve;
    }

    static ItemStack stocked(GameTestHelper helper) {
        var id = Identifier.fromNamespaceAndPath("sophisticatedbackpacks", "backpack");
        var backpack = new ItemStack(BuiltInRegistries.ITEM.getOptional(id).orElseThrow());
        var pack = BackpackWrapper.fromStack(backpack).getInventoryHandler();
        //? if >=26.1 {
        try (var transaction = Transaction.openRoot()) {
            helper.assertTrue(pack.insert(0, ItemResource.of(new ItemStack(Items.BRICKS)), 3, transaction) == 3
                    && pack.insert(1, ItemResource.of(reserve()), 1, transaction) == 1, "Backpack rejected stock");
            transaction.commit();
        }
        //?} else {
        /*helper.assertTrue(pack.insertItem(0, new ItemStack(Items.BRICKS, 3), false).isEmpty()
                && pack.insertItem(1, reserve(), false).isEmpty(), "Backpack rejected stock");
        *///?}
        assertStock(helper, backpack, 3);
        return backpack;
    }

    static void assertStock(GameTestHelper helper, ItemStack backpack, int expected) {
        var pack = BackpackWrapper.fromStack(backpack).getInventoryHandler();
        helper.assertTrue(ItemStack.matches(pack.getStackInSlot(0), new ItemStack(Items.BRICKS, expected))
                && ItemStack.matches(pack.getStackInSlot(1), reserve()), "Unexpected backpack contents");
    }

    static void curios(GameTestHelper helper) {
        var edit = new BlockPos(3, 2, 3);
        try (var fixture = SurvivalPlayer.join(helper, "workshop-curios", edit.south(2))) {
            var player = fixture.player();
            var back = CuriosApi.getCuriosInventory(player).orElseThrow()
                    .getStacksHandler("back").orElseThrow().getStacks();
            var backpack = stocked(helper);
            back.setStackInSlot(0, backpack);
            var cost = Map.of("minecraft:bricks", 2);
            helper.assertTrue(player.getInventory().countItem(Items.BRICKS) == 0, "Unexpected local fallback");
            var preview = PlayerMaterials.resolve(player);
            helper.assertTrue(preview.stock().getOrDefault("minecraft:bricks", 0) == 3,
                    "Equipped Curios backpack must supply only plain bricks");
            preview.check(cost);
            back.setStackInSlot(0, ItemStack.EMPTY);
            try {
                preview.exchange(cost, () -> helper.setBlock(edit, Blocks.BRICKS));
                helper.fail("Removed Curios backpack paid from a stale preview");
            } catch (Materials.Shortage expected) {
                helper.assertBlockPresent(Blocks.AIR, edit);
                assertStock(helper, backpack, 3);
            }
            helper.assertTrue(back.getStackInSlot(0).isEmpty() && player.getInventory().countItem(Items.BRICKS) == 0,
                    "Rejected exchange changed the slot or loose stock");
            back.setStackInSlot(0, backpack);
            PlayerMaterials.resolve(player).exchange(cost, () -> helper.setBlock(edit, Blocks.BRICKS));
            helper.assertBlockPresent(Blocks.BRICKS, edit);
            assertStock(helper, back.getStackInSlot(0), 1);
            helper.assertTrue(player.getInventory().countItem(Items.BRICKS) == 0, "Retry created loose stock");
        }
        helper.succeed();
    }
}
//?}
