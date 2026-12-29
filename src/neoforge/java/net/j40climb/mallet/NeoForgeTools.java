package net.j40climb.mallet;

import net.j40climb.mallet.client.NeoForgeClient;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(ToolItem.MOD_ID)
public final class NeoForgeTools {
    public NeoForgeTools(IEventBus bus) {
        net.j40climb.mallet.storage.RecoveryReceipts.register(bus);
        NeoForge.EVENT_BUS.addListener((PlayerEvent.Clone event) -> {
            if (event.getOriginal() instanceof ServerPlayer player) ToolItem.leaveLevel(player);
        });
        var items = DeferredRegister.createItems(ToolItem.MOD_ID);
        ToolItem.register(items::registerItem);
        items.register(bus);
        java.util.function.Consumer<CreativeModeTab.Output> showTools = output ->
                items.getEntries().stream().map(item -> item.get())
                        .filter(WorkshopCreativeTab::visible).forEach(output::accept);
        var tabs = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ToolItem.MOD_ID);
        tabs.register(WorkshopCreativeTab.ID.getPath(), () ->
                WorkshopCreativeTab.build(CreativeModeTab.builder(), showTools));
        tabs.register(bus);
        var serializers = DeferredRegister.create(Registries.RECIPE_SERIALIZER, ToolItem.MOD_ID);
        serializers.register(BrushUpgradeRecipe.ID, () -> BrushUpgradeRecipe.SERIALIZER);
        serializers.register(bus);
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) ToolItem.leaveLevel(player);
        });
        bus.addListener((BuildCreativeModeTabContentsEvent event) -> {
            if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
                showTools.accept(event);
            }
        });
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> ToolItem.commands(event.getDispatcher()));
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.tick.PlayerTickEvent.Post event) -> {
            if (event.getEntity() instanceof ServerPlayer player) ToolItem.tick(player);
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) CameraGrant.join(player);
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) ToolItem.leaveLevel(player);
        });
        bus.addListener((net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent event) ->
                event.enqueueWork(() -> net.j40climb.mallet.storage.Networks.initialize(
                        net.neoforged.fml.ModList.get()::isLoaded)));
        BrushTransport.init(bus);
        MalletTests.register(bus);
        if (FMLLoader.getCurrent().getDist().isClient()) NeoForgeClient.init(bus);
    }
}
