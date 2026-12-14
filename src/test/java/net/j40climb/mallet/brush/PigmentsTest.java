package net.j40climb.mallet.brush;

import java.util.*;
import net.j40climb.mallet.brush.BrushSettings.Shape;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PigmentsTest {
    @Test void everyCreativeSampleFillsEachSelectionSizeWithDistinctRelatedBlocks() {
        for (String sample : Pigments.catalog(true)) {
            var suggestions = Pigments.creativeSuggestions(sample, Set.of());
            var large = Pigments.mix(sample, Set.of(), 144, true);
            assertEquals(sample, large.getFirst());
            assertEquals(5, new HashSet<>(large).size(), sample);
            assertEquals(5, large.stream().map(Pigments::rgb).distinct().count(), sample);
            assertFalse(suggestions.contains(sample));
            assertTrue(suggestions.containsAll(large.subList(1, 5)), sample);
            assertEquals(large.subList(0, 3), Pigments.mix(sample, Set.of(), 64, true));
            assertEquals(large.subList(0, 4), Pigments.mix(sample, Set.of(), 65, true));
            assertEquals(large.subList(0, 4), Pigments.mix(sample, Set.of(), 143, true));
        }
    }

    @Test void creativePickerShowsShadesBeforeNeighboringHuesAndRespectsInventoryToggle() {
        String red = "minecraft:red_wool", oak = "minecraft:oak_planks", blue = "minecraft:blue_wool";
        var colors = Pigments.creativeSuggestions(red, Set.of());
        assertTrue(colors.containsAll(List.of(oak, "minecraft:magenta_wool", "minecraft:yellow_terracotta")));
        assertFalse(colors.contains(blue));
        assertFalse(Pigments.suggest(red, Set.of()).contains(oak));
        assertEquals(List.of("minecraft:red_terracotta", oak),
                Pigments.creativeSuggestions(red, Set.of(red, oak, blue, "minecraft:red_terracotta")));
        assertEquals(List.of("minecraft:diorite", "minecraft:cobbled_deepslate", "minecraft:oak_planks"),
                Pigments.creativeSuggestions("minecraft:stone_bricks",
                        Set.of("minecraft:diorite", "minecraft:cobbled_deepslate", oak, red)));
    }

    @Test void wideWoolSuggestionsIncludeTheBuildingWandsDarkerShades() {
        var white = Pigments.creativeSuggestions("minecraft:white_wool", Set.of());
        assertTrue(white.containsAll(List.of("minecraft:bone_block", "minecraft:light_gray_wool", "minecraft:calcite")));
        var yellow = Pigments.creativeSuggestions("minecraft:yellow_wool", Set.of());
        assertTrue(yellow.containsAll(List.of("minecraft:hay_block", "minecraft:yellow_terracotta")));
        assertFalse(yellow.contains("minecraft:blue_wool"));
        assertTrue(Pigments.creativeSuggestions("minecraft:orange_wool", Set.of()).contains("minecraft:brown_wool"));
        var red = Pigments.creativeSuggestions("minecraft:red_wool", Set.of());
        assertTrue(red.contains("minecraft:red_terracotta"));
        assertEquals(Pigments.mix("minecraft:oak_log", Set.of(), 144, true),
                Pigments.mix("minecraft:oak_log[axis=z]", Set.of(), 144, true));
    }

    @Test void newCreativeSolidsDoNotExpandSurvivalOrAllowGravityAndTechnicalBlocks() {
        assertTrue(Pigments.creativeOnly("minecraft:oak_log[axis=z]"));
        assertFalse(Pigments.creativeOnly("minecraft:stone_brick_stairs[facing=east]"));
        for (String id : List.of("minecraft:amethyst_block", "minecraft:purpur_block", "minecraft:tuff_bricks")) {
            assertTrue(Pigments.creativeOnly(id));
            assertTrue(Pigments.catalog(true).contains(id));
            assertFalse(Pigments.catalog(false).contains(id));
            assertFalse(Pigments.supports(id));
        }
        for (String id : List.of("minecraft:gravel", "minecraft:chest", "minecraft:diamond_ore", "minecraft:bedrock"))
            assertFalse(Pigments.supports(id, true));
        assertEquals(Pigments.mix("minecraft:stone_brick_stairs", Set.of(), 144, true),
                Pigments.mix("minecraft:stone_brick_stairs[facing=east]", Set.of(), 144, true));
    }

    @Test void brushCatalogUsesExactSurvivalItemsWithoutExpandingConstruction() {
        var all = Pigments.catalog(false, Shape.ALL);
        for (String path : List.of("oak_log", "stripped_birch_wood", "crimson_stem", "warped_hyphae",
                "mangrove_leaves", "flowering_azalea_leaves", "oak_fence", "stone_brick_wall",
                "spruce_stairs", "smooth_stone_slab")) {
            String id = "minecraft:" + path;
            assertTrue(Pigments.paintable(id, false), id);
            assertTrue(all.contains(id));
            assertFalse(Pigments.supports(id));
            assertTrue(Pigments.catalog(false, Pigments.shape(id)).contains(id));
        }
        assertTrue(Pigments.brushOnly("minecraft:oak_fence[north=true]"));
        assertTrue(Pigments.brushOnly("minecraft:oak_leaves"));
        assertFalse(Pigments.brushOnly("minecraft:oak_log[axis=x]"));
        assertFalse(Pigments.paintable("minecraft:diamond_block", false));
        for (String path : List.of("oak_fence_gate", "fake_leaves", "oak_slab[type=double]", "oak_wall",
                "stone_fence", "cracked_stone_brick_wall", "gold_block_stairs")) {
            assertFalse(Pigments.paintable("minecraft:" + path, true));
        }
    }

    @Test void sampledTextureMixAndStockRespectTheExactShape() {
        for (Shape shape : Shape.values()) {
            if (shape == Shape.ALL || shape == Shape.FULL) continue;
            for (String id : Pigments.catalog(false, shape)) {
                var mix = Pigments.mix(id, Set.of(), 144);
                assertEquals(id, mix.getFirst());
                assertEquals(5, new HashSet<>(mix).size(), id);
                assertTrue(mix.stream().allMatch(swatch -> Pigments.shape(swatch) == shape));
            }
        }
        assertEquals(List.of("minecraft:oak_fence", "minecraft:spruce_fence"),
                Pigments.mix("minecraft:oak_fence[north=true]",
                        Set.of("minecraft:spruce_fence", "minecraft:oak_planks"), 144));
        assertEquals(List.of("minecraft:oak_log", "minecraft:spruce_log"),
                Pigments.mix("minecraft:oak_log[axis=z]",
                        Set.of("minecraft:oak_planks", "minecraft:spruce_log"), 144));
    }

    @Test void addingSurfaceKeepsPatternSeedAndDepthWhenAutomaticMixGrows() {
        var small = Pigments.mix("minecraft:amethyst_block", Set.of(), 12, true);
        var treatment = new BrushSettings("weather", "runoff", small, true, 60, 4, 5, 8792,
                30, 1, true, "minecraft:oak_stairs", "", "");
        var large = treatment.resample(144);
        assertEquals(small, large.mix().subList(0, 3));
        assertEquals(5, large.mix().size());
        assertEquals(treatment, large.resample(12));
    }

    @Test void everyMaterialCanAnchorDistinctAdaptiveMixes() {
        for (String sample : Pigments.catalog()) {
            var small = Pigments.mix(sample, Set.of(), 64);
            var medium = Pigments.mix(sample, Set.of(), 120);
            var large = Pigments.mix(sample, Set.of(), 144);
            assertEquals(sample, large.getFirst());
            assertEquals(5, new HashSet<>(large).size(), sample);
            assertEquals(small, large.subList(0, 3));
            assertEquals(medium, large.subList(0, 4));
            for (int i = 1; i < large.size(); i++) {
                assertTrue(Pigments.distance(sample, large.get(i - 1)) <= Pigments.distance(sample, large.get(i)));
            }
        }
    }

    @Test void swatchesUseMeasuredLightnessAndFilterToRelatedStock() {
        String brick = "minecraft:stone_bricks", light = "minecraft:diorite";
        String dark = "minecraft:cobbled_deepslate", red = "minecraft:red_wool";
        var stock = Set.of(brick, dark, red, light);
        assertEquals(List.of(light, dark), Pigments.suggest(brick, stock));
        assertEquals(List.of(brick), Pigments.mix(brick, Set.of(red)));
        assertTrue(Pigments.suggest("minecraft:blue_wool", Set.of()).contains("minecraft:lapis_block"));
        assertTrue(Pigments.suggest(red, Set.of()).contains("minecraft:red_terracotta"));
        assertFalse(Pigments.similar(red, "minecraft:blue_wool"));
        assertEquals(Pigments.rgb(brick), Pigments.rgb("minecraft:stone_brick_stairs[facing=east]"));
        assertFalse(Pigments.supports("minecraft:air"));
    }
}
