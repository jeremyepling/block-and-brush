package net.j40climb.mallet.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import net.j40climb.mallet.brush.BrushPreview;
import net.j40climb.mallet.brush.BrushSettings;
import net.j40climb.mallet.brush.Pigments;

/** Mutable only inside one editor. A server revision must match the draft before confirmation. */
final class BrushDraft {
    String mode, pattern;
    BrushSettings.Shape shape;
    final List<String> mix;
    boolean similar, preserveShape;
    int intensity, size, reach, depth, mask;
    long seed;
    final String[] overrides;
    int weight, range, variation;
    boolean reversed, ordered;

    BrushDraft(BrushSettings value) {
        mode = value.mode();
        pattern = value.pattern();
        shape = value.shape();
        mix = new ArrayList<>(value.mix());
        intensity = value.intensity();
        size = value.size();
        reach = value.reach();
        depth = value.depth();
        seed = value.seed();
        mask = value.mask();
        similar = value.similar();
        preserveShape = value.preserveShape();
        overrides = new String[] { value.stairs(), value.walls(), value.slabs() };
        var tuning = value.tuning();
        weight = tuning.weight();
        range = tuning.range();
        variation = tuning.variation();
        reversed = tuning.reversed();
        ordered = tuning.ordered();
    }

    BrushSettings settings() {
        return new BrushSettings(mode, pattern, mix, false, intensity, size, reach, seed, depth, mask,
                similar, overrides[0], overrides[1], overrides[2], shape,
                new BrushSettings.Tuning(weight, range, variation, reversed, ordered), preserveShape);
    }

    void cycleShape(Set<BrushSettings.Shape> present) {
        var options = BrushSettings.Shape.values();
        do {
            shape = options[(shape.ordinal() + 1) % options.length];
        } while (shape != BrushSettings.Shape.ALL && !present.contains(shape));
    }

    // The first stored swatch remains the remix anchor, even when it appears halfway along a gradient.
    static int[] swatchSlots(BrushSettings value) {
        var mix = value.mix();
        var shades = value.gradient() ? Pigments.orderedGradient(value) : mix;
        int[] slots = new int[shades.size()];
        int used = 0;
        for (int i = 0; i < shades.size(); i++) {
            for (int j = 0; j < mix.size(); j++) {
                if ((used & 1 << j) == 0 && mix.get(j).equals(shades.get(i))) {
                    slots[i] = j;
                    used |= 1 << j;
                    break;
                }
            }
        }
        return slots;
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

    int value(String key) {
        return switch (key) {
            case "intensity" -> intensity;
            case "depth" -> depth;
            case "size" -> size;
            case "reach" -> reach;
            case "weight" -> baseWeight();
            case "range" -> range;
            case "variation" -> variation;
            default -> throw new IllegalArgumentException(key);
        };
    }

    void adjust(String key, int delta) {
        int next = BrushSettings.Scale.of(key).adjust(value(key), delta);
        switch (key) {
            case "intensity" -> intensity = next;
            case "depth" -> depth = next;
            case "size" -> size = next;
            case "reach" -> reach = next;
            case "weight" -> weight = next;
            case "range" -> range = next;
            case "variation" -> variation = next;
            default -> throw new IllegalArgumentException(key);
        }
    }

    int baseWeight() {
        return weight < 0 ? BrushSettings.Tuning.DEFAULT.weight() : weight;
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
