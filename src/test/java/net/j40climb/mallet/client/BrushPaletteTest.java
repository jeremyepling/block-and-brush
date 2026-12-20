package net.j40climb.mallet.client;

import java.util.List;
import java.util.Set;
import net.j40climb.mallet.brush.BrushSettings;
import net.j40climb.mallet.brush.PaletteBuilder;
import net.j40climb.mallet.brush.Pigments;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BrushPaletteTest {
    private static final String LIGHT = "minecraft:calcite", DARK = "minecraft:tuff";

    @Test
    void generateReplacesDepthWithAnOrderedGradientAndKeepsThePlacementSeed() {
        var draft = new BrushDraft(BrushSettings.defaults("depth", List.of(DARK), 123));
        draft.overrides[0] = "minecraft:tuff_stairs";
        var palette = new BrushPalette(LIGHT);
        assertEquals(PaletteBuilder.Style.TEXTURED, palette.style);
        assertNull(palette.end);
        palette.anchor(false, DARK);
        assertEquals(List.of(DARK), draft.mix);
        palette.generate(draft, Set.of(), true, new Pigments.Faces() {});
        assertFalse(palette.dirty);
        var settings = draft.settings();
        assertEquals(7, settings.mix().size());
        assertEquals(123, settings.seed());
        assertEquals(0, settings.depth());
        assertTrue(settings.stairs().isEmpty());
        assertEquals("vertical", settings.pattern());
        assertTrue(settings.tuning().ordered());
        assertEquals(LIGHT, settings.mix().getFirst());
        assertEquals(DARK, settings.mix().getLast());
        assertEquals(LIGHT, Pigments.orderedGradient(settings).getLast());
    }

    @Test
    void editingOrResizingDropsOnlyConflictingLocksAndLeavesThePreviewUntilGeneration() {
        var draft = new BrushDraft(BrushSettings.defaults("paint", List.of(DARK), 321));
        var palette = new BrushPalette(DARK);
        palette.anchor(false, LIGHT);
        palette.generate(draft, Set.of(), true, new Pigments.Faces() {});
        assertFalse(draft.reversed);
        var before = draft.settings();
        for (int index : List.of(0, 2, 5, 6)) palette.toggle(index);
        palette.anchor(true, "minecraft:stone");
        palette.resize(-1);
        assertTrue(palette.dirty);
        assertEquals(Set.of(2), palette.locked.keySet());
        assertEquals(before, draft.settings());
        palette.seed++;
        palette.generate(draft, Set.of(), true, new Pigments.Faces() {});
        assertEquals(6, draft.mix.size());
        assertEquals(before.mix().get(2), draft.mix.get(2));
        palette.toggle(2);
        assertTrue(palette.locked.isEmpty());
        palette.resize(-20);
        assertEquals(2, palette.steps);
        palette.resize(20);
        assertEquals(9, palette.steps);
    }
}
