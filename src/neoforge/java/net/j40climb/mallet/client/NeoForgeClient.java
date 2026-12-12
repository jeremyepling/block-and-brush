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
        net.j40climb.mallet.BrushNetwork.initClient(bus);
        //? if >=26.1 {
        var category = new KeyMapping.Category(MalletWheelInput.CATEGORY_ID);
        //?} else {
        /*bus.addListener((net.neoforged.neoforge.client.event.ModelEvent.RegisterAdditional event) ->
                LegacyToolIcons.MODELS.values().forEach(id -> event.register(
                        net.minecraft.client.resources.model.ModelResourceLocation.standalone(id))));
        var category = MalletWheelInput.LEGACY_CATEGORY;
        *///?}
        //? if <26.3 {
        var type = InputConstants.Type.KEYSYM;
        //?} else {
        /*var type = InputConstants.Type.KEYBOARD;
        *///?}
        var key = new KeyMapping(MalletWheelInput.KEY_NAME, KeyConflictContext.IN_GAME, type,
                MalletWheelInput.DEFAULT_KEY, category);
        var edit = new KeyMapping(BrushClient.EDIT, KeyConflictContext.IN_GAME, type,
                BrushClient.DEFAULT_EDIT, category);
        bus.addListener((RegisterKeyMappingsEvent event) -> {
            //? if >=26.1 {
            event.registerCategory(category);
            //?}
            event.register(key);
            event.register(edit);
        });
        var wheel = new MalletWheelInput(key);
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> wheel.tick(Minecraft.getInstance()));
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> BrushClient.tick(Minecraft.getInstance(), edit));
    }

    //? if <26.1 {
    /*public static net.minecraft.client.resources.model.BakedModel toolIcon(net.minecraft.resources.Identifier id) {
        return Minecraft.getInstance().getModelManager().getModel(
                net.minecraft.client.resources.model.ModelResourceLocation.standalone(id));
    }
    *///?}

    private NeoForgeClient() {}
}
