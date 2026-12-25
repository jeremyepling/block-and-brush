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

    static BrushChoices build(BrushPalette palette, BrushPattern goal, Set<String> available,
                              boolean creative, Pigments.Faces faces, BrushChoices previous) {
        var selected = new Suggestion(palette.seed, palette.colors);
        if (palette.inventory && available.isEmpty()) return new BrushChoices(List.of(selected));
        var choices = new ArrayList<Suggestion>();
        var seen = new HashSet<List<String>>();
        seen.add(selected.colors());
        if (previous != null) for (var row : previous.rows()) seen.add(row.colors());

        int first = palette.generation * 37 + goal.ordinal() * 101 + 1;
        boolean solid = goal == BrushPattern.SOLID && palette.locked.isEmpty();
        if (!solid && BrushLayout.canShuffleColors(palette)) {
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
                if (palette.scheme == PaletteBuilder.Scheme.BLEND
                        && new HashSet<>(next.colors()).size() < next.colors().size()) break;
                if (seen.add(next.colors())) choices.add(next);
            }
        }
        if (choices.size() < COUNT - 1) {
            boolean freeRamp = palette.scheme == PaletteBuilder.Scheme.GRADIENT
                    && palette.end == null && palette.locked.isEmpty();
            if (solid || palette.scheme == PaletteBuilder.Scheme.BLEND || freeRamp) {
                var neighbors = PaletteBuilder.neighbors(palette.anchor(true), available, creative, faces);
                if (freeRamp && !solid) {
                    // A short ramp can have very few interiors to vary. Try different endpoints.
                    var ends = new ArrayList<>(neighbors);
                    double light = PaletteBuilder.lightness(palette.start, faces);
                    boolean darker = goal.mode.equals("weather") && light > .42;
                    ends.removeIf(id -> {
                        double delta = light - PaletteBuilder.lightness(id, faces);
                        return (darker ? delta : Math.abs(delta)) < .10;
                    });
                    var pool = ends.subList(0, Math.min(24, ends.size()));
                    Collections.shuffle(pool, new Random(first));
                    for (String end : pool) {
                        var next = palette.roll(first++, available, creative, faces, end);
                        if (seen.add(next.colors())) choices.add(next);
                        if (choices.size() == COUNT - 1) break;
                    }
                } else fillNearby(palette, solid, first, neighbors, choices, seen);
            }
        }
        // Limited stock or pinned endpoints can leave fewer than six new combinations.
        // Prefer keeping the old alternatives to inventing stock or duplicating rows.
        if (previous != null) for (var row : previous.rows()) {
            if (choices.size() == COUNT - 1) break;
            if (!row.colors().equals(selected.colors())) choices.add(row);
        }
        choices.add(Math.min(palette.selected, choices.size()), selected);
        return new BrushChoices(List.copyOf(choices));
    }

    // Some saturated colors have just one or two neighbors inside the Blend band.
    // Widen only the suggested rows, keeping the selected palette, pinned slots and inventory exact.
    private static void fillNearby(BrushPalette palette, boolean solid, int first, List<String> neighbors,
                                   List<Suggestion> choices, Set<List<String>> seen) {
        var pool = new ArrayList<>(neighbors.subList(0, Math.min(neighbors.size(), solid ? 24 : 14)));
        pool.removeAll(palette.locked.values());
        if (solid) pool.remove(palette.colors.getFirst());
        var random = new Random(first);
        for (int i = 0; i < 36 && choices.size() < COUNT - 1 && !pool.isEmpty(); i++) {
            Collections.shuffle(pool, random);
            var colors = new ArrayList<String>();
            if (solid) {
                colors.add(pool.removeLast());
            } else {
                colors.add(palette.anchor(true));
                int n = 0;
                for (int slot = 1; slot < palette.steps; slot++) {
                    if (palette.locked.containsKey(slot)) colors.add(palette.locked.get(slot));
                    else if (n < pool.size()) colors.add(pool.get(n++));
                    else break;
                }
                if (colors.size() < palette.steps && !palette.locked.isEmpty()) break;
                if (colors.size() < 2) break;
            }
            if (seen.add(colors)) choices.add(new Suggestion(first + i, List.copyOf(colors)));
        }
    }
}
