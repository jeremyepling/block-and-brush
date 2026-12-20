//? if neoforge {
package net.j40climb.mallet.storage;

import appeng.api.config.Actionable;
import appeng.api.implementations.blockentities.IWirelessAccessPoint;
import appeng.api.networking.IGrid;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.storage.StorageHelper;
import java.util.HashMap;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;

final class AppliedNetwork {
    static boolean target(Object entity) { return entity instanceof IWirelessAccessPoint; }

    private static boolean covers(ServerPlayer player, IWirelessAccessPoint point) {
        var location = point.getLocation();
        var pos = location.getPos();
        double range = point.getRange();
        return point.isActive() && location.getLevel() == player.level()
                && player.distanceToSqr(pos.getX(), pos.getY(), pos.getZ()) < range * range;
    }

    private static IGrid resolve(ServerPlayer player, GlobalPos target) {
        ServerLevel level = player.level();
        var linkedLevel = level.getServer().getLevel(target.dimension());
        // Never load an access point chunk for a preview.
        //? if >=26.1 {
        long chunk = ChunkPos.pack(target.pos());
        //?} else {
        /*long chunk = ChunkPos.asLong(target.pos());
        *///?}
        if (linkedLevel == null || !linkedLevel.getChunkSource().isPositionTicking(chunk)
                || !(linkedLevel.getBlockEntity(target.pos()) instanceof IWirelessAccessPoint linked)) return null;
        var grid = linked.getGrid();
        if (grid == null || !grid.getEnergyService().isNetworkPowered()) return null;
        if (covers(player, linked)) return grid;
        for (var type : grid.getMachineClasses()) {
            if (!IWirelessAccessPoint.class.isAssignableFrom(type)) continue;
            for (var point : grid.getMachines(type.asSubclass(IWirelessAccessPoint.class))) {
                if (covers(player, point)) return grid;
            }
        }
        return null;
    }

    static InventorySource open(ServerPlayer player, ItemStack tool, GlobalPos target) {
        if (target == null) return null;
        var grid = resolve(player, target);
        if (grid == null) return null;
        var actor = IActionSource.ofPlayer(player);
        var storage = grid.getStorageService();
        return new WithdrawalSource(player, grid, () -> {
            var stock = new HashMap<String,Integer>();
            for (var entry : storage.getCachedInventory()) {
                if (entry.getLongValue() <= 0 || !(entry.getKey() instanceof AEItemKey key)
                        || !(key.getItem() instanceof BlockItem block) || !key.equals(AEItemKey.of(block))) continue;
                String id = BuiltInRegistries.ITEM.getKey(block).toString();
                if (id.length() <= 80) stock.put(id, (int) Math.min(Integer.MAX_VALUE, entry.getLongValue()));
            }
            return stock;
        }, (sample, request, simulate, progress) -> {
            if (player.getMainHandItem() != tool || !target.equals(Links.load(player).applied())
                    || resolve(player, target) != grid) return 0;
            return StorageHelper.poweredExtraction(grid.getEnergyService(), storage.getInventory(),
                    AEItemKey.of(sample), request, actor, simulate ? Actionable.SIMULATE : Actionable.MODULATE);
        });
    }
}
//?}
