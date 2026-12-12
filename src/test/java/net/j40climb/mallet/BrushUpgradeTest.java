package net.j40climb.mallet;

import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.j40climb.mallet.brush.BrushSettings;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BrushUpgradeTest {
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
