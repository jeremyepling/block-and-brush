package net.j40climb.mallet.client;

import net.j40climb.mallet.ToolItem;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid = ToolItem.MOD_ID, value = Dist.CLIENT)
public final class PlaytestLoader {
    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        BrushPlaytest.tick(Minecraft.getInstance());
    }

    static String version(String id) {
        return ModList.get().getModContainerById(id)
                .orElseThrow(() -> new AssertionError("Missing mod " + id)).getModInfo().getVersion().toString();
    }
}
