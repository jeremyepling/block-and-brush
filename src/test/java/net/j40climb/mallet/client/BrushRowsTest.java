package net.j40climb.mallet.client;

import java.util.List;
import java.util.Map;
import java.util.Set;
import net.j40climb.mallet.brush.PaletteBuilder;
import net.j40climb.mallet.brush.Pigments;
import net.j40climb.mallet.brush.BrushColor;
import net.j40climb.mallet.brush.BrushPreset;
import net.j40climb.mallet.brush.BrushSettings;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BrushRowsTest {
    private static final String BASE = "minecraft:stone";
    private final BrushDraft draft = new BrushDraft(BrushSettings.defaults("texture",
            List.of(BASE, "minecraft:andesite", "minecraft:diorite"), 29));
    private final BrushPalette palette = new BrushPalette(draft);
    private final BrushRows rows = new BrushRows();

    @Test void mixedWallKeepsMeasuredOrderUntilAnExplicitPaletteEdit() {
        var ordered = draft.settings().withColors(draft.mix);
        var source = rows.load(BrushPreset.sampled(ordered, false), false);
        var switched = rows.switchTo(BrushPattern.GRADIENT, new BrushDraft(ordered), source,
                Set.of(), true, new Pigments.Faces() {});
        assertEquals(ordered.mix(), switched.settings().mix());
        var editor = BrushPalette.restore(switched, false);
        assertEquals(Map.of(0, BASE), editor.locked);
        editor.paintSlot(new BrushDraft(switched.settings()), 1, "minecraft:tuff", BrushColor.MAIN);
        assertEquals(PaletteBuilder.Scheme.BLEND, editor.scheme);
        assertEquals(PaletteBuilder.Scheme.SAMPLED, switched.controls().scheme());
    }

    @Test void switchingPatternsScopesPaletteUndoAndRestoresPlacement() {
        var history = new BrushHistory();
        history.begin(draft.snapshot(palette));
        history.remember(BrushHistory.Section.PALETTE, draft.snapshot(palette));
        palette.paintSlot(draft, 1, "minecraft:tuff", BrushColor.MAIN);
        var expected = draft.settings();
        history.switchPattern(draft.snapshot(palette));
        draft.pattern(BrushPattern.SHADOW);
        assertFalse(history.hasPrevious(BrushHistory.Section.PALETTE, BrushPattern.of(draft)));
        var restored = history.previous(BrushHistory.Section.PATTERN, draft.snapshot(palette));
        assertEquals(expected, restored.settings());
        assertTrue(history.hasPrevious(BrushHistory.Section.PALETTE, BrushDraft.icon(restored)));
    }

    @Test void temporarilyPinnedFirstSlotPreservesAnAccentOnTheUnderlyingBase() {
        String ore = "minecraft:nether_gold_ore";
        draft.pattern(BrushPattern.GRADIENT);
        palette.startWith(ore, BrushColor.ACCENT);
        palette.choose(draft, 34, List.of(BASE, ore));
        palette.toggle(0);
        assertEquals(BrushColor.Pick.AUTO, palette.pick());
        var saved = new BrushPreset(draft.settings(), palette.controls());
        var loaded = rows.load(saved, true);
        assertTrue(loaded.inventory);
        var locked = BrushPalette.restore(rows.compare(saved), true);
        assertTrue(locked.sameControls(loaded));
        loaded.toggle(0);
        locked.toggle(0);
        assertEquals(BrushColor.ACCENT, loaded.pick().forFace(ore));
        assertTrue(locked.sameControls(loaded));
        assertTrue(palette.locked.containsKey(0));
    }

    @Test void sameSwatchesWithDifferentNoiseAndPatternAreIndependent() {
        var opening = new BrushPreset(draft.settings(), palette.controls());
        rows.remember(draft.snapshot(palette));
        draft.seed++;
        var noise = new BrushPreset(draft.settings(), palette.controls());
        draft.pattern(BrushPattern.GRADIENT);
        var gradient = new BrushPreset(draft.settings(), palette.controls());
        var entries = new BrushPaletteList();
        entries.update(List.of(gradient, noise, opening));
        assertEquals(3, entries.recentCount());
        assertEquals(opening.settings(), rows.compare(opening).settings());
        assertEquals(noise.settings(), rows.compare(noise).settings());
        assertEquals(gradient.settings(), rows.compare(gradient).settings());
        assertEquals(opening.settings(), rows.compare(gradient).settings());
        assertFalse(rows.comparing());
    }

    @Test void reopenWhileComparingPreservesOriginalWorkingCopyAndDoesNotShareMutablePins() {
        palette.startWith(BASE, BrushColor.ACCENT);
        palette.toggle(1);
        var saved = new BrushPreset(draft.settings(), palette.controls());
        draft.seed++;
        palette.toggle(1);
        palette.steps = 6;
        rows.remember(draft.snapshot(palette));
        var locked = rows.compare(saved);
        var reopened = rows.reopen(new BrushDraft(locked.settings()), BASE, false);
        assertEquals(saved, rows.selected());
        assertEquals(BrushColor.ACCENT, reopened.pick().forFace(BASE));
        assertEquals(draft.mix.get(1), reopened.locked.get(1));
        reopened.toggle(1);
        assertTrue(saved.controls().pinned(1));
        var restored = rows.compare(saved);
        assertNull(rows.selected());
        assertEquals(draft.settings(), restored.settings());
        assertEquals(6, restored.controls().steps());
        assertEquals(0, restored.controls().pins());
    }

    @Test void onlyFourMostRecentEntriesAppearOnHomeAndTheComparisonTracksItsContent() {
        var list = new BrushPaletteList();
        var entries = new java.util.ArrayList<BrushPreset>();
        for (int i = 0; i < 6; i++) {
            draft.seed++;
            entries.addFirst(new BrushPreset(draft.settings(), palette.controls()));
        }
        list.update(List.copyOf(entries));
        assertEquals(4, list.recentCount());
        rows.remember(draft.snapshot(palette));
        rows.compare(entries.get(2));
        entries.removeFirst();
        list.update(List.copyOf(entries));
        assertEquals(1, list.indexOf(rows.selected()));
        entries.remove(1);
        list.update(List.copyOf(entries));
        assertEquals(-1, list.indexOf(rows.selected()));
        assertEquals(4, list.size());
    }

    @Test void wheelRoundTripToFreshPaintRestoresShadowControlsOnlyWithinThisSelection() {
        draft.pattern(BrushPattern.SHADOW);
        palette.style = PaletteBuilder.Style.DEEP;
        palette.seed = 27;
        palette.toggle(0);
        palette.toggle(2);
        var shadow = draft.snapshot(palette);
        rows.remember(shadow);

        // The first wheel visit to Paint echoes a new sample while J is closed.
        var paint = BrushPreset.sampled(BrushSettings.defaults("paint", List.of(BASE), 11));
        rows.load(paint, false);
        var reopened = rows.reopen(new BrushDraft(shadow.settings()), BASE, true);
        assertEquals(shadow.controls(), reopened.controls());
        assertEquals(Map.of(0, BASE, 2, "minecraft:diorite"), reopened.locked);
        assertTrue(reopened.inventory);
        reopened.toggle(2);
        assertEquals(paint, rows.compare(paint));
        assertEquals(shadow, rows.compare(paint));
        var fresh = new BrushRows().reopen(new BrushDraft(shadow.settings()), BASE, false);
        assertTrue(fresh.locked.isEmpty());
        assertEquals(PaletteBuilder.Style.DARK, fresh.style);
    }

    @Test void staleWheelSettingsCannotResurrectOldPinsOrComparisons() {
        palette.toggle(1);
        rows.remember(draft.snapshot(palette));
        rows.compare(new BrushPreset(draft.settings(), palette.controls()));
        draft.seed++;
        assertTrue(rows.reopen(draft, BASE, false).locked.isEmpty());
        assertFalse(rows.comparing());
    }
}
