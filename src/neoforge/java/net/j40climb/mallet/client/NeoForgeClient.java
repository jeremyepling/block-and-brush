package net.j40climb.mallet.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.common.NeoForge;

public final class NeoForgeClient {
    public static void init(IEventBus bus) {
        //? if >=26.1 {
        var category = new KeyMapping.Category(MalletWheelInput.CATEGORY_ID);
        //?} else {
        /*var category = MalletWheelInput.LEGACY_CATEGORY;
        *///?}
        //? if <26.3 {
        var type = InputConstants.Type.KEYSYM;
        //?} else {
        /*var type = InputConstants.Type.KEYBOARD;
        *///?}
        var key = new KeyMapping(MalletWheelInput.KEY_NAME, KeyConflictContext.IN_GAME, type,
                MalletWheelInput.DEFAULT_KEY, category);
        bus.addListener((RegisterKeyMappingsEvent event) -> {
            //? if >=26.1 {
            event.registerCategory(category);
            //?}
            event.register(key);
        });
        var wheel = new MalletWheelInput(key);
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> wheel.tick(Minecraft.getInstance()));
    }

    private NeoForgeClient() {}
}
