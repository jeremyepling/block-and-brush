package net.j40climb.mallet;

import net.j40climb.mallet.client.NeoForgeClient;
import net.minecraft.world.item.CreativeModeTabs;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(ToolItem.MOD_ID)
public final class NeoForgeTools {
    public NeoForgeTools(IEventBus bus) {
        var items = DeferredRegister.createItems(ToolItem.MOD_ID);
        ToolItem.register(items::registerItem);
        items.register(bus);
        bus.addListener((BuildCreativeModeTabContentsEvent event) -> {
            if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
                items.getEntries().forEach(item -> event.accept(item.get()));
            }
        });
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> ToolItem.commands(event.getDispatcher()));
        BrushTransport.init(bus);
        MalletTests.register(bus);
        if (FMLLoader.getCurrent().getDist().isClient()) NeoForgeClient.init(bus);
    }
}
