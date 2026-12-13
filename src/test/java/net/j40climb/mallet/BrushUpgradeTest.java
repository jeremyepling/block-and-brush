package net.j40climb.mallet;

import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.j40climb.mallet.brush.BrushSettings;
import net.j40climb.mallet.brush.Patterns;
import net.j40climb.mallet.edit.Plan.Cell;
import net.j40climb.mallet.edit.Plan.Point;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BrushUpgradeTest {
    @Test void freshBrushStartsWithPatchesAndExplicitPaintStillUsesOnlyTheFirstShade() {
        var mix = List.of("minecraft:red_wool", "minecraft:white_wool");
        String initial = Tool.BRUSH.mode(null, null);
        var fresh = BrushSettings.defaults(initial, mix, 17);
        assertEquals("texture", fresh.mode());
        assertEquals("patches", fresh.pattern());
        assertEquals(45, fresh.intensity());

        String paint = Tool.BRUSH.select(initial, "paint");
        var solid = BrushSettings.defaults(Tool.BRUSH.mode(paint, "texture"), mix, 17);
        assertEquals("paint", solid.mode());
        assertEquals(100, solid.intensity());
        var point = new Point(0, 0, 0);
        var surface = Map.of(point, new Cell("minecraft:white_wool", null));
        assertEquals(Map.of(point, "minecraft:red_wool"), Patterns.paint(surface, Map.of(), solid, p -> false));
        assertEquals("texture", Tool.BRUSH.select(paint, "next"));
    }

    @Test void freshMalletStartsWithOutlineAndCyclesThroughCircleAndExtrudeToRoof() {
        assertEquals("line", Tool.MALLET.mode(null, null));
        assertEquals("circle", Tool.MALLET.select("line", "next"));
        assertEquals("extrude", Tool.MALLET.select("circle", "next"));
        assertEquals("roof", Tool.MALLET.select("extrude", "next"));
        assertEquals("break", Tool.MALLET.select("roof", "next"));
        assertEquals("move", Tool.MALLET.select("break", "next"));
        assertEquals("line", Tool.MALLET.select("move", "next"));
    }

    @Test void outlineShortcutKeepsTheLegacyIdAndOnlyTheBrushHasSingle() {
        assertEquals("outline", Tool.MALLET.shortcut());
        assertEquals("line", Tool.MALLET.select("roof", Tool.MALLET.shortcut()));
        assertEquals("line", Tool.MALLET.select("roof", "line"));
        assertEquals("single", Tool.BRUSH.select("paint", Tool.BRUSH.shortcut()));
        for (String removed : List.of("wall","single","opening","floor","edit"))
            assertThrows(IllegalStateException.class, () -> Tool.MALLET.select("line",removed));
    }

    @Test void decodedFlatPresetSuppliesTheModeUntilThePlayerChoosesAnother() {
        var flat = BrushSettings.defaults("paint", List.of("minecraft:red_wool"), 47923);
        var saved = BrushMemory.decode(new Gson().toJson(flat));
        assertEquals(flat, saved);
        assertEquals("paint", Tool.BRUSH.mode(null, saved.mode()));
        assertEquals("texture", Tool.BRUSH.mode("texture", saved.mode()));
        assertEquals("sample", Tool.BRUSH.mode("sample", saved.mode()));
    }

    @Test void readsOnlyValidPresetsIncludingTheOriginalSeedAndDepthOverride() {
        var preset = new BrushSettings("texture", "patches", List.of("minecraft:red_wool", "minecraft:stone"),
                true, 48, 5, 6, Long.MIN_VALUE, 15, 1, false, "minecraft:stone_stairs", "", "");
        String saved = new Gson().toJson(preset);
        assertEquals(preset, BrushMemory.decode(saved));
        assertNull(BrushMemory.decode("{}"));
        assertNull(BrushMemory.decode(saved.replace("patches", "unknown_pattern")));
        assertNull(BrushMemory.decode(saved + " ".repeat(2048)));
    }

    @Test void bothUpgradesHaveOneBrushInTheCenterAndOneResult() throws IOException {
        check("paintbrush", "minecraft:gold_ingot", "reinforced_paintbrush");
        check("reinforced_paintbrush", "minecraft:diamond", "masterwork_paintbrush");
    }

    private static void check(String source, String material, String target) throws IOException {
        var path = "/data/builders_workshop/recipe/" + target + ".json";
        try (var reader = new InputStreamReader(Objects.requireNonNull(BrushUpgradeTest.class.getResourceAsStream(path)),
                StandardCharsets.UTF_8)) {
            var recipe = JsonParser.parseReader(reader).getAsJsonObject();
            assertEquals("builders_workshop:brush_upgrade", recipe.get("type").getAsString());
            assertEquals(List.of(" M ", "MTM", " M "),
                    recipe.getAsJsonArray("pattern").asList().stream().map(JsonElement::getAsString).toList());
            var key = recipe.getAsJsonObject("key");
            assertEquals("builders_workshop:" + source, ingredient(key.get("T")));
            assertEquals(material, ingredient(key.get("M")));
            var result = recipe.getAsJsonObject("result");
            assertEquals("builders_workshop:" + target, result.get("id").getAsString());
            assertEquals(1, result.get("count").getAsInt());
        }
    }

    private static String ingredient(JsonElement value) {
        return value.isJsonObject() ? value.getAsJsonObject().get("item").getAsString() : value.getAsString();
    }
}
