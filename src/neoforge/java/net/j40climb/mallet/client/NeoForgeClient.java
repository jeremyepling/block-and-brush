package net.j40climb.mallet.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.j40climb.mallet.client.camera.ArchitectsCamera;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
//? if <26.4 {
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
//?} else {
/*import net.neoforged.neoforge.client.event.RegisterHudLayersEvent;
*///?}
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.common.NeoForge;

public final class NeoForgeClient {
    public static void init(IEventBus bus) {
        net.j40climb.mallet.BrushNetwork.initClient(bus);
        //? if <26.1 {
        /*NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Pre event) -> {
            if (net.neoforged.neoforge.client.gui.VanillaGuiLayers.CROSSHAIR.equals(event.getName())
                    && WorkshopTarget.rectangle().dragHandle(Minecraft.getInstance()) != null)
                event.setCanceled(true);
        });
        *///?}
        //? if <26.4 {
        bus.addListener((RegisterGuiLayersEvent event) -> event.registerAboveAll(MalletHud.ID, MalletHud::draw));
        //?} else {
        /*bus.addListener((RegisterHudLayersEvent event) -> event.registerAboveAll(MalletHud.ID, MalletHud::draw));
        *///?}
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
        var cycle = new KeyMapping(MalletWheelInput.CYCLE_CAMERA, KeyConflictContext.IN_GAME, type,
                MalletWheelInput.DEFAULT_CYCLE_CAMERA, category);
        ArchitectsCamera.setCycleKey(cycle);
        var axis = new KeyMapping(WorkshopTarget.AXIS, KeyConflictContext.IN_GAME, type,
                WorkshopTarget.DEFAULT_AXIS, category);
        WorkshopTarget.bindAdjustment(axis);
        var rectangle = new KeyMapping(WorkshopTarget.RECTANGLE, KeyConflictContext.IN_GAME, type,
                WorkshopTarget.DEFAULT_RECTANGLE, category);
        WorkshopTarget.bindRectangle(rectangle);
        var undo = new KeyMapping(MalletWheelInput.UNDO, KeyConflictContext.IN_GAME, type,
                InputConstants.KEY_U, category);
        var edit = new KeyMapping(BrushClient.EDIT, KeyConflictContext.IN_GAME, type,
                BrushClient.DEFAULT_EDIT, category);
        bus.addListener((RegisterKeyMappingsEvent event) -> {
            //? if >=26.1 {
            event.registerCategory(category);
            //?}
            event.register(key);
            event.register(cycle);
            event.register(edit);
            event.register(undo);
            event.register(axis);
            event.register(rectangle);
        });
        var wheel = new MalletWheelInput(key, undo);
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> wheel.tick(Minecraft.getInstance()));
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> BrushClient.tick(Minecraft.getInstance(), edit));
    }

    private NeoForgeClient() {}
}
