package net.j40climb.mallet.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import net.j40climb.mallet.brush.PaletteBuilder;
import net.j40climb.mallet.brush.Pigments;
import net.j40climb.mallet.client.BrushPalette.Suggestion;

/** A snapshot of the actual clickable rows. Shuffling these never edits the stroke seed. */
record BrushChoices(List<Suggestion> rows) {
    static final int COUNT = 7;

    static BrushChoices build(BrushPalette source, BrushPattern goal, Set<String> available,
                              boolean creative, Pigments.Faces raw, BrushChoices previous) {
        var selected = source.current();
        var palette = source.copy();
        if (palette.rows.full() || palette.inventory && available.isEmpty()
                || !palette.prepareMatches(available, creative, raw))
            return palette.rows.arrange(selected, palette.selected, List.of());
        var faces = palette.pick().matching(raw);
        var choices = new ArrayList<Suggestion>();
        var seen = new HashSet<List<String>>();
        seen.add(selected.colors());
        palette.rows.excludeLocked(seen);
        if (previous != null) for (var row : previous.rows()) seen.add(row.colors());

        int first = palette.generation * 37 + goal.ordinal() * 101 + 1;
        boolean solid = goal == BrushPattern.SOLID && palette.locked.isEmpty();
        boolean blend = !solid && palette.scheme == PaletteBuilder.Scheme.BLEND;
        if (blend && BrushLayout.canShuffleColors(palette)) {
            var matches = PaletteBuilder.blend(palette.anchor(true), palette.locked, available, creative, faces, palette.style);
            fillBlend(matches, palette.steps, first, choices, seen, selected);
        } else if (!solid && BrushLayout.canShuffleColors(palette)) {
            boolean weather = goal.mode.equals("weather") && palette.scheme == PaletteBuilder.Scheme.GRADIENT;
            for (int i = 0; i < 24 && choices.size() < COUNT - 1; i++) {
                int seed = first + i;
                String end = palette.anchor(false);
                if (weather && end == null) {
                    boolean moss = goal == BrushPattern.GROUND && i % 2 == 0;
                    end = PaletteBuilder.weatherEnd(palette.anchor(true), available, creative, faces, moss, seed);
                    if (moss && end == null) continue;
                }
                var next = palette.roll(seed, available, creative, faces, end);
                if (seen.add(next.colors())) choices.add(next);
            }
        }
        if (choices.size() < COUNT - 1) {
            boolean freeRamp = palette.scheme == PaletteBuilder.Scheme.GRADIENT
                    && palette.end == null && palette.locked.isEmpty();
            if (solid || freeRamp) {
                // Solid has no fixed first stop. Include the closest replacement
                // when the selected face itself was excluded by the filter.
                String anchor = solid ? source.anchor(true) : palette.anchor(true);
                var neighbors = PaletteBuilder.neighbors(anchor, available, creative, faces);
                if (freeRamp && !solid) {
                    // A short ramp can have very few interiors to vary. Try different endpoints.
                    var ends = new ArrayList<>(neighbors);
                    double light = PaletteBuilder.lightness(palette.start, faces);
                    boolean darker = goal.mode.equals("weather") && light > .42;
                    ends.removeIf(id -> {
                        double delta = light - PaletteBuilder.lightness(id, faces);
                        return (darker ? delta : Math.abs(delta)) < .10;
                    });
                    var pool = new ArrayList<>(PaletteBuilder.neighborhood(palette.anchor(true), ends, faces, COUNT - 1));
                    Collections.shuffle(pool, new Random(first));
                    for (String end : pool) {
                        var next = palette.roll(first++, available, creative, faces, end);
                        if (seen.add(next.colors())) choices.add(next);
                        if (choices.size() == COUNT - 1) break;
                    }
                } else {
                    var pool = new ArrayList<>(PaletteBuilder.neighborhood(anchor, neighbors, faces, COUNT - 1));
                    Collections.shuffle(pool, new Random(first));
                    for (String id : pool) {
                        if (seen.add(List.of(id))) choices.add(new Suggestion(first++, List.of(id)));
                        if (choices.size() == COUNT - 1) break;
                    }
                }
            }
        }
        // Limited stock or pinned endpoints can leave fewer than six new combinations.
        // Prefer keeping the old alternatives to inventing stock or duplicating rows.
        if (!blend && previous != null) for (var row : previous.rows()) {
            if (choices.size() == COUNT - 1) break;
            if (row.colors().isEmpty() || row.colors().equals(selected.colors()) || palette.rows.reserved(row.colors()))
                continue;
            // A former manual selection may be unavailable or unsupported as a suggestion.
            if (row.colors().stream().allMatch(id -> BrushPalette.eligible(id, creative, faces)
                    && (available.isEmpty() || available.contains(Pigments.swatch(id))) && faces.supported(Pigments.swatch(id))))
                choices.add(row);
        }
        return palette.rows.arrange(selected, palette.selected, choices);
    }

    // Try shorter mixes before repeating an old row. Only reuse choices generated from
    // the current stock and pins, as the previous selection may have been hand-painted.
    private static void fillBlend(PaletteBuilder.Blend matches, int steps, int first,
                                  List<Suggestion> choices, Set<List<String>> seen, Suggestion selected) {
        if (matches.pool().isEmpty()) return;
        var repeats = new ArrayList<Suggestion>();
        var permutations = new ArrayList<Suggestion>();
        var tried = new HashSet<List<String>>();
        var families = new HashSet<Set<String>>();
        families.add(Set.copyOf(selected.colors()));
        int fixed = 1;
        for (int pin : matches.locked().keySet()) if (pin > 0) fixed++;
        int lastPin = matches.locked().isEmpty() ? 0 : Collections.max(matches.locked().keySet());
        int longest = Math.min(steps, fixed + matches.pool().size());
        for (int size = longest; size > Math.max(fixed, lastPin); size--) {
            for (int i = 0; i < 48; i++) {
                int seed = first++;
                var colors = matches.roll(size, seed);
                if (colors.size() < 2 || new HashSet<>(colors).size() < colors.size()) break;
                if (colors.equals(selected.colors()) || !tried.add(colors)) continue;
                var match = selected.pick().forEndpoints(matches.anchor(), matches.locked().get(size - 1));
                var row = new Suggestion(seed, colors, matches.anchor(), null, match);
                // Different material sets offer more variety than reordering the same blocks.
                if (!seen.add(colors)) repeats.add(row);
                else if (!families.add(Set.copyOf(colors))) permutations.add(row);
                else choices.add(row);
                if (choices.size() == COUNT - 1) return;
            }
        }
        permutations.addAll(repeats);
        for (var row : permutations) {
            choices.add(row);
            if (choices.size() == COUNT - 1) break;
        }
    }
}
