package net.j40climb.mallet.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;

public final class PlaytestLoader implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(BrushPlaytest::tick);
    }

    static String version(String id) {
        return FabricLoader.getInstance().getModContainer(id)
                .orElseThrow(() -> new AssertionError("Missing mod " + id)).getMetadata().getVersion().getFriendlyString();
    }
}
