//? if <=1.21.1 {
/*package net.j40climb.mallet;

import appeng.api.config.Actionable;
import appeng.api.networking.IGrid;
import appeng.api.networking.security.IActionSource;
import appeng.api.orientation.RelativeSide;
import appeng.api.stacks.AEItemKey;
import appeng.blockentity.networking.WirelessAccessPointBlockEntity;
import appeng.blockentity.storage.DriveBlockEntity;
import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEItems;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import net.j40climb.mallet.brush.BrushSettings;
import net.j40climb.mallet.storage.Networks;
import net.j40climb.mallet.storage.PlayerMaterials;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.p3pp3rf1y.sophisticatedbackpacks.backpack.wrapper.BackpackWrapper;

final class ProviderTests {
    private static final String BRICKS = "minecraft:bricks";
    private static final AEItemKey BRICK_KEY = AEItemKey.of(Blocks.BRICKS.asItem());
    private static final BlockPos WALL = new BlockPos(3, 2, 3);
    private static final BlockPos ACCESS = new BlockPos(5, 2, 6);
    private static final int BACKPACK_SLOT = 9, SHULKER_SLOT = 10, LOOSE_SLOT = 11;

    private ProviderTests() {}

    static void run(GameTestHelper helper) {
        for (var pos : List.of(WALL.west(), WALL, WALL.east())) helper.setBlock(pos, Blocks.STONE);
        helper.setBlock(ACCESS, AEBlocks.WIRELESS_ACCESS_POINT.block());
        var access = (WirelessAccessPointBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(ACCESS));
        // Derive the attachment in world coordinates so the AP connects even when GameTest rotates the plot.
        var back = access.getOrientation().getSide(RelativeSide.BACK);
        var power = access.getBlockPos().relative(back);
        var drivePos = power.relative(back.getAxis().isVertical() ? Direction.EAST : Direction.UP);
        var level = helper.getLevel();
        level.setBlockAndUpdate(power, AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        level.setBlockAndUpdate(drivePos, AEBlocks.DRIVE.block().defaultBlockState());
        var drive = (DriveBlockEntity) level.getBlockEntity(drivePos);
        drive.getInternalInventory().setItemDirect(0, AEItems.ITEM_CELL_1K.stack());
        await(helper, () -> access.isActive() && access.getGrid() != null && drive.isPowered(), 100,
                "Wireless access point and ME drive did not power up", () -> {
                    var grid = access.getGrid();
                    var storage = grid.getStorageService();
                    helper.assertTrue(storage.getInventory().insert(BRICK_KEY, 1, Actionable.MODULATE,
                            IActionSource.empty()) == 1, "Powered ME drive did not accept a brick");
                    await(helper, () -> storage.getCachedInventory().get(BRICK_KEY) == 1, 20,
                            "ME inventory cache did not see the stored brick", () -> exercise(helper, access, grid));
                });
    }

    private static void await(GameTestHelper helper, BooleanSupplier ready, int ticks, String failure, Runnable next) {
        if (ready.getAsBoolean()) {
            next.run();
        } else if (ticks > 0) {
            helper.runAfterDelay(1, () -> await(helper, ready, ticks - 1, failure, next));
        } else {
            helper.fail(failure);
        }
    }

    private static void exercise(GameTestHelper helper, WirelessAccessPointBlockEntity access, IGrid grid) {
        try (var fixture = SurvivalPlayer.join(helper, "workshop-storage", new BlockPos(3, 1, 6))) {
            var player = fixture.player();
            var inventory = player.getInventory();
            var mallet = tool("mallet");
            player.setItemInHand(InteractionHand.MAIN_HAND, mallet);
            helper.assertTrue(PlayerMaterials.resolve(player).stock(Set.of(BRICKS)).getOrDefault(BRICKS, 0) == 0,
                    "Player could see remote stock before pairing");
            var target = access.getBlockPos();
            var face = access.getOrientation().getSide(RelativeSide.FRONT);
            var hit = new BlockHitResult(Vec3.atCenterOf(target).relative(face, .5), face, target, false);
            player.setShiftKeyDown(true);
            try {
                mallet.getItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
            } finally {
                player.setShiftKeyDown(false);
            }
            helper.assertTrue(PlayerMaterials.resolve(player).stock(Set.of(BRICKS)).getOrDefault(BRICKS, 0) == 1,
                    "Shift-use with the Mallet did not link the powered Wireless Access Point");
            Networks.forget(player);
            player.setItemInHand(InteractionHand.MAIN_HAND, tool("paintbrush"));
            helper.assertTrue(PlayerMaterials.resolve(player).stock(Set.of(BRICKS)).getOrDefault(BRICKS, 0) == 1,
                    "Link did not survive cache eviction and switching to a fresh Paintbrush");
            try (var recipient = SurvivalPlayer.join(helper, "workshop-guest", new BlockPos(4, 1, 6))) {
                var guest = recipient.player();
                guest.setItemInHand(InteractionHand.MAIN_HAND, mallet);
                helper.assertTrue(PlayerMaterials.resolve(guest).stock(Set.of(BRICKS)).getOrDefault(BRICKS, 0) == 0,
                        "An unlinked player inherited network access from the same Mallet");
            }
            ToolItem.setMode(player, "paint");

            var packItem = ResourceLocation.fromNamespaceAndPath("sophisticatedbackpacks", "backpack");
            var backpack = new ItemStack(BuiltInRegistries.ITEM.getOptional(packItem).orElseThrow());
            var pack = BackpackWrapper.fromStack(backpack).getInventoryHandler();
            var reserve = bricks(1);
            reserve.set(DataComponents.CUSTOM_NAME, Component.literal("Reserved provider brick"));
            helper.assertTrue(pack.insertItem(0, bricks(3), false).isEmpty()
                            && pack.insertItem(1, reserve.copy(), false).isEmpty(), "Backpack fixture stock was rejected");
            inventory.setItem(BACKPACK_SLOT, backpack);

            var shulker = new ItemStack(Blocks.SHULKER_BOX.asItem());
            shulker.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(bricks(2))));
            inventory.setItem(SHULKER_SLOT, shulker.copy());
            inventory.setItem(LOOSE_SLOT, bricks(2));
            helper.assertTrue(PlayerMaterials.resolve(player).stock(Set.of(BRICKS)).getOrDefault(BRICKS, 0) == 8,
                    "Targeted brick stock should include the network, backpack, shulker and loose supply");

            var selection = BrushService.dispatch(player,
                    new BrushPackets.Request("toggle", 0, null, helper.absolutePos(WALL), Direction.SOUTH));
            var settings = BrushSettings.defaults("paint", List.of(BRICKS), 71);
            var quote = BrushService.dispatch(player,
                    new BrushPackets.Request("update", selection.id(), settings, null, null));
            helper.assertTrue(quote.message().isEmpty() && quote.costs().equals(Map.of(BRICKS, 3, "minecraft:stone", -3))
                            && quote.stock().getOrDefault(BRICKS, 0) == 8, "Expected live stock across four holders: " + quote);
            assertStock(helper, grid, inventory, backpack, reserve, shulker, 1, 3, 2);
            assertWall(helper, Blocks.STONE);

            helper.assertTrue(BrushService.respond(player, new BrushPackets.Request("apply", quote.id(), null, null, null)) == null,
                    "Paintbrush did not commit the live provider payment");
            assertWall(helper, Blocks.BRICKS);
            assertStock(helper, grid, inventory, backpack, reserve, shulker, 0, 1, 2);
            helper.assertTrue(ItemStack.matches(inventory.getItem(LOOSE_SLOT), bricks(2)),
                    "Network and backpack payment changed the loose source");
            helper.assertTrue(inventory.countItem(Blocks.STONE.asItem()) == 3, "Paint did not refund three loose stone");

            helper.assertTrue("OK".equals(BuildService.replay(player, false)), "Undo failed after provider payment");
            assertWall(helper, Blocks.STONE);
            assertStock(helper, grid, inventory, backpack, reserve, shulker, 0, 1, 5);
            helper.assertTrue(inventory.countItem(Blocks.STONE.asItem()) == 0, "Undo failed to pay for restored stone");
            helper.succeed();
        }
    }

    private static void assertStock(GameTestHelper helper, IGrid grid, Inventory inventory, ItemStack backpack, ItemStack reserve,
                                    ItemStack shulker, long network, int packed, int loose) {
        helper.assertTrue(grid.getStorageService().getInventory().getAvailableStacks().get(BRICK_KEY) == network,
                "Unexpected ME drive balance");
        helper.assertTrue(inventory.getItem(BACKPACK_SLOT) == backpack, "Payment replaced the backpack");
        var pack = BackpackWrapper.fromStack(backpack).getInventoryHandler();
        helper.assertTrue(ItemStack.matches(pack.getStackInSlot(0), bricks(packed))
                        && ItemStack.matches(pack.getStackInSlot(1), reserve), "Unexpected backpack contents");
        helper.assertTrue(ItemStack.matches(inventory.getItem(SHULKER_SLOT), shulker), "Payment changed the shulker");
        helper.assertTrue(inventory.countItem(Blocks.BRICKS.asItem()) == loose, "Unexpected loose brick balance");
    }

    private static ItemStack bricks(int count) {
        return new ItemStack(Blocks.BRICKS.asItem(), count);
    }

    private static ItemStack tool(String name) {
        var key = ResourceLocation.fromNamespaceAndPath(ToolItem.MOD_ID, name);
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(key).orElseThrow());
    }

    private static void assertWall(GameTestHelper helper, Block block) {
        for (var pos : List.of(WALL.west(), WALL, WALL.east())) helper.assertBlockPresent(block, pos);
    }
}
*///?}
