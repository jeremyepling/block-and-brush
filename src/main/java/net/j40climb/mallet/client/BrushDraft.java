package net.j40climb.mallet.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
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
    boolean reversed, ordered;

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
    }

    BrushSettings settings() {
        return new BrushSettings(mode, pattern, mix, false, intensity, size, reach, seed,
                new BrushSettings.Tuning(weight, range, variation, reversed, ordered));
    }

    void colors(List<String> colors) {
        var treatment = settings().withColors(colors);
        mix.clear();
        mix.addAll(treatment.mix());
        reversed = treatment.tuning().reversed();
        ordered = true;
    }

    void choose(int index, String material) {
        int existing = mix.indexOf(material);
        if (index == mix.size()) {
            if (existing < 0 && index < BrushSettings.MAX_MIX) mix.add(material);
        } else if (existing >= 0) Collections.swap(mix, index, existing);
        else mix.set(index, material);
    }

    void remove(int index) {
        if (mix.size() > 1) mix.remove(index);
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
