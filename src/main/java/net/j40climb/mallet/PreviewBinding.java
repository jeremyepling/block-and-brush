package net.j40climb.mallet;

import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;

/** Server quote shared by both tools. The physical stack, not its item type, owns the offer. */
record PreviewBinding<T>(long revision, UUID owner, String dimension, int slot, T stack, boolean creative) {
    static PreviewBinding<net.minecraft.world.item.ItemStack> capture(ServerPlayer player, long revision) {
        //? if >=26.1 {
        int slot = player.getInventory().getSelectedSlot();
        //?} else {
        /*int slot = player.getInventory().selected;
        *///?}
        return new PreviewBinding<>(revision,player.getUUID(),player.level().dimension().identifier().toString(),
                slot,player.getMainHandItem(),player.isCreative());
    }

    boolean valid(ServerPlayer player, long id) {
        return matches(capture(player,id),player.isAlive() && !player.isSpectator() && player.getAbilities().mayBuild);
    }

    boolean matches(PreviewBinding<?> current, boolean permitted) {
        return permitted && revision > 0 && revision == current.revision && owner.equals(current.owner)
                && dimension.equals(current.dimension) && slot == current.slot
                && stack == current.stack && creative == current.creative;
    }
}
