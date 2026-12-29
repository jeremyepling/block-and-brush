package net.j40climb.mallet;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CreativeToolResourcesTest {
    @Test void commandOnlyToolsReuseTheMatchingModelsWithoutRecipes() throws IOException {
        var names = asset("lang/en_us");
        for (String id : List.of("mallet", "paintbrush", "sculptors_chisel", "architects_sketchbook", "architects_camera")) {
            String tool = "creative_" + id;
            String model = id.startsWith("architects_") ? id : "masterwork_" + id;
            assertTrue(names.get("item.block_and_brush." + tool).getAsString().startsWith("Creative "), tool);
            assertEquals(asset("items/" + model), asset("items/" + tool), tool);
            assertEquals("block_and_brush:item/" + model, asset("models/item/" + tool).get("parent").getAsString());
            assertNull(getClass().getResource("/data/block_and_brush/recipe/" + tool + ".json"), tool);
        }
    }

    private JsonObject asset(String path) throws IOException {
        var stream = getClass().getResourceAsStream("/assets/block_and_brush/" + path + ".json");
        try (var reader = new InputStreamReader(Objects.requireNonNull(stream, path), StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }
}
