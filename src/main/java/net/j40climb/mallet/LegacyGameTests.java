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
        var filter = System.getProperty("block_and_brush.gameTestFilter", "block_and_brush:*");
        var cases = Stream.of(test("survival_barrel_viewers", BarrelViewerTests::run),
                         test("survival_chisel", ChiselTests::run),
                         test("survival_creative_tools", CreativeToolTests::run),
                         test("survival_mallet_obstructions", MalletObstructionTests::run),
                         test("survival_material_freedom", MaterialFreedomTests::run));
        cases = Stream.concat(cases, StorageCases.tests().entrySet().stream()
                .map(entry -> test(entry.getKey(), entry.getValue())));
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
