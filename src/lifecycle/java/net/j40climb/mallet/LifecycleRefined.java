//? if <=26.1.2 {
package net.j40climb.mallet;

import com.refinedmods.refinedstorage.api.core.Action;
import com.refinedmods.refinedstorage.api.network.node.GraphNetworkComponent;
import com.refinedmods.refinedstorage.api.network.storage.StorageNetworkComponent;
import com.refinedmods.refinedstorage.common.api.storage.PlayerActor;
import com.refinedmods.refinedstorage.common.api.support.network.item.NetworkItemPlayerValidator;
import com.refinedmods.refinedstorage.common.api.support.network.item.NetworkItemTargetBlockEntity;
import com.refinedmods.refinedstorage.common.support.AbstractDirectionalBlock;
import com.refinedmods.refinedstorage.common.support.resource.ItemResource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;

record LifecycleRefined(ServerPlayer player, BlockPos target) implements LifecycleProviders.Network {
    private static final ItemResource KEY = new ItemResource(Items.EMERALD_BLOCK);

    public String material() { return "minecraft:emerald_block"; }
    public Direction face() { return Direction.SOUTH; }

    private static BlockState block(String path) {
        return BuiltInRegistries.BLOCK.getOptional(Identifier.fromNamespaceAndPath("refinedstorage", path))
                .orElseThrow().defaultBlockState();
    }

    public void build() {
        var level = player.level();
        level.setBlockAndUpdate(target, block("creative_controller"));
        var transmitter = block("wireless_transmitter");
        var side = AbstractDirectionalBlock.tryExtractDirection(transmitter).getOpposite();
        level.setBlockAndUpdate(target.relative(side), transmitter);
        level.setBlockAndUpdate(side.getAxis() == Direction.Axis.X ? target.above() : target.west(),
                block("1k_storage_block"));
    }

    private NetworkItemTargetBlockEntity controller() {
        return (NetworkItemTargetBlockEntity) player.level().getBlockEntity(target);
    }

    private StorageNetworkComponent storage() {
        return controller().getNetworkForItem().getComponent(StorageNetworkComponent.class);
    }

    public boolean ready() {
        var controller = controller();
        if (controller == null || controller.getNetworkForItem() == null) return false;
        var graph = controller.getNetworkForItem().getComponent(GraphNetworkComponent.class);
        var location = new NetworkItemPlayerValidator.PlayerCoordinates(player.level().dimension(), player.position());
        return graph.getContainers(NetworkItemPlayerValidator.class).stream().anyMatch(node -> node.isValid(location))
                && storage().insert(KEY, 1, Action.SIMULATE, new PlayerActor(player)) == 1;
    }

    public long insert(int count) {
        return storage().insert(KEY, count, Action.EXECUTE, new PlayerActor(player));
    }

    public long balance() { return storage().get(KEY); }
}
//?}
