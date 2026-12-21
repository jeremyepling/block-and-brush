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
    void choicesAreDistinctAndPickingOneKeepsThePlacementAndHistory() {
        var draft = new BrushDraft(BrushSettings.defaults("texture", List.of("minecraft:stone"), 671));
        var palette = new BrushPalette(draft);
        var faces = new Pigments.Faces() {};
        var history = new BrushHistory();
        for (var scheme : PaletteBuilder.Scheme.values()) {
            palette.scheme = scheme;
            var before = draft.settings();
            var rows = palette.suggestions(Set.of(), true, faces);
            assertEquals(3, rows.stream().map(BrushPalette.Suggestion::colors).distinct().count());
            assertTrue(rows.stream().noneMatch(row -> row.colors().equals(before.mix())));
            history.remember(draft, palette);
            palette.choose(draft, rows.get(1));
            assertEquals(before.withColors(rows.get(1).colors()), draft.settings());
            assertEquals(rows, history.previous().palette().suggestions(Set.of(), true, faces));
        }
    }

    @Test
    void automaticGradientFromDarkColorRunsLightToDarkButPinnedStopsStayPut() {
        var palette = new BrushPalette("minecraft:black_concrete");
        var faces = new Pigments.Faces() {};
        for (var option : palette.suggestions(Set.of(), true, faces)) {
            var colors = option.colors();
            assertTrue(colors.contains(palette.start));
            for (int i = 1; i < colors.size(); i++)
                assertTrue(Pigments.lightness(colors.get(i - 1)) >= Pigments.lightness(colors.get(i)));
        }
        palette.locked.put(2, LIGHT);
        for (var option : palette.suggestions(Set.of(), true, faces)) assertEquals(LIGHT, option.colors().get(2));
        palette.inventory = true;
        assertTrue(palette.suggestions(Set.of(), false, faces).isEmpty());
    }

    @Test
    void generateChangesColorsWithoutReplacingDepthOrChoosingAPattern() {
        var draft = new BrushDraft(BrushSettings.defaults("depth", List.of(DARK), 123));
        draft.overrides[0] = "minecraft:tuff_stairs";
        var palette = new BrushPalette(LIGHT);
        assertEquals(PaletteBuilder.Style.TEXTURED, palette.style);
        assertNull(palette.end);
        palette.anchor(false, DARK);
        assertEquals(List.of(DARK), draft.mix);
        palette.generate(draft, Set.of(), true, new Pigments.Faces() {});
        var settings = draft.settings();
        assertEquals(7, settings.mix().size());
        assertEquals(123, settings.seed());
        assertEquals(BrushSettings.DEFAULT_DEPTH, settings.depth());
        assertEquals("minecraft:tuff_stairs", settings.stairs());
        assertEquals("depth", settings.mode());
        assertEquals("patches", settings.pattern());
        assertTrue(settings.tuning().ordered());
        assertEquals(LIGHT, settings.mix().getFirst());
        assertEquals(DARK, settings.mix().getLast());
        assertEquals(LIGHT, Pigments.orderedGradient(settings).getLast());
    }

    @Test
    void pinnedValueColorOverridesAnOlderGradientEndUntilUnpinned() {
        var draft = new BrushDraft(BrushSettings.defaults("texture", List.of(LIGHT), 101));
        var palette = new BrushPalette(LIGHT);
        var faces = new Pigments.Faces() {};
        palette.anchor(false, DARK);
        palette.scheme = PaletteBuilder.Scheme.VALUE;
        palette.generate(draft, Set.of(), true, faces);
        var pin = palette.colors.getLast();
        assertNotEquals(DARK, pin);
        palette.toggle(palette.steps - 1);
        palette.scheme = PaletteBuilder.Scheme.GRADIENT;
        palette.generate(draft, Set.of(), true, faces);
        assertEquals(pin, palette.anchor(false));
        assertEquals(pin, draft.mix.getLast());
        var options = palette.suggestions(Set.of(), true, faces);
        assertFalse(options.isEmpty());
        for (var option : options) assertEquals(pin, option.colors().getLast());
        palette.toggle(palette.steps - 1);
        palette.generate(draft, Set.of(), true, faces);
        assertEquals(DARK, draft.mix.getLast());
    }

    @Test
    void changingAnAnchorReplacesItsPinButShrinkingCannotDiscardPins() {
        var draft = new BrushDraft(BrushSettings.defaults("paint", List.of(DARK), 321));
        var palette = new BrushPalette(DARK);
        palette.anchor(false, LIGHT);
        palette.generate(draft, Set.of(), true, new Pigments.Faces() {});
        assertTrue(draft.reversed);
        var before = draft.settings();
        for (int index : List.of(0, 2, 5, 6)) palette.toggle(index);
        palette.anchor(true, "minecraft:stone");
        assertFalse(palette.canResize(-1));
        palette.resize(-1);
        assertEquals(7, palette.steps);
        assertEquals(Set.of(2, 5, 6), palette.locked.keySet());
        palette.toggle(6);
        assertFalse(palette.canResize(-1));
        palette.toggle(5);
        assertTrue(palette.canResize(-1));
        palette.resize(-1);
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

    @Test
    void adoptedAutomaticMixDoesNotRerollOnNavigationOrResizeOnShuffle() {
        var automatic = PaletteBuilder.automatic(LIGHT, 5, true);
        var draft = new BrushDraft(BrushSettings.defaults("texture", automatic, 31));
        draft.ordered = true;
        draft.reversed = true;
        var palette = new BrushPalette(draft, DARK);
        assertEquals(LIGHT, palette.start);
        assertEquals(5, palette.steps);
        draft.pattern = "horizontal";
        draft.reversed = false;
        palette.sync(draft);
        assertEquals(automatic, palette.colors);
        assertEquals(0, palette.seed);
        var before = draft.settings();
        palette.seed++;
        palette.generate(draft, Set.of(), true, new Pigments.Faces() {});
        assertEquals(5, draft.mix.size());
        assertNotEquals(automatic, draft.mix);
        assertEquals(before.withMix(draft.mix), draft.settings());
    }

    @Test
    void manualPicksPinTheExactVariantAndMoveWithTheirSwatches() {
        String axis = "minecraft:basalt[axis=z]";
        var draft = new BrushDraft(BrushSettings.defaults("texture", List.of(LIGHT, DARK, "minecraft:stone"), 40));
        var palette = new BrushPalette(draft);
        palette.replace(draft, 1, axis);
        assertEquals(axis, palette.locked.get(1));
        palette.move(draft, 1, 2);
        assertEquals(List.of(LIGHT, "minecraft:stone", axis), draft.mix);
        assertEquals(axis, palette.locked.get(2));
        palette.remove(draft, 1);
        assertEquals(List.of(LIGHT, axis), draft.mix);
        assertEquals(axis, palette.locked.get(1));
        palette.resize(3);
        palette.seed++;
        palette.generate(draft, Set.of(), true, new Pigments.Faces() {});
        assertEquals(axis, draft.mix.get(1));
        assertTrue(draft.ordered);
        assertEquals(40, draft.seed);
        palette.toggle(1);
        assertTrue(palette.locked.isEmpty());
    }

    @Test
    void repeatedColorsKeepSeparatePinsWhenOtherSlotsMove() {
        var draft = new BrushDraft(BrushSettings.defaults("texture", List.of(LIGHT, DARK, DARK, DARK), 5));
        var palette = new BrushPalette(draft);
        palette.toggle(1);
        palette.toggle(3);
        palette.move(draft, 0, 3);
        assertEquals(Set.of(0, 2), palette.locked.keySet());
        palette.replace(draft, 1, LIGHT);
        assertEquals(Set.of(0, 1, 2), palette.locked.keySet());
        palette.remove(draft, 0);
        assertEquals(Set.of(0, 1), palette.locked.keySet());
        assertEquals(LIGHT, palette.locked.get(0));
        assertEquals(DARK, palette.locked.get(1));
    }

    @Test
    void resetSurvivesHistoryEvictionAndCanItselfBeUndone() {
        var history = new BrushHistory();
        var original = BrushSettings.defaults("texture", List.of(LIGHT, DARK), 10);
        var draft = new BrushDraft(original);
        var palette = new BrushPalette(draft);
        palette.toggle(0);
        history.begin(draft, palette);
        for (int i = 0; i < 70; i++) {
            history.remember(draft, palette);
            draft.seed++;
            palette.seed++;
        }
        var opened = history.reset(draft, palette);
        assertFalse(history.canReset());
        assertEquals(original, opened.settings());
        assertEquals(0, opened.palette().seed);
        opened.palette().toggle(0);
        var previous = history.previous();
        assertEquals(draft.settings(), previous.settings());
        assertEquals(70, previous.palette().seed);
        assertEquals(LIGHT, history.reset(draft, palette).palette().locked.get(0));
        history.begin(draft, palette);
        assertFalse(history.hasPrevious());
    }

    @Test
    void previousRestoresEachPreviewIncludingLocalGeneratorStateAndPins() {
        var history = new BrushHistory();
        var draft = new BrushDraft(BrushSettings.defaults("texture", List.of(LIGHT, DARK), 10));
        var initial = draft.settings();
        var palette = new BrushPalette(draft);
        history.remember(draft, palette);
        palette.anchor(false, DARK);
        palette.resize(5);
        palette.style = PaletteBuilder.Style.BOLD;
        palette.scheme = PaletteBuilder.Scheme.VALUE;
        palette.range = 2;
        palette.texture = 0;
        palette.shift = 2;
        palette.seed = 7;
        palette.inventory = true;
        palette.generate(draft, Set.of(), true, new Pigments.Faces() {});
        palette.toggle(2);
        draft.seed++;
        var generated = draft.settings();
        history.remember(draft, palette);
        palette.toggle(2);
        palette.seed++;
        draft.seed++;
        palette.generate(draft, Set.of(), true, new Pigments.Faces() {});
        var previous = history.previous();
        assertEquals(generated, previous.settings());
        var restored = previous.palette();
        assertEquals(generated.mix(), restored.colors);
        assertEquals(restored.colors.get(2), restored.locked.get(2));
        assertEquals(7, restored.seed);
        assertEquals(7, restored.steps);
        assertEquals(DARK, restored.end);
        assertEquals(PaletteBuilder.Style.BOLD, restored.style);
        assertEquals(PaletteBuilder.Scheme.VALUE, restored.scheme);
        assertEquals(2, restored.range);
        assertEquals(0, restored.texture);
        assertEquals(2, restored.shift);
        assertTrue(restored.inventory);
        assertTrue(history.hasPrevious());
        assertEquals(initial, history.previous().settings());
        assertFalse(history.hasPrevious());
        history.remember(draft, palette);
        history.begin(draft, palette);
        assertFalse(history.hasPrevious());
    }
}
