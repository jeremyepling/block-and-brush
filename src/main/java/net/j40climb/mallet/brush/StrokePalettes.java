package net.j40climb.mallet.brush;

import java.util.*;
import java.util.function.Supplier;

/** Drafts belong to a single selection. Only an applied, unlocked palette enters face history. */
public final class StrokePalettes {
    public record Draft(BrushSettings settings, boolean automatic) {}

    private final Map<String,Draft> drafts = new HashMap<>();

    public void put(BrushSettings settings, boolean automatic) {
        drafts.put(settings.wheelMode(),new Draft(settings,automatic));
    }

    public void clear() {
        drafts.clear();
    }

    /** A null clicked block keeps the editor's default palette (offhand, preset or recalled roof). */
    public Draft resolve(Draft fallback, BrushSettings lock, Supplier<SurfaceSamples.Sample> history,
                         String clicked, int cells, boolean creative) {
        var controls = fallback.settings();
        var mode = controls.wheelMode();
        var draft = drafts.get(mode);
        if (draft != null && draft.settings().mix().stream().allMatch(id -> Pigments.paintable(id,creative)))
            controls = draft.settings();
        else draft = null;
        if (lock != null) return new Draft(controls.withPalette(lock),false);
        if (draft != null) return draft;
        var previous = history.get();
        boolean texture = mode.equals("texture");
        if (previous != null && previous.mix().stream().allMatch(id -> Pigments.paintable(id,creative)))
            return new Draft(controls.sampled(previous.mix()),creative && texture && previous.automatic());
        if (clicked == null) return fallback;
        var base = mode.equals("depth") ? Pigments.base(clicked) : Pigments.swatch(clicked);
        var colors = texture ? Pigments.mix(base,Set.of(),cells,creative) : List.of(base);
        return new Draft(controls.sampled(colors),creative && texture);
    }
}
