package net.j40climb.mallet.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
//? if >=26.1 {
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
//?} else {
/*import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
*///?}
import net.minecraft.client.KeyMapping;

public final class FabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        net.j40climb.mallet.BrushNetwork.initClient();
        //? if >=26.1 {
        var category = KeyMapping.Category.register(MalletWheelInput.CATEGORY_ID);
        var key = KeyMappingHelper.registerKeyMapping(
                new KeyMapping(MalletWheelInput.KEY_NAME, MalletWheelInput.DEFAULT_KEY, category));
        var edit = KeyMappingHelper.registerKeyMapping(
                new KeyMapping(BrushClient.EDIT, BrushClient.DEFAULT_EDIT, category));
        //?} else {
        /*net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin.register(
                context -> context.addModels(LegacyToolIcons.MODELS.values()));
        var key = KeyBindingHelper.registerKeyBinding(
                new KeyMapping(MalletWheelInput.KEY_NAME, MalletWheelInput.DEFAULT_KEY, MalletWheelInput.LEGACY_CATEGORY));
        var edit = KeyBindingHelper.registerKeyBinding(
                new KeyMapping(BrushClient.EDIT, BrushClient.DEFAULT_EDIT, MalletWheelInput.LEGACY_CATEGORY));
        *///?}
        ClientTickEvents.END_CLIENT_TICK.register(new MalletWheelInput(key)::tick);
        ClientTickEvents.END_CLIENT_TICK.register(client -> BrushClient.tick(client, edit));
    }

    //? if <26.1 {
    /*public static net.minecraft.client.resources.model.BakedModel toolIcon(net.minecraft.resources.Identifier id) {
        var manager = net.minecraft.client.Minecraft.getInstance().getModelManager();
        return ((net.fabricmc.fabric.api.client.model.loading.v1.FabricBakedModelManager) manager).getModel(id);
    }
    *///?}
}
