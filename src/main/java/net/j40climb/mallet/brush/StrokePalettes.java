package net.j40climb.mallet.brush;

import java.util.*;
import net.j40climb.mallet.edit.Plan.Cell;

/** Drafts belong to a single selection. A fresh stroke reads only its live selection. */
public final class StrokePalettes {
    public record Draft(BrushSettings settings, boolean automatic) {
        /** The hover trial and committed picker choice must resolve to the same palette. */
        public Draft edit(BrushSettings requested, int cells, boolean creative, boolean remix) {
            if (requested.tuning().ordered() && !remix) return new Draft(requested,false);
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

    /** A uniform wall gets a generated palette. On a mixed wall, show the five most common
     * materials, preferring the clicked block for ties, independent of scan order. */
    static List<String> palette(Collection<Cell> cells, String clicked) {
        var counts = new HashMap<String,Integer>();
        for (var cell : cells) counts.merge(Pigments.swatch(cell.block()),1,Integer::sum);
        String anchor = Pigments.swatch(clicked);
        return counts.keySet().stream().sorted(Comparator.<String>comparingInt(counts::get).reversed()
                .thenComparing(id -> !id.equals(anchor)).thenComparing(Comparator.naturalOrder()))
                .limit(5).toList();
    }

    public Draft resolve(Draft fallback, BrushSettings lock, String clicked, Collection<Cell> cells, boolean creative) {
        var controls = fallback.settings();
        var mode = controls.wheelMode();
        var draft = drafts.get(mode);
        if (draft != null) controls = draft.settings();
        if (lock != null) return new Draft(controls.withPalette(lock),false);
        if (draft != null) return draft;
        if (clicked == null) return fallback;
        if (mode.equals("texture")) {
            var mix = palette(cells,clicked);
            var sampled = controls.sampled(mix);
            return mix.size() > 1 ? new Draft(sampled,false)
                    : new Draft(sampled.resample(cells.size(),creative),true);
        }
        String base = mode.equals("depth") ? Pigments.base(clicked) : Pigments.swatch(clicked);
        return new Draft(controls.sampled(List.of(base)),false);
    }
}
