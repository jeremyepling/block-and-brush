package net.j40climb.mallet.brush;

import java.util.*;
import java.util.function.Supplier;

/** Drafts belong to a single selection. Only an applied, unlocked palette enters face history. */
public final class StrokePalettes {
    public record Draft(BrushSettings settings, boolean automatic) {
        /** The hover trial and committed picker choice must resolve to the same palette. */
        public Draft edit(BrushSettings requested, int cells, boolean creative, boolean remix) {
            boolean same = settings.mix().equals(requested.mix());
            boolean anchorOnly = !same && settings.mix().size() == requested.mix().size()
                    && settings.mix().subList(1,settings.mix().size()).equals(requested.mix().subList(1,requested.mix().size()));
            boolean regenerate = remix || automatic && (creative && anchorOnly
                    || same && settings.gradient() != requested.gradient());
            if (regenerate && requested.wheelMode().equals("texture"))
                return new Draft(requested.resample(cells,creative),true);
            return new Draft(requested,automatic && same);
        }
    }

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
            return new Draft(controls.sampled(previous.mix()),texture && previous.automatic());
        if (clicked == null) return fallback;
        var base = mode.equals("depth") ? Pigments.base(clicked) : Pigments.swatch(clicked);
        var sampled = controls.sampled(List.of(base));
        return new Draft(texture ? sampled.resample(cells,creative) : sampled,texture);
    }
}
