package net.j40climb.mallet.client;

import java.util.List;
import net.j40climb.mallet.brush.BrushColor;
import net.j40climb.mallet.brush.BrushPreset;
import net.j40climb.mallet.brush.BrushSettings;
import net.j40climb.mallet.brush.PaletteBuilder;
import org.junit.jupiter.api.Test;
import static net.j40climb.mallet.client.BrushHistory.Section.PALETTE;
import static net.j40climb.mallet.client.BrushHistory.Section.PATTERN;
import static org.junit.jupiter.api.Assertions.*;

class BrushHistoryTest {
    private static final List<String> STONE = List.of("minecraft:stone", "minecraft:andesite");
    private static final List<String> MOSS = List.of("minecraft:tuff", "minecraft:mud", "minecraft:moss_block");
    private final BrushPreset blend = BrushPreset.sampled(BrushSettings.defaults("texture", STONE, 11).withColors(STONE));
    private final BrushPreset runoff = runoff();

    private static BrushPreset runoff() {
        var draft = new BrushDraft(BrushSettings.defaults("texture", MOSS, 52).withColors(MOSS));
        draft.pattern(BrushPattern.RUNOFF);
        draft.smooth = true;
        var palette = new BrushPalette(draft);
        palette.style = PaletteBuilder.Style.MOSS;
        palette.seed = 17;
        palette.toggle(0);
        palette.toggle(2);
        return draft.snapshot(palette);
    }

    @Test void loadAndResetCanUndoEitherSectionFirstAcrossIcons() {
        for (boolean reset : List.of(false, true)) {
            for (var first : List.of(PATTERN, PALETTE)) {
                var history = new BrushHistory();
                history.begin(reset ? runoff : blend);
                if (reset) assertEquals(runoff, history.reset(blend));
                else history.rememberChanges(blend, runoff);

                var half = history.previous(first, runoff);
                var second = first == PATTERN ? PALETTE : PATTERN;
                var target = first == PATTERN
                        ? new BrushPreset(blend.settings().withColors(MOSS), runoff.controls())
                        : new BrushPreset(runoff.settings().withColors(STONE), blend.controls());
                assertEquals(target, half);
                assertTrue(history.hasPrevious(second, BrushDraft.icon(half)));
                assertEquals(blend, history.previous(second, half));
                assertFalse(history.hasPrevious(PALETTE, BrushPattern.BLEND));
                assertFalse(history.hasPrevious(PALETTE, BrushPattern.RUNOFF));
                assertFalse(history.hasPrevious(PATTERN, BrushPattern.BLEND));
            }
        }
    }

    @Test void patternUndoCarriesSubsequentPaletteEditsButLeavesOlderIconHistoryInPlace() {
        var history = new BrushHistory();
        history.begin(runoff);
        history.remember(PALETTE, runoff);
        history.switchPattern(runoff);
        history.rememberChanges(blend, runoff);
        var draft = new BrushDraft(runoff.settings());
        var palette = BrushPalette.restore(runoff, false);
        history.remember(PALETTE, runoff);
        palette.paintSlot(draft, 1, "minecraft:clay", BrushColor.MAIN);
        var half = history.previous(PATTERN, draft.snapshot(palette));
        assertEquals("minecraft:clay", half.settings().mix().get(1));
        var unpainted = history.previous(PALETTE, half);
        assertEquals(new BrushPreset(blend.settings().withColors(MOSS), runoff.controls()), unpainted);
        assertEquals(blend, history.previous(PALETTE, unpainted));
        assertFalse(history.hasPrevious(PALETTE, BrushPattern.BLEND));
        assertTrue(history.hasPrevious(PALETTE, BrushPattern.RUNOFF));
    }

    @Test void editingARecentComparisonUsesItsOwnPaletteHistory() {
        var rows = new BrushRows();
        var history = new BrushHistory();
        rows.remember(blend);
        history.begin(blend);
        var comparison = rows.compare(runoff);
        var draft = new BrushDraft(comparison.settings());
        var palette = BrushPalette.restore(comparison, false);
        history.remember(PALETTE, draft.snapshot(palette));
        palette.toggle(2);
        var edited = draft.snapshot(palette);
        rows.remember(edited);
        assertFalse(rows.comparing());
        assertTrue(history.hasPrevious(PALETTE, BrushPattern.RUNOFF));
        assertFalse(history.hasPrevious(PALETTE, BrushPattern.BLEND));
        assertEquals(runoff, history.previous(PALETTE, edited));
    }
}
