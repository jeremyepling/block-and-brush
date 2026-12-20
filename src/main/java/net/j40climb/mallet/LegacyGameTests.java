package net.j40climb.mallet;

//? if <26.1 {
/*import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import org.apache.commons.io.FilenameUtils;

public final class LegacyGameTests {
    @GameTestGenerator
    public List<TestFunction> functions() {
        var filter = System.getProperty("builders_workshop.gameTestFilter", "builders_workshop:*");
        var cases = Stream.of(test("survival_chisel", ChiselTests::run),
                         test("survival_material_freedom", MaterialFreedomTests::run));
        //? if neoforge {
        if (Boolean.getBoolean("builders_workshop.storageTests")) {
            var mods = net.neoforged.fml.ModList.get();
            if (!mods.isLoaded("refinedstorage") || !mods.isLoaded("ae2") || !mods.isLoaded("sophisticatedbackpacks")) {
                throw new IllegalStateException("Missing storage test mods");
            }
            cases = Stream.concat(cases, Stream.of(test("survival_storage_providers", ProviderTests::run),
                    test("survival_storage_refined", RefinedTests::run)));
        }
        //?}
        return cases.filter(test -> FilenameUtils.wildcardMatch(test.testName(), filter))
                .toList();
    }

    private static TestFunction test(String name, Consumer<GameTestHelper> run) {
        var id = ToolItem.MOD_ID + ":" + name;
        //? if fabric {
        var plot = "fabric-gametest-api-v1:empty";
        //?} else {
        var plot = ToolItem.MOD_ID + ":edit_plot";
        //?}
        return new TestFunction(id, id, plot, name.startsWith("survival_storage_") ? 200 : 100, 0, true, run);
    }
}
*///?}
