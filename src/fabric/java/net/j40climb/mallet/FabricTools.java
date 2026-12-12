package net.j40climb.mallet;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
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
        BrushTransport.init();
        var items = new ArrayList<ToolItem>();
        ToolItem.register((path, factory) -> {
            var key = ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(ToolItem.MOD_ID, path));
            var properties = new Item.Properties();
            //? if >=26.1 {
            properties.setId(key);
            //?}
            items.add(Registry.register(BuiltInRegistries.ITEM, key, factory.apply(properties)));
        });
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES)
                .register(output -> items.forEach(output::accept));
        CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> ToolItem.commands(dispatcher));
    }
}
