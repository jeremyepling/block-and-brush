package net.j40climb.mallet.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
//? if >=26.1 {
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
//?} else {
/*import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
*///?}
import net.j40climb.mallet.client.camera.ArchitectsCamera;
import net.minecraft.client.KeyMapping;

public final class FabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        net.j40climb.mallet.BrushNetwork.initClient();
        int undoKey = com.mojang.blaze3d.platform.InputConstants.KEY_U;
        //? if >=26.1 {
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(MalletHud.ID, MalletHud::draw);
        var category = KeyMapping.Category.register(MalletWheelInput.CATEGORY_ID);
        var key = KeyMappingHelper.registerKeyMapping(
                new KeyMapping(MalletWheelInput.KEY_NAME, MalletWheelInput.DEFAULT_KEY, category));
        var cycle = KeyMappingHelper.registerKeyMapping(
                new KeyMapping(MalletWheelInput.CYCLE_CAMERA, MalletWheelInput.DEFAULT_CYCLE_CAMERA, category));
        var axis = KeyMappingHelper.registerKeyMapping(
                new KeyMapping(WorkshopTarget.AXIS, WorkshopTarget.DEFAULT_AXIS, category));
        var rectangle = KeyMappingHelper.registerKeyMapping(
                new KeyMapping(WorkshopTarget.RECTANGLE, WorkshopTarget.DEFAULT_RECTANGLE, category));
        var undo = KeyMappingHelper.registerKeyMapping(
                new KeyMapping(MalletWheelInput.UNDO, undoKey, category));
        var edit = KeyMappingHelper.registerKeyMapping(
                new KeyMapping(BrushClient.EDIT, BrushClient.DEFAULT_EDIT, category));
        //?} else {
        /*net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback.EVENT.register(MalletHud::draw);
        var key = KeyBindingHelper.registerKeyBinding(
                new KeyMapping(MalletWheelInput.KEY_NAME, MalletWheelInput.DEFAULT_KEY, MalletWheelInput.LEGACY_CATEGORY));
        var cycle = KeyBindingHelper.registerKeyBinding(new KeyMapping(MalletWheelInput.CYCLE_CAMERA,
                MalletWheelInput.DEFAULT_CYCLE_CAMERA, MalletWheelInput.LEGACY_CATEGORY));
        var axis = KeyBindingHelper.registerKeyBinding(
                new KeyMapping(WorkshopTarget.AXIS, WorkshopTarget.DEFAULT_AXIS, MalletWheelInput.LEGACY_CATEGORY));
        var rectangle = KeyBindingHelper.registerKeyBinding(
                new KeyMapping(WorkshopTarget.RECTANGLE, WorkshopTarget.DEFAULT_RECTANGLE, MalletWheelInput.LEGACY_CATEGORY));
        var undo = KeyBindingHelper.registerKeyBinding(
                new KeyMapping(MalletWheelInput.UNDO, undoKey, MalletWheelInput.LEGACY_CATEGORY));
        var edit = KeyBindingHelper.registerKeyBinding(
                new KeyMapping(BrushClient.EDIT, BrushClient.DEFAULT_EDIT, MalletWheelInput.LEGACY_CATEGORY));
        *///?}
        ArchitectsCamera.setCycleKey(cycle);
        WorkshopTarget.bindAdjustment(axis);
        WorkshopTarget.bindRectangle(rectangle);
        ClientTickEvents.END_CLIENT_TICK.register(new MalletWheelInput(key, undo)::tick);
        ClientTickEvents.END_CLIENT_TICK.register(client -> BrushClient.tick(client, edit));
    }
}
