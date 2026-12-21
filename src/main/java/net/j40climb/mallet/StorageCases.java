package net.j40climb.mallet;

import com.mojang.logging.LogUtils;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.gametest.framework.GameTestHelper;

final class StorageCases {
    static Map<String, Consumer<GameTestHelper>> tests() {
        for (String id : List.of("ae2", "guideme", "refinedstorage", "sophisticatedbackpacks", "sophisticatedcore", "curios")) {
            //? if neoforge {
            var version = net.neoforged.fml.ModList.get().getModContainerById(id)
                    .map(mod -> mod.getModInfo().getVersion().toString());
            //?} else {
            /*var version = net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer(id)
                    .map(mod -> mod.getMetadata().getVersion().getFriendlyString());
            *///?}
            LogUtils.getLogger().info("Block & Brush storage mod {}={}", id, version.orElse("absent"));
        }
        Map<String, Consumer<GameTestHelper>> tests = new LinkedHashMap<>();
        if (Boolean.getBoolean("block_and_brush.storageTests")) {
            //? if neoforge {
            tests.put("survival_storage_providers", ProviderTests::run);
            //?}
            //? if has_sophisticated_backpacks {
            tests.put("survival_storage_curios", BackpackTests::curios);
            //?}
            //? if <=26.1.2 {
            tests.put("survival_storage_refined", RefinedTests::run);
            //?}
        }
        return tests;
    }
}
