package net.j40climb.mallet;

import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;

/** All Workshop tools bind a server offer to the exact physical stack. */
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

    /** A draft may span many preview revisions, but only while the same tool stays equipped. */
    boolean stillHeld(ServerPlayer player) {
        return valid(player,revision);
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
