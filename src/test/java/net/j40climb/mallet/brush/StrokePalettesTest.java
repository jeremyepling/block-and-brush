package net.j40climb.mallet.brush;

import java.util.List;
import net.j40climb.mallet.brush.StrokePalettes.Draft;
import net.j40climb.mallet.brush.SurfaceSamples.Sample;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class StrokePalettesTest {
    @Test void switchingToGradientKeepsTheActiveFilterAndOlderPresetsStartUnfiltered() {
        var preset = BrushSettings.defaults("texture",List.of("minecraft:oak_fence"),42);
        var style = BrushSettings.defaults("gradient",List.of("minecraft:birch_fence"),1)
                .withShape(BrushSettings.Shape.FENCE);
        var result = preset.withStyle(style);
        assertEquals(BrushSettings.Shape.FENCE,result.shape());
        assertEquals(preset.mix(),result.mix());
        var gson = new com.google.gson.Gson();
        var old = gson.toJsonTree(result).getAsJsonObject();
        old.remove("shape");
        assertEquals(BrushSettings.Shape.ALL,gson.fromJson(old,BrushSettings.class).shape());
    }

    private static final String WHITE = "minecraft:white_wool", RED = "minecraft:red_wool", BLUE = "minecraft:blue_wool";

    @Test void newStrokeUsesLockThenHistoryThenClickedBlockOrEditorDefault() {
        var stroke = new StrokePalettes();
        for (String mode : List.of("paint","depth","texture")) {
            var control = BrushSettings.defaults(mode,List.of(RED),29);
            var fallback = new Draft(control,false);
            var previous = new Sample(List.of(BLUE),false);
            var fresh = stroke.resolve(fallback,null,() -> null,WHITE,65,true);
            assertEquals(WHITE,fresh.settings().mix().getFirst());
            assertEquals(mode.equals("texture") ? 4 : 1,fresh.settings().mix().size());
            assertEquals(mode.equals("texture"),fresh.automatic());
            assertEquals(29,fresh.settings().seed());
            assertEquals(fallback,stroke.resolve(fallback,null,() -> null,null,65,true));
            for (String clicked : new String[] {WHITE,null}) {
                var recovered = stroke.resolve(fallback,null,() -> previous,clicked,144,true);
                assertEquals(List.of(BLUE),recovered.settings().mix());
                assertFalse(recovered.automatic());
                assertEquals(fallback,stroke.resolve(fallback,control,() -> fail("Lock read history"),clicked,144,true));
            }
        }
    }

    @Test void resetAndManualSampleSurviveModeChangesOnlyDuringThisStroke() {
        var stroke = new StrokePalettes();
        var paint = BrushSettings.defaults("paint",List.of(RED),31);
        var texture = new BrushSettings("texture","patches",List.of(BLUE,WHITE,RED),false,45,4,4,37,
                0,7,false,"","","");
        stroke.put(paint,false);
        stroke.put(texture,true);
        var freshPaint = new Draft(BrushSettings.defaults("paint",List.of(WHITE),41),false);
        var freshTexture = new Draft(BrushSettings.defaults("texture",List.of(WHITE),43),false);
        assertEquals(new Draft(paint,false),stroke.resolve(freshPaint,null,() -> fail("Lost Reset"),WHITE,20,true));
        var restored = stroke.resolve(freshTexture,null,() -> fail("Lost Sample"),WHITE,144,true);
        assertEquals(new Draft(texture,true),restored);
        var gradient = restored.settings().withStyle(BrushSettings.defaults("gradient",List.of(RED),1));
        assertEquals("vertical",gradient.pattern());
        assertEquals(4,gradient.size());
        assertEquals(texture.mix(),gradient.mix());
        stroke.clear();
        var original = new Sample(List.of(BLUE),false);
        assertEquals(List.of(BLUE),stroke.resolve(freshPaint,null,() -> original,WHITE,20,true).settings().mix());
        assertEquals(WHITE,stroke.resolve(freshTexture,null,() -> null,WHITE,20,true).settings().mix().getFirst());
    }

    @Test void sidebarAndWheelUseLockedDepthOverridesEvenWhenOnlyTheShapeChanged() {
        var stroke = new StrokePalettes();
        var before = BrushSettings.defaults("depth",List.of(WHITE),23);
        var shaped = new BrushSettings("depth","patches",List.of(WHITE),false,100,3,4,17,
                35,7,false,"minecraft:oak_stairs","minecraft:cobblestone_wall","minecraft:stone_slab");
        assertFalse(before.samePalette(shaped));
        stroke.put(before,false);
        var wheel = stroke.resolve(new Draft(before,false),shaped,() -> fail("Read history"),BLUE,20,true);
        assertTrue(shaped.samePalette(wheel.settings()));
        assertEquals(23,wheel.settings().seed());
        var sidebar = wheel.settings().withStyle(BrushSettings.defaults("depth",List.of(RED),7));
        assertEquals(wheel.settings(),sidebar);
    }

    @Test void onlyAutomaticSwatchesRegenerateWhenSelectingGradient() {
        var start = BrushSettings.defaults("texture",List.of("minecraft:stone","minecraft:cobblestone"),7);
        var gradient = start.withStyle(BrushSettings.defaults("gradient",start.mix(),9));
        for (boolean creative : List.of(false,true)) {
            var auto = new Draft(start,true).edit(gradient,150,creative,false);
            assertTrue(auto.automatic());
            assertEquals(gradient.resample(150,creative),auto.settings());
            assertEquals(5,auto.settings().mix().size());
            var saved = new Draft(start,false);
            assertEquals(gradient,saved.edit(gradient,150,creative,false).settings());
            assertEquals(auto,saved.edit(gradient,150,creative,true));
            var custom = gradient.withMix(List.of("minecraft:stone","minecraft:andesite"));
            assertEquals(new Draft(custom,false),new Draft(start,true).edit(custom,150,creative,false));
        }
    }

    @Test void survivalDiscardsCreativeOnlyDraftAndHistoryBeforeSampling() {
        var stroke = new StrokePalettes();
        var creative = List.of("minecraft:amethyst_block");
        stroke.put(BrushSettings.defaults("texture",creative,11),true);
        var fallback = new Draft(BrushSettings.defaults("texture",List.of(RED),13),false);
        var result = stroke.resolve(fallback,null,() -> new Sample(creative,true),WHITE,20,false);
        assertEquals(WHITE,result.settings().mix().getFirst());
        assertTrue(result.automatic());
        assertTrue(result.settings().mix().stream().allMatch(id -> Pigments.paintable(id,false)));
    }
}
