package net.j40climb.mallet.storage;

import net.minecraft.server.level.ServerPlayer;
//? if has_sophisticated_backpacks {
import net.neoforged.fml.ModList;
//?}

import java.util.List;

public final class SophisticatedPacks {
    private SophisticatedPacks() {}

    public static List<InventorySource> sources(ServerPlayer player) {
        //? if has_sophisticated_backpacks {
        if (ModList.get().isLoaded("sophisticatedbackpacks")) {
            return SophisticatedBackpackAccess.sources(player);
        }
        //?}
        return List.of();
    }
}
