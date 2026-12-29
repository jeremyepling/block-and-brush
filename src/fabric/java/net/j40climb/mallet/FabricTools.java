package net.j40climb.mallet;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
//? if >=26.1 {
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
//?} else {
/*import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
*///?}
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;

import java.util.ArrayList;

public final class FabricTools implements ModInitializer {
    @Override
    public void onInitialize() {
        net.j40climb.mallet.storage.RecoveryReceipts.register();
        net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents.AFTER_RESPAWN.register(
                (oldPlayer, player, alive) -> ToolItem.leaveLevel(oldPlayer));
        net.j40climb.mallet.storage.Networks.initialize(net.fabricmc.loader.api.FabricLoader.getInstance()::isModLoaded);
        BrushTransport.init();
        if (System.getProperty("fabric-api.gametest") != null) FabricChiselTests.register();
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(server ->
                server.getPlayerList().getPlayers().forEach(ToolItem::tick));
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.DISCONNECT.register(
                (handler, server) -> ToolItem.leaveLevel(handler.player));
        // A return trip can restore the same dimension and held stack before another brush request.
        //? if >=26.1 {
        net.fabricmc.fabric.api.entity.event.v1.ServerEntityLevelChangeEvents.AFTER_PLAYER_CHANGE_LEVEL
        //?} else {
        /*net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD
        *///?}
                .register((player, from, to) -> ToolItem.leaveLevel(player));
        Registry.register(BuiltInRegistries.RECIPE_SERIALIZER,
                Identifier.fromNamespaceAndPath(ToolItem.MOD_ID, BrushUpgradeRecipe.ID), BrushUpgradeRecipe.SERIALIZER);
        var items = new ArrayList<Item>();
        ToolItem.register((path, factory) -> {
            var key = ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(ToolItem.MOD_ID, path));
            var properties = new Item.Properties();
            //? if >=26.1 {
            properties.setId(key);
            //?}
            var item = Registry.register(BuiltInRegistries.ITEM, key, factory.apply(properties));
            if (WorkshopCreativeTab.visible(item)) items.add(item);
        });
        //? if >=26.1 {
        var tabBuilder = FabricCreativeModeTab.builder();
        //?} else {
        /*var tabBuilder = FabricItemGroup.builder();
        *///?}
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, WorkshopCreativeTab.ID,
                WorkshopCreativeTab.build(tabBuilder, output -> items.forEach(output::accept)));
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES)
                .register(output -> items.forEach(output::accept));
        CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> ToolItem.commands(dispatcher));
    }
}
