//? if <=26.1.2 {
package net.j40climb.mallet;

import com.refinedmods.refinedstorage.api.core.Action;
import com.refinedmods.refinedstorage.api.network.storage.StorageNetworkComponent;
import com.refinedmods.refinedstorage.common.api.RefinedStorageApi;
import com.refinedmods.refinedstorage.common.api.storage.PlayerActor;
import com.refinedmods.refinedstorage.common.api.support.network.item.NetworkItemTargetBlockEntity;
import com.refinedmods.refinedstorage.common.support.resource.ItemResource;
import java.util.Map;
import net.j40climb.mallet.storage.Materials;
import net.j40climb.mallet.storage.PlayerMaterials;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

final class RefinedTests {
    private static final BlockPos CONTROLLER = new BlockPos(3, 1, 2);
    private static final String BRICKS = "minecraft:bricks";

    static void run(GameTestHelper helper) {
        MaterialFreedomTests.checkCommands(helper, true);
        helper.setBlock(CONTROLLER, block("creative_controller"));
        helper.setBlock(CONTROLLER.west(), block("1k_storage_block"));
        // The transmitter only connects on its attachment face. Use that face in world coordinates.
        var transmitter = block("wireless_transmitter").defaultBlockState();
        var attachment = com.refinedmods.refinedstorage.common.support.AbstractDirectionalBlock.tryExtractDirection(transmitter);
        var controller = helper.absolutePos(CONTROLLER);
        helper.getLevel().setBlockAndUpdate(controller.relative(attachment.getOpposite()), transmitter);
        // Let RS discover the network and power its nodes before joining the player.
        helper.runAfterDelay(20, () -> {
            try (var fixture = SurvivalPlayer.join(helper, "workshop-rs", CONTROLLER.south(2))) {
                checkPayment(helper, fixture.player());
            }
            helper.succeed();
        });
    }

    private static Block block(String path) {
        return BuiltInRegistries.BLOCK.getOptional(Identifier.fromNamespaceAndPath("refinedstorage", path))
                .orElseThrow();
    }

    private static void checkPayment(GameTestHelper helper, ServerPlayer player) {
        var pos = helper.absolutePos(CONTROLLER);
        var target = (NetworkItemTargetBlockEntity) helper.getLevel().getBlockEntity(pos);
        var network = target.getNetworkForItem();
        helper.assertTrue(network != null, "RS controller has no network");
        var storage = network.getComponent(StorageNetworkComponent.class);
        var key = new ItemResource(Items.BRICKS);
        helper.assertTrue(storage.insert(key, 4, Action.EXECUTE, new PlayerActor(player)) == 4
                && storage.get(key) == 4, "RS storage block did not accept four bricks");

        var tool = new ItemStack(BuiltInRegistries.ITEM.getOptional(
                Identifier.fromNamespaceAndPath(ToolItem.MOD_ID, "mallet")).orElseThrow());
        player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        var inventory = player.getInventory();
        inventory.setItem(9, new ItemStack(Items.BRICKS, 2));
        helper.assertTrue(PlayerMaterials.resolve(player).stock().getOrDefault(BRICKS, 0) == 2,
                "Player saw wireless stock before pairing");
        var hit = new BlockHitResult(Vec3.atCenterOf(pos).add(0, 0, 0.5), Direction.SOUTH, pos, false);
        player.setShiftKeyDown(true);
        tool.getItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
        player.setShiftKeyDown(false);
        helper.assertTrue(!RefinedStorageApi.INSTANCE.getNetworkItemHelper().isBound(tool),
                "Pairing stored the RS binding on the mallet");

        var chisel = Identifier.fromNamespaceAndPath(ToolItem.MOD_ID, "sculptors_chisel");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(BuiltInRegistries.ITEM.getOptional(chisel).orElseThrow()));
        var preview = PlayerMaterials.resolve(player);
        helper.assertTrue(preview.stock(java.util.Set.of(BRICKS)).getOrDefault(BRICKS, 0) == 6,
                "Chisel brick lookup missed the player's paired RS stock");
        helper.assertTrue(preview.stock().getOrDefault(BRICKS, 0) == 6, "Expected four wireless and two local bricks");
        var cost = Map.of(BRICKS, 3);
        preview.check(cost);
        var edit = CONTROLLER.above(2);
        var home = player.position();
        player.setPos(home.x + 256, home.y, home.z);
        // Reuse the preview before any refresh can hide stale wireless access.
        try {
            preview.exchange(cost, () -> helper.setBlock(edit, Blocks.BRICKS));
            helper.fail("Out-of-range payment used stale RS access");
        } catch (Materials.Shortage expected) {
            helper.assertTrue(helper.getLevel().isEmptyBlock(helper.absolutePos(edit))
                    && storage.get(key) == 4 && inventory.getItem(9).getCount() == 2,
                    "Rejected wireless payment changed the edit or stock");
        }
        var local = PlayerMaterials.resolve(player);
        helper.assertTrue(local.stock().getOrDefault(BRICKS, 0) == 2, "RS remained visible outside coverage");
        local.exchange(Map.of(BRICKS, 1), () -> helper.setBlock(edit.west(), Blocks.BRICKS));
        helper.assertTrue(storage.get(key) == 4 && inventory.getItem(9).getCount() == 1
                && helper.getLevel().getBlockState(helper.absolutePos(edit.west())).is(Blocks.BRICKS),
                "Local fallback must spend exactly one local brick");

        player.setPos(home.x, home.y, home.z);
        PlayerMaterials.resolve(player).exchange(cost, () -> helper.setBlock(edit, Blocks.BRICKS));
        helper.assertTrue(storage.get(key) == 1 && inventory.getItem(9).getCount() == 1
                && helper.getLevel().getBlockState(helper.absolutePos(edit)).is(Blocks.BRICKS),
                "Returning to coverage must spend three wireless bricks before local stock");
    }
}
//?}
