//? if neoforge {
package net.j40climb.mallet;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.orientation.RelativeSide;
import appeng.api.stacks.AEItemKey;
import appeng.blockentity.networking.WirelessAccessPointBlockEntity;
import appeng.blockentity.storage.DriveBlockEntity;
import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;

record LifecycleAe(ServerPlayer player, BlockPos target) implements LifecycleProviders.Network {
    private static final AEItemKey KEY = AEItemKey.of(Items.GOLD_BLOCK);

    public String material() { return "minecraft:gold_block"; }

    private WirelessAccessPointBlockEntity access() {
        return (WirelessAccessPointBlockEntity) player.level().getBlockEntity(target);
    }

    public Direction face() {
        return access().getOrientation().getSide(RelativeSide.FRONT);
    }

    private BlockPos drivePos() {
        var back = access().getOrientation().getSide(RelativeSide.BACK);
        return target.relative(back).relative(back.getAxis().isVertical() ? Direction.EAST : Direction.UP);
    }

    public void build() {
        var level = player.level();
        level.setBlockAndUpdate(target, AEBlocks.WIRELESS_ACCESS_POINT.block().defaultBlockState());
        var power = target.relative(access().getOrientation().getSide(RelativeSide.BACK));
        level.setBlockAndUpdate(power, AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        level.setBlockAndUpdate(drivePos(), AEBlocks.DRIVE.block().defaultBlockState());
        var drive = (DriveBlockEntity) level.getBlockEntity(drivePos());
        drive.getInternalInventory().setItemDirect(0, AEItems.ITEM_CELL_1K.stack());
    }

    public boolean ready() {
        var point = access();
        return point != null && point.isActive() && point.getGrid() != null
                && player.level().getBlockEntity(drivePos()) instanceof DriveBlockEntity drive && drive.isPowered()
                && point.getGrid().getStorageService().getInventory()
                    .insert(KEY, 1, Actionable.SIMULATE, IActionSource.empty()) == 1;
    }

    public long insert(int count) {
        return access().getGrid().getStorageService().getInventory()
                .insert(KEY, count, Actionable.MODULATE, IActionSource.empty());
    }

    public long balance() {
        return access().getGrid().getStorageService().getInventory().getAvailableStacks().get(KEY);
    }
}
//?}
