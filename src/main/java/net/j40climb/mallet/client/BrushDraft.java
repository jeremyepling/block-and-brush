package net.j40climb.mallet.client;

import java.util.ArrayList;
import java.util.List;
import net.j40climb.mallet.brush.BrushPreset;
import net.j40climb.mallet.brush.BrushPreview;
import net.j40climb.mallet.brush.BrushSettings;

/** Mutable only inside one editor. A server revision must match the draft before confirmation. */
final class BrushDraft {
    String mode, pattern;
    final List<String> mix;
    final int intensity;
    int size, reach;
    long seed;
    int weight, range, variation;
    boolean reversed, ordered, smooth;

    BrushDraft(BrushSettings value) {
        mode = value.mode();
        pattern = value.pattern();
        mix = new ArrayList<>(value.mix());
        intensity = value.intensity();
        size = value.size();
        reach = value.reach();
        seed = value.seed();
        var tuning = value.tuning();
        weight = tuning.weight();
        range = tuning.range();
        variation = tuning.variation();
        reversed = tuning.reversed();
        ordered = tuning.ordered();
        smooth = tuning.smooth();
    }

    BrushSettings settings() {
        return new BrushSettings(mode, pattern, mix, false, intensity, size, reach, seed,
                new BrushSettings.Tuning(weight, range, variation, reversed, ordered, smooth));
    }

    // Undo, selection drafts and saved rows all use the same immutable treatment.
    BrushPreset snapshot(BrushPalette palette) {
        return new BrushPreset(settings(), palette.controls());
    }

    static BrushPattern icon(BrushPreset preset) {
        return BrushPattern.of(preset.settings().mode(), preset.settings().pattern());
    }

    void pattern(BrushPattern goal) {
        // Freeze legacy display order before changing the placement algorithm.
        if (!ordered) colors(settings().paletteStrip());
        // Only new pattern drafts get defaults. Reopening a saved draft
        // restores its exact reach without going through this transition.
        if (goal == BrushPattern.RUNOFF) reach = BrushSettings.RUNOFF_REACH;
        else if (pattern.equals("runoff")) reach = BrushSettings.DEFAULT_REACH;
        mode = goal.mode;
        pattern = goal == BrushPattern.SOLID ? "patches" : goal.pattern;
    }

    void colors(List<String> colors) {
        var treatment = settings().withColors(colors);
        mix.clear();
        mix.addAll(treatment.mix());
        reversed = treatment.tuning().reversed();
        ordered = true;
    }

    static int missing(BrushPreview preview, String id) {
        return preview.creative() ? 0 : HudSupplies.missing(
                preview.costs().getOrDefault(id, 0), preview.stock().getOrDefault(id, 0));
    }

    static int missing(BrushPreview preview) {
        if (preview.creative()) return 0;
        return preview.costs().keySet().stream().mapToInt(id -> missing(preview, id)).sum();
    }
}
