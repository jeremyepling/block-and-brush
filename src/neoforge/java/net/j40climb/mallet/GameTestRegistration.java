package net.j40climb.mallet;

import java.util.Arrays;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;

//? if >=26.1 {
@EventBusSubscriber(modid = ToolItem.MOD_ID)
//?} else {
/*@EventBusSubscriber(modid = ToolItem.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
*///?}
public final class GameTestRegistration {
    @SubscribeEvent
    public static void register(RegisterGameTestsEvent event) {
        var namespaces = System.getProperty("neoforge.enabledGameTestNamespaces", "").split(",");
        if (!Arrays.asList(namespaces).contains(ToolItem.MOD_ID)) return;
        //? if >=26.1 {
        MalletTests.registerTests(event);
        //?} else {
        /*event.register(LegacyGameTests.class);
        *///?}
    }
}
