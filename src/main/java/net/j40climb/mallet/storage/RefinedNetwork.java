//? if <=26.1.2 {
package net.j40climb.mallet.storage;

import com.refinedmods.refinedstorage.api.core.Action;
import com.refinedmods.refinedstorage.api.network.Network;
import com.refinedmods.refinedstorage.api.network.storage.StorageNetworkComponent;
import com.refinedmods.refinedstorage.common.api.RefinedStorageApi;
import com.refinedmods.refinedstorage.common.api.security.SecurityHelper;
import com.refinedmods.refinedstorage.common.api.storage.PlayerActor;
import com.refinedmods.refinedstorage.common.api.support.network.item.NetworkItemTargetBlockEntity;
import com.refinedmods.refinedstorage.common.support.resource.ItemResource;
import net.minecraft.core.registries.BuiltInRegistries;
//? if <=1.21.1 {
/*import net.minecraft.resources.ResourceLocation;
*///?} else {
import net.minecraft.resources.Identifier;
//?}
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.GlobalPos;

import java.util.HashMap;

public final class RefinedNetwork {
    private static final RefinedStorageApi API = RefinedStorageApi.INSTANCE;

    private RefinedNetwork() {}

    static boolean target(Object entity) { return entity instanceof NetworkItemTargetBlockEntity; }

    static InventorySource open(ServerPlayer player, ItemStack tool, GlobalPos target) {
        if (target == null) return null;
        Network network = resolve(player, tool, target);
        if (network == null) return null;

        var storage = network.getComponent(StorageNetworkComponent.class);
        var actor = new PlayerActor(player);
        return new WithdrawalSource(player, network, () -> {
            var stock = new HashMap<String, Integer>();
            // Use RS's aggregated balances. A nonempty patch is a distinct key, even for the same block.
            for (var entry : storage.getAll()) {
                if (entry.amount() <= 0 || !(entry.resource() instanceof ItemResource key)
                        || !(key.item() instanceof BlockItem item) || !key.components().isEmpty()) continue;
                String id = BuiltInRegistries.ITEM.getKey(item).toString();
                if (id.length() <= 80) stock.put(id, (int) Math.min(Integer.MAX_VALUE, entry.amount()));
            }
            return stock;
        }, (sample, request, simulate, progress) -> {
            // RS snapshots the link and coordinates. World callbacks can move the player or change access.
            if (request <= 0 || resolve(player, tool, target) != network) return 0;
            return storage.extract(new ItemResource(sample.getItem()), request,
                    simulate ? Action.SIMULATE : Action.EXECUTE, actor);
        });
    }

    private static Network resolve(ServerPlayer player, ItemStack tool, GlobalPos target) {
        var helper = API.getNetworkItemHelper();
        if (player.getMainHandItem() != tool || !target.equals(Links.load(player).refined())) return null;
        // The native context reads its target from the stack and its active slot from the player.
        // Use a disposable copy so giving someone the tool never transfers the player's link.
        var hand = InteractionHand.MAIN_HAND;
        var link = tool.copy();
        link.set(com.refinedmods.refinedstorage.common.content.DataComponents.INSTANCE.getNetworkLocation(), target);
        //? if <=1.21.1 {
        /*var slot = API.createInventorySlotReference(player, hand);
        *///?} else {
        var slot = API.createPlayerInventorySlotReference(player, hand);
        //?}
        var context = helper.createContext(link, player, slot);
        if (!context.isActive()) return null;
        Network network = context.resolveNetwork().orElse(null);
        if (network == null) return null;

        var permissions = API.getPermissionRegistry();
        //? if <=1.21.1 {
        /*var open = permissions.get(ResourceLocation.fromNamespaceAndPath("refinedstorage", "open"));
        var extract = permissions.get(ResourceLocation.fromNamespaceAndPath("refinedstorage", "extract"));
        *///?} else {
        var open = permissions.get(Identifier.fromNamespaceAndPath("refinedstorage", "open"));
        var extract = permissions.get(Identifier.fromNamespaceAndPath("refinedstorage", "extract"));
        //?}
        if (open.isEmpty() || extract.isEmpty() || !SecurityHelper.isAllowed(player, open.get(), network)
                || !SecurityHelper.isAllowed(player, extract.get(), network)) return null;
        return network;
    }
}
//?}
