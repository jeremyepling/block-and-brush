package net.j40climb.mallet.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.j40climb.mallet.brush.BrushPreview;
import net.j40climb.mallet.brush.BrushSettings;

/** Mutable only inside one editor. A server revision must match the draft before confirmation. */
final class BrushDraft {
    String mode, pattern;
    BrushSettings.Shape shape;
    final List<String> mix;
    boolean darker, similar;
    int intensity, size, reach, depth, mask;
    long seed;
    final String[] overrides;

    BrushDraft(BrushSettings value) {
        mode = value.mode();
        pattern = value.pattern();
        shape = value.shape();
        mix = new ArrayList<>(value.mix());
        darker = value.darker();
        intensity = value.intensity();
        size = value.size();
        reach = value.reach();
        depth = value.depth();
        seed = value.seed();
        mask = value.mask();
        similar = value.similar();
        overrides = new String[] { value.stairs(), value.walls(), value.slabs() };
    }

    BrushSettings settings() {
        return new BrushSettings(mode, pattern, mix, darker, intensity, size, reach, seed, depth, mask,
                similar, overrides[0], overrides[1], overrides[2], shape);
    }

    void cycleShape() {
        var options = BrushSettings.Shape.values();
        shape = options[(shape.ordinal() + 1) % options.length];
    }

    void choose(int index, String material) {
        int existing = mix.indexOf(material);
        if (index == mix.size()) {
            if (existing < 0 && index < 5) mix.add(material);
        } else if (existing >= 0) Collections.swap(mix, index, existing);
        else mix.set(index, material);
    }

    void remove(int index) {
        if (mix.size() > 1) mix.remove(index);
    }

    void adjust(String key, int delta) {
        switch (key) {
            case "intensity" -> intensity = Math.clamp(intensity + delta * 5,0,100);
            case "depth" -> depth = Math.clamp(depth + delta * 5,0,100);
            case "size" -> size = Math.clamp(size + delta,1,12);
            case "reach" -> reach = Math.clamp(reach + delta,1,12);
            default -> throw new IllegalArgumentException(key);
        }
    }

    void preset(int amount, int kinds) {
        depth = amount;
        mask = kinds;
    }

    static int missing(BrushPreview preview, String id) {
        int required = preview.costs().getOrDefault(id, 0);
        if (preview.creative() || required <= 0) return 0;
        return Math.max(0, required - preview.stock().getOrDefault(id, 0));
    }

    static int missing(BrushPreview preview) {
        return preview.costs().keySet().stream().mapToInt(id -> missing(preview, id)).sum();
    }
}
