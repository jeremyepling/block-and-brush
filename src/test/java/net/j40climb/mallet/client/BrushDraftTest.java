package net.j40climb.mallet.client;

import java.util.List;
import java.util.Map;
import java.util.Set;
import net.j40climb.mallet.brush.BrushPreview;
import net.j40climb.mallet.brush.BrushSettings;
import net.j40climb.mallet.brush.BrushSettings.Shape;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BrushDraftTest {
    private static final String WOOL = "minecraft:white_wool", RED = "minecraft:red_wool";
    private static final BrushSettings START = BrushSettings.defaults("texture", List.of(WOOL, RED), 9182);

    @Test
    void shapeCycleChangesOnlyTheFilterAndWrapsToAll() {
        var draft = new BrushDraft(START);
        assertEquals(Shape.ALL, draft.settings().shape());
        for (var next : List.of(Shape.FULL, Shape.WALL, Shape.SLAB, Shape.ALL)) {
            draft.cycleShape(Set.of(Shape.SLAB, Shape.WALL, Shape.FULL));
            assertEquals(START.withShape(next), draft.settings());
        }
    }

    @Test
    void editingLegacyGradientsUsesTheSameVisibleStopsInEitherDirection() {
        var legacy = BrushSettings.defaults("gradient", List.of(RED, WOOL, "minecraft:black_wool"), 9);
        for (boolean reverse : List.of(true, false)) {
            var draft = new BrushDraft(legacy);
            draft.reversed = reverse;
            var palette = new BrushPalette(draft);
            assertEquals(List.of(WOOL, RED, "minecraft:black_wool"), palette.colors);
            palette.replace(draft, 0, "minecraft:yellow_wool");
            assertEquals(List.of("minecraft:yellow_wool", RED, "minecraft:black_wool"), draft.settings().mix());
            assertEquals(!reverse, draft.reversed);
            draft.reversed = !draft.reversed;
            assertEquals(palette.colors, draft.settings().paletteStrip());
        }
    }

    @Test
    void onlyPaletteEditsInTheCurrentWheelModeRefreshItsLock() {
        var paint = BrushSettings.defaults("paint", List.of(RED), 9);
        assertFalse(paint.editsPaletteOf(START));
        var layout = BrushSettings.defaults("paint", List.of(RED), 21);
        assertFalse(layout.editsPaletteOf(paint));
        assertTrue(layout.withColors(List.of(WOOL)).editsPaletteOf(layout));
    }

    @Test
    void advancedControlsClampWithoutResamplingOrChangingTheSeed() {
        var draft = new BrushDraft(START);
        draft.adjust("weight", 10);
        draft.adjust("range", -3);
        draft.adjust("variation", 2);
        assertEquals(new BrushSettings.Tuning(100, 0, 2, false), draft.settings().tuning());
        draft.adjust("weight", -30);
        draft.adjust("range", 3);
        draft.adjust("variation", -4);
        var result = new BrushDraft(draft.settings()).settings();
        assertEquals(new BrushSettings.Tuning(0, 2, 0, false), result.tuning());
        assertEquals(START.mix(), result.mix());
        assertEquals(START.seed(), result.seed());
    }

    @Test
    void gradientTrialsKeepExactItemsAndThePreviousDraft() {
        for (var entry : Map.of(Shape.FENCE, List.of("minecraft:oak_fence", "minecraft:spruce_fence"),
                Shape.WALL, List.of("minecraft:cobblestone_wall", "minecraft:stone_brick_wall"),
                Shape.LEAVES, List.of("minecraft:oak_leaves", "minecraft:birch_leaves"),
                Shape.FULL, List.of("minecraft:oak_wood", "minecraft:stripped_spruce_log")).entrySet()) {
            var pair = entry.getValue();
            var first = BrushSettings.defaults("gradient", List.of(pair.getFirst()), 24).withShape(entry.getKey());
            var draft = new BrushDraft(first);
            var trial = new BrushDraft(draft.settings());
            trial.choose(1, pair.getLast());
            assertEquals(first.withMix(pair), trial.settings());
            assertEquals(first, draft.settings());
        }
    }

    @Test
    void swapAddReplaceAndRemoveDoNotChangeThePreviousRevision() {
        var draft = new BrushDraft(START);
        assertEquals(START, draft.settings());
        draft.choose(0, RED);
        var swapped = draft.settings();
        assertEquals(List.of(RED, WOOL), swapped.mix());
        assertEquals(List.of(WOOL, RED), START.mix());
        draft.choose(2, WOOL);
        assertEquals(swapped, draft.settings());
        draft.choose(2, "minecraft:stone");
        draft.choose(1, "minecraft:andesite");
        assertEquals(List.of(RED, "minecraft:andesite", "minecraft:stone"), draft.settings().mix());
        draft.remove(2);
        draft.remove(1);
        draft.remove(0);
        assertEquals(List.of(RED), draft.settings().mix());
        assertEquals(List.of(RED, WOOL), swapped.mix());
    }

    @Test
    void maximumMixAndDepthOverridesSurviveAShuffle() {
        var draft = new BrushDraft(START);
        for (var id : List.of("stone", "andesite", "granite", "diorite", "calcite", "tuff", "birch_wood", "dirt"))
            draft.choose(draft.mix.size(), "minecraft:" + id);
        assertEquals(BrushSettings.MAX_MIX, draft.settings().mix().size());
        assertFalse(draft.mix.contains("minecraft:dirt"));
        draft.depth = 35;
        draft.mask = 3;
        draft.overrides[0] = "minecraft:stone_stairs";
        draft.overrides[1] = "minecraft:cobblestone_wall";
        draft.similar = true;
        draft.seed++;
        var result = draft.settings();
        assertEquals(9183, result.seed());
        assertEquals(35, result.depth());
        assertEquals(3, result.mask());
        assertEquals("minecraft:stone_stairs", result.stairs());
        assertEquals("minecraft:cobblestone_wall", result.walls());
        assertTrue(result.similar());
    }

    @Test
    void refundsNeverMaskShortagesAndCreativeNeedsNoMaterials() {
        var cost = Map.of(WOOL, -20, RED, 14, "minecraft:stone", 6);
        var stock = Map.of(RED, 11, WOOL, Integer.MAX_VALUE);
        var survival = new BrushPreview(3, "Wall", START, Map.of(), cost, stock, false, "", true);
        assertEquals(9, BrushDraft.missing(survival));
        assertEquals(0, BrushDraft.missing(survival, WOOL));
        assertEquals(3, BrushDraft.missing(survival, RED));
        assertEquals(0, BrushDraft.missing(new BrushPreview(4, "Wall", START, Map.of(), cost, stock, true, "", true)));
    }
}
