package net.j40climb.mallet;

//? if neoforge {
@net.neoforged.fml.common.EventBusSubscriber(modid = ToolItem.MOD_ID)
public final class LifecycleLoader {
    @net.neoforged.bus.api.SubscribeEvent
    public static void tick(net.neoforged.neoforge.event.tick.ServerTickEvent.Post event) {
        StorageLifecycle.tick(event.getServer());
    }
}
//?} else {
/*public final class LifecycleLoader implements net.fabricmc.api.ModInitializer {
    @Override public void onInitialize() {
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(StorageLifecycle::tick);
    }
}
*///?}
