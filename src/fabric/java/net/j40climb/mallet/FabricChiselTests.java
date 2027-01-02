package net.j40climb.mallet;

//? if >=26.1.2 {
import net.fabricmc.fabric.api.event.registry.DynamicRegistrySetupCallback;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
//?}

public final class FabricChiselTests {
    public static void register() {
        if (System.getProperty("fabric-api.gametest") == null) return;
        //? if >=26.1.2 {
        var id = Identifier.fromNamespaceAndPath(ToolItem.MOD_ID, "survival_chisel");
        Registry.register(BuiltInRegistries.TEST_FUNCTION, id, ChiselTests::run);
        var materials = Identifier.fromNamespaceAndPath(ToolItem.MOD_ID, "survival_material_freedom");
        Registry.register(BuiltInRegistries.TEST_FUNCTION, materials, MaterialFreedomTests::run);
        var barrel = Identifier.fromNamespaceAndPath(ToolItem.MOD_ID, "survival_barrel_viewers");
        Registry.register(BuiltInRegistries.TEST_FUNCTION, barrel, BarrelViewerTests::run);
        var creativeTools = Identifier.fromNamespaceAndPath(ToolItem.MOD_ID, "survival_creative_tools");
        Registry.register(BuiltInRegistries.TEST_FUNCTION, creativeTools, CreativeToolTests::run);
        var cases = new java.util.ArrayList<>(java.util.List.of(id, materials, barrel, creativeTools));
        var obstructions = Identifier.fromNamespaceAndPath(ToolItem.MOD_ID, "survival_mallet_obstructions");
        Registry.register(BuiltInRegistries.TEST_FUNCTION, obstructions, MalletObstructionTests::run);
        cases.add(obstructions);
        StorageCases.tests().forEach((name, run) -> {
            var test = Identifier.fromNamespaceAndPath(ToolItem.MOD_ID, name);
            Registry.register(BuiltInRegistries.TEST_FUNCTION, test, run);
            cases.add(test);
        });
        DynamicRegistrySetupCallback.EVENT.register(registries ->
                registries.getOptional(Registries.TEST_INSTANCE).ifPresent(instances -> {
                    Holder<TestEnvironmentDefinition<?>> environment = Registry.registerForHolder(
                            registries.getOptional(Registries.TEST_ENVIRONMENT).orElseThrow(), id,
                            (TestEnvironmentDefinition<?>) new TestEnvironmentDefinition.AllOf());
                    var plot = Identifier.fromNamespaceAndPath("fabric-gametest-api-v1", "empty");
                    for (var test : cases)
                        Registry.register(instances, test, new FunctionGameTestInstance(
                                ResourceKey.create(Registries.TEST_FUNCTION, test),
                                new TestData<>(environment, plot, 100, 0, true)));
                }));
        //?} else {
        /*net.minecraft.gametest.framework.GameTestRegistry.register(LegacyGameTests.class);
        *///?}
    }
}
