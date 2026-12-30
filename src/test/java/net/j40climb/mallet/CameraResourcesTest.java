package net.j40climb.mallet;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CameraResourcesTest {
    private static final String ASSETS = "/assets/block_and_brush/";
    private static final String DATA = "/data/block_and_brush/";
    private static final String CLEAR = "block_and_brush:camera_clear_lens";

    @Test void bothModernGrayscalePassesUseTheTargetFullscreenShader() throws IOException {
        var passes = json(ASSETS + "post_effect/camera_grayscale.json").getAsJsonArray("passes");
        assertEquals(2, passes.size());
        //? if >=26.4 {
        /*String vertex = "minecraft:core/screentriangle";
        *///?} else {
        String vertex = "minecraft:core/screenquad";
        //?}
        for (var pass : passes) {
            assertEquals(vertex, pass.getAsJsonObject().get("vertex_shader").getAsString());
        }
    }

    @Test void cameraControlsExposeTheCycleBindingAndShowRemappedKeys() throws IOException {
        var lang = json(ASSETS + "lang/en_us.json");
        assertFalse(lang.get("key.block_and_brush.cycle_camera").getAsString().isBlank());
        for (String action : List.of("enter", "edit", "save", "cycle", "wheel", "lens", "shot")) {
            String hint = lang.get("mallet.block_and_brush.camera_" + action).getAsString();
            assertTrue(hint.formatted("Rebound").contains("Rebound"), action);
        }
        String flight = lang.get("mallet.block_and_brush.camera_fly").getAsString().formatted("Jump", "Sneak");
        assertTrue(flight.contains("Jump") && flight.contains("Sneak"));
    }

    @Test void eachRecipeProducesOneItemAndUnlocksFromItsMaterial() throws IOException {
        var clear = recipe("camera_clear_lens", "minecraft:glass_pane");
        assertEquals(List.of("CPC"), strings(clear, "pattern"));
        assertEquals("minecraft:copper_ingot", ingredient(clear.getAsJsonObject("key").get("C")));
        assertEquals("minecraft:glass_pane", ingredient(clear.getAsJsonObject("key").get("P")));

        var camera = recipe("architects_camera", CLEAR);
        assertEquals(List.of("CLC", "PBP", "S S"), strings(camera, "pattern"));
        var key = camera.getAsJsonObject("key");
        assertEquals("minecraft:copper_ingot", ingredient(key.get("C")));
        assertEquals(CLEAR, ingredient(key.get("L")));
        assertEquals("#minecraft:planks", ingredient(key.get("P")));
        assertEquals("minecraft:leather", ingredient(key.get("B")));
        assertEquals("minecraft:stick", ingredient(key.get("S")));

        var gray = recipe("camera_grayscale_lens", CLEAR);
        assertEquals("minecraft:crafting_shapeless", gray.get("type").getAsString());
        assertEquals(List.of(CLEAR, "minecraft:gray_dye", "minecraft:amethyst_shard"),
                gray.getAsJsonArray("ingredients").asList().stream().map(CameraResourcesTest::ingredient).toList());
    }

    @Test void allThreeIconsHaveArtAndTheHandheldModelHasItsTextures() throws IOException {
        var lang = json(ASSETS + "lang/en_us.json");
        for (String id : List.of("architects_camera", "camera_clear_lens", "camera_grayscale_lens")) {
            assertTrue(lang.has("item.block_and_brush." + id));
            var model = json(ASSETS + "models/item/" + id + ".json");
            String path = model.getAsJsonObject("textures").get("layer0").getAsString();
            sprite(path.replace("block_and_brush:", ""), 16);
            var definition = json(ASSETS + "items/" + id + ".json").getAsJsonObject("model");
            if (id.equals("architects_camera")) {
                assertEquals("block_and_brush:item/architects_camera_in_hand",
                        definition.getAsJsonObject("fallback").get("model").getAsString());
                definition = definition.getAsJsonArray("cases").get(0).getAsJsonObject().getAsJsonObject("model");
            }
            assertEquals("block_and_brush:item/" + id, definition.get("model").getAsString());
        }
        var held = json(ASSETS + "models/item/architects_camera_in_hand.json");
        assertFalse(held.getAsJsonArray("elements").isEmpty());
        for (var entry : held.getAsJsonObject("textures").entrySet())
            sprite(entry.getValue().getAsString().replace("block_and_brush:", ""), 16);
        sprite("entity/architects_camera", 128);
        sprite("gui/wheel/delete", 16);
    }

    private static void sprite(String path, int width) throws IOException {
        try (var stream = CameraResourcesTest.class.getResourceAsStream(ASSETS + "textures/" + path + ".png")) {
            var image = ImageIO.read(Objects.requireNonNull(stream, path));
            assertEquals(width, image.getWidth(), path);
            assertEquals(16, image.getHeight(), path);
        }
    }

    private static JsonObject recipe(String id, String material) throws IOException {
        var unlock = json(DATA + "advancement/recipes/" + id + ".json");
        assertEquals(material, unlock.getAsJsonObject("criteria").getAsJsonObject("has_material")
                .getAsJsonObject("conditions").getAsJsonArray("items").get(0).getAsJsonObject().get("items").getAsString());
        var known = unlock.getAsJsonObject("criteria").getAsJsonObject("has_recipe").getAsJsonObject("conditions");
        //? if >=26.3 {
        /*assertEquals("block_and_brush:" + id, known.get("recipes").getAsString());
        *///?} else {
        assertEquals("block_and_brush:" + id, known.get("recipe").getAsString());
        //?}
        assertEquals(List.of("block_and_brush:" + id), strings(unlock.getAsJsonObject("rewards"), "recipes"));
        var recipe = json(DATA + "recipe/" + id + ".json");
        var result = recipe.getAsJsonObject("result");
        assertEquals("block_and_brush:" + id, result.get("id").getAsString());
        assertEquals(1, result.get("count").getAsInt());
        return recipe;
    }

    private static JsonObject json(String path) throws IOException {
        try (var reader = new InputStreamReader(Objects.requireNonNull(CameraResourcesTest.class.getResourceAsStream(path),
                path), StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    private static List<String> strings(JsonObject obj, String key) {
        return obj.getAsJsonArray(key).asList().stream().map(JsonElement::getAsString).toList();
    }

    private static String ingredient(JsonElement value) {
        if (value.isJsonPrimitive()) return value.getAsString();
        var object = value.getAsJsonObject();
        return object.has("tag") ? "#" + object.get("tag").getAsString() : object.get("item").getAsString();
    }
}
