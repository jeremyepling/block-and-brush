package net.j40climb.mallet.client;

import java.util.List;
import net.j40climb.mallet.brush.BrushColor;
import java.util.Map;
import net.j40climb.mallet.brush.BrushPreview;
import net.j40climb.mallet.brush.BrushSettings;
import net.j40climb.mallet.brush.BrushSettings.Shape;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BrushDraftTest {
    private static final String WOOL = "minecraft:white_wool", RED = "minecraft:red_wool";
    private static final BrushSettings START = BrushSettings.defaults("texture", List.of(WOOL, RED), 9182);

    @Test
    void editingLegacyGradientsUsesTheSameVisibleStopsInEitherDirection() {
        var legacy = BrushSettings.defaults("gradient", List.of(RED, WOOL, "minecraft:black_wool"), 9);
        for (boolean reverse : List.of(true, false)) {
            var draft = new BrushDraft(legacy);
            draft.reversed = reverse;
            var palette = new BrushPalette(draft);
            assertEquals(List.of(WOOL, RED, "minecraft:black_wool"), palette.colors);
            palette.paintSlot(draft, 0, "minecraft:yellow_wool", BrushColor.MAIN);
            assertEquals(List.of("minecraft:yellow_wool", RED, "minecraft:black_wool"), draft.settings().mix());
            assertEquals(!reverse, draft.reversed);
            draft.reversed = !draft.reversed;
            assertEquals(palette.colors, draft.settings().paletteStrip());
        }
    }

    @Test
    void gradientTrialsKeepExactItemsAndThePreviousDraft() {
        for (var entry : Map.of(Shape.FENCE, List.of("minecraft:oak_fence", "minecraft:spruce_fence"),
                Shape.WALL, List.of("minecraft:cobblestone_wall", "minecraft:stone_brick_wall"),
                Shape.LEAVES, List.of("minecraft:oak_leaves", "minecraft:birch_leaves"),
                Shape.FULL, List.of("minecraft:oak_wood", "minecraft:stripped_spruce_log")).entrySet()) {
            var pair = entry.getValue();
            var first = BrushSettings.defaults("gradient", List.of(pair.getFirst()), 24);
            var draft = new BrushDraft(first);
            var trial = new BrushDraft(draft.settings());
            trial.colors(pair);
            assertEquals(first.withColors(pair), trial.settings());
            assertEquals(first, draft.settings());
        }
    }

    @Test
    void editingARepeatedColorChangesOnlyTheTargetAndPreservesThePreviousRevision() {
        var draft = new BrushDraft(START);
        var palette = new BrushPalette(draft);
        palette.paintSlot(draft, 0, RED, BrushColor.MAIN);
        var repeated = draft.settings();
        palette.paintSlot(draft, 1, "minecraft:stone", BrushColor.MAIN);
        assertEquals(List.of(WOOL, RED), START.mix());
        assertEquals(List.of(RED, RED), repeated.mix());
        assertEquals(List.of(RED, "minecraft:stone"), draft.settings().mix());
    }

    @Test
    void paletteEditsStopAtTheMaximumMixSize() {
        var draft = new BrushDraft(START);
        var palette = new BrushPalette(draft);
        for (int i = palette.colors.size(); i <= BrushSettings.MAX_MIX; i++)
            palette.paintSlot(draft, i, RED, BrushColor.MAIN);
        assertEquals(BrushSettings.MAX_MIX, palette.steps);
        assertEquals(BrushSettings.MAX_MIX, palette.colors.size());
        assertFalse(palette.locked.containsKey(BrushSettings.MAX_MIX));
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
