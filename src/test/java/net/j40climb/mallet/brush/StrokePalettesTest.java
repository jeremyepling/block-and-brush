package net.j40climb.mallet.brush;

import java.util.List;
import net.j40climb.mallet.brush.StrokePalettes.Draft;
import net.j40climb.mallet.edit.Plan.Cell;
import java.util.Collections;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class StrokePalettesTest {
    @Test void explicitStopsSurviveAutomaticDraftAndRemixReturnsToOrdinarySampling() {
        var colors = List.of(RED,WHITE,BLUE);
        var automatic = new Draft(BrushSettings.defaults("texture",colors,1),true);
        var gradient = new BrushSettings("gradient","vertical",colors,false,100,3,4,8,0,7,false,
                "","","",BrushSettings.Shape.ALL,new BrushSettings.Tuning(70,1,1,true,true));
        var built = automatic.edit(gradient,144,true,false);
        assertEquals(new Draft(gradient,false),built);
        assertEquals(gradient,automatic.edit(gradient,144,false,false).settings());
        var remixed = built.edit(gradient,144,true,true);
        assertTrue(remixed.automatic());
        assertFalse(remixed.settings().tuning().ordered());
        assertEquals(5,remixed.settings().mix().size());
        var sample = new StrokePalettes().resolve(built,null,WHITE,wall(20),true);
        assertEquals(PaletteBuilder.automatic(WHITE,3,true),sample.settings().mix());
        assertTrue(sample.settings().tuning().ordered());
    }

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

    private static List<Cell> wall(int n) { return Collections.nCopies(n,new Cell(WHITE,null)); }

    @Test void newStrokeUsesLockThenLiveWallOrEditorDefault() {
        var stroke = new StrokePalettes();
        for (String mode : List.of("paint","depth","texture")) {
            var control = BrushSettings.defaults(mode,List.of(RED),29);
            var fallback = new Draft(control,false);
            var fresh = stroke.resolve(fallback,null,WHITE,wall(65),true);
            assertEquals(WHITE,fresh.settings().mix().getFirst());
            assertEquals(mode.equals("texture") ? 4 : 1,fresh.settings().mix().size());
            assertEquals(mode.equals("texture"),fresh.automatic());
            assertEquals(29,fresh.settings().seed());
            assertEquals(fallback,stroke.resolve(fallback,null,null,wall(65),true));
            assertEquals(fallback,stroke.resolve(fallback,control,WHITE,wall(144),true));
        }
    }

    @Test void mixedSurfaceUsesLiveFrequencyAndBreaksTiesByClickedBlockThenName() {
        var wall = List.of(WHITE,RED,RED,BLUE,"minecraft:oak_log[axis=x]","minecraft:oak_log[axis=y]",
                "minecraft:stone","minecraft:dirt").stream().map(id -> new Cell(id,null)).toList();
        var colors = List.of("minecraft:oak_log",RED,WHITE,BLUE,"minecraft:dirt");
        assertEquals(colors,StrokePalettes.palette(wall,WHITE));
        assertEquals(colors,StrokePalettes.palette(wall.reversed(),WHITE));
        var fresh = new Draft(BrushSettings.defaults("texture",List.of(RED),31),true);
        var result = new StrokePalettes().resolve(fresh,null,WHITE,wall,false);
        assertEquals(colors,result.settings().mix());
        assertFalse(result.automatic());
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
        assertEquals(new Draft(paint,false),stroke.resolve(freshPaint,null,WHITE,wall(20),true));
        var restored = stroke.resolve(freshTexture,null,WHITE,wall(144),true);
        assertEquals(new Draft(texture,true),restored);
        var gradient = restored.settings().withStyle(BrushSettings.defaults("gradient",List.of(RED),1));
        assertEquals("vertical",gradient.pattern());
        assertEquals(4,gradient.size());
        assertEquals(texture.mix(),gradient.mix());
        stroke.clear();
        assertEquals(WHITE,stroke.resolve(freshPaint,null,WHITE,wall(20),true).settings().mix().getFirst());
        assertEquals(WHITE,stroke.resolve(freshTexture,null,WHITE,wall(20),true).settings().mix().getFirst());
    }

    @Test void sidebarAndWheelUseLockedDepthOverridesEvenWhenOnlyTheShapeChanged() {
        var stroke = new StrokePalettes();
        var before = BrushSettings.defaults("depth",List.of(WHITE),23);
        var shaped = new BrushSettings("depth","patches",List.of(WHITE),false,100,3,4,17,
                35,7,false,"minecraft:oak_stairs","minecraft:cobblestone_wall","minecraft:stone_slab");
        assertFalse(before.samePalette(shaped));
        stroke.put(before,false);
        var wheel = stroke.resolve(new Draft(before,false),shaped,BLUE,wall(20),true);
        assertTrue(shaped.samePalette(wheel.settings()));
        assertEquals(23,wheel.settings().seed());
        var sidebar = wheel.settings().withStyle(BrushSettings.defaults("depth",List.of(RED),7));
        assertEquals(wheel.settings(),sidebar);
    }

    @Test void selectingGradientKeepsAllSwatchesUntilExplicitRemix() {
        var start = BrushSettings.defaults("texture",List.of("minecraft:stone","minecraft:cobblestone"),7);
        var gradient = start.withStyle(BrushSettings.defaults("gradient",start.mix(),9));
        for (boolean creative : List.of(false,true)) {
            var auto = new Draft(start,true).edit(gradient,150,creative,false);
            assertTrue(auto.automatic());
            assertEquals(gradient,auto.settings());
            assertEquals(start.mix(),auto.settings().mix());
            var saved = new Draft(start,false);
            assertEquals(gradient,saved.edit(gradient,150,creative,false).settings());
            assertEquals(gradient.resample(150,creative),saved.edit(gradient,150,creative,true).settings());
            var custom = gradient.withMix(List.of("minecraft:stone","minecraft:andesite"));
            assertEquals(new Draft(custom,false),new Draft(start,true).edit(custom,150,creative,false));
        }
    }

    @Test void unmeasuredMaterialRemainsAUsableSwatch() {
        var ore = "minecraft:diamond_ore";
        var result = BrushSettings.defaults("texture",List.of(ore),11).resample(25,false);
        assertEquals(List.of(ore),result.mix());
    }
}
