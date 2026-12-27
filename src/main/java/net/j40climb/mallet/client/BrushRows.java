package net.j40climb.mallet.client;

import java.util.EnumMap;
import java.util.Set;
import net.j40climb.mallet.brush.PaletteBuilder;
import net.j40climb.mallet.brush.Pigments;
import net.j40climb.mallet.brush.BrushPreset;
import net.j40climb.mallet.brush.BrushSettings;

/** A selection owns its working copy and optional comparison. The brush owns all saved entries. */
final class BrushRows {
    private final EnumMap<BrushPattern, BrushPreset> patterns = new EnumMap<>(BrushPattern.class);
    private BrushPattern working;
    private BrushPreset comparison;

    BrushPreset selected() { return comparison; }
    boolean comparing() { return comparison != null; }

    // Only restore editor metadata if the wheel or server has not changed the treatment.
    BrushPalette reopen(BrushDraft draft, String source, boolean inventory) {
        if (comparing() && comparison.settings().equals(draft.settings())) return BrushPalette.restore(comparison, inventory);
        var cached = patterns.get(BrushPattern.of(draft));
        if (cached != null && cached.settings().equals(draft.settings())) {
            comparison = null;
            working = BrushPattern.of(draft);
            return BrushPalette.restore(cached, inventory);
        }
        var palette = new BrushPalette(draft, source);
        palette.steps = Math.max(BrushSettings.DEFAULT_MIX_SIZE, palette.colors.size());
        palette.inventory = inventory;
        remember(draft.snapshot(palette));
        return palette;
    }

    BrushPalette load(BrushPreset preset, boolean inventory) {
        var palette = BrushPalette.restore(preset, inventory);
        remember(preset);
        return palette;
    }

    void remember(BrushPreset preset) {
        comparison = null;
        working = BrushDraft.icon(preset);
        patterns.put(working, preset);
    }

    // One draft per icon, scoped to this selection. A new pattern inherits pins.
    // Returning to a pattern restores its own material and layout shuffles.
    BrushPreset switchTo(BrushPattern goal, BrushDraft current, BrushPalette palette,
                      Set<String> available, boolean creative, Pigments.Faces faces) {
        var prior = patterns.get(goal);
        if (prior != null) return prior;
        var draft = new BrushDraft(current.settings());
        draft.pattern(goal);
        var next = palette.copy();
        var choices = PaletteBuilder.Style.options(goal.pattern);
        if (goal != BrushPattern.SOLID && (!choices.equals(PaletteBuilder.Style.options(current.pattern))
                || !choices.contains(next.style))) {
            next.style = choices.getFirst();
            if (next.scheme != PaletteBuilder.Scheme.SAMPLED && next.prepareMatches(available, creative, faces))
                next.adapt(draft, available, creative, faces);
        }
        return draft.snapshot(next);
    }

    BrushPreset compare(BrushPreset entry) {
        comparison = entry.equals(comparison) ? null : entry;
        return comparing() ? comparison : patterns.get(working);
    }
}
