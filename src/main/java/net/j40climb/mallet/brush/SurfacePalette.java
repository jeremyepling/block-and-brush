package net.j40climb.mallet.brush;

import java.util.List;

/** Compare complete automatic rows on one surface. Lower cost wins. */
final class SurfacePalette {
    private SurfacePalette() {}

    // Quiet rows can repeat a soft grain, but avoid spending several slots on
    // almost indistinguishable shades. Natural still favors texture diversity.
    static double redundancy(PaletteAffinity a, PaletteAffinity b, boolean natural) {
        var first = a.texture();
        var other = b.texture();
        double grain = Math.hypot(first.distance(other), first.structure(other));
        if (natural) return Math.max(0, 1 - grain / .042);
        double sameGrain = Math.max(0, 1 - grain / .02);
        double sameShade = Math.max(0, 1 - ColorMatch.distance(a.tone(), b.tone()) / .032);
        return .3 * sameGrain + .7 * sameShade;
    }

    static double cost(List<PaletteAffinity> row, boolean natural) {
        int n = row.size();
        if (n < 2) return 0;
        double pairs = 0, tint = 0, light = 0, grain = 0, repeated = 0, jumps = 0, distractions = 0;
        for (int i = 1; i < n; i++) {
            var current = row.get(i);
            var detail = current.texture();
            double nearest = 0;
            for (int j = 0; j < i; j++) {
                var other = row.get(j);
                // Four mutually similar companions can outvote the sampled wall.
                // Weight its closest companions most while still comparing every pair.
                double weight = j == 0 ? n - i + (i == 1 ? 1 : 0) : 1;
                pairs += weight;
                double value = Math.abs(current.tone().l() - other.tone().l());
                double hue = natural ? ColorMatch.tint(current.tone(), other.tone())
                        : current.quietTint(other) * (1 - .5 * Math.max(0, 1 - value / .06));
                tint += weight * hue;
                // A small lightness step gives two similar tints distinct roles on the wall.
                light += weight * (natural ? value : Math.abs(value - .034));
                double structure = detail.structure(other.texture());
                grain += weight * Math.hypot(detail.distance(other.texture()), natural ? structure : .35 * structure);
                nearest = Math.max(nearest, redundancy(current, other, natural));
                if (j == i - 1) jumps += Math.hypot(value, hue);
            }
            repeated += nearest;
            // Give a conspicuous texture less space in the high-coverage slots.
            double contrast = Math.max(detail.chroma() / .025, Math.max(detail.lightness() / .085, detail.edges() / .10));
            distractions += (Math.max(0, contrast - .7) + 2.5 * detail.motif()) * (n - i) * 2 / n;
        }
        double cohesion = .35 * tint / (natural ? .12 : .07) + .20 * light / (natural ? .25 : .18)
                + .15 * grain / .16;
        return cohesion / pairs + (.15 * repeated + .10 * jumps / (natural ? .15 : .09)
                + .05 * distractions) / (n - 1);
    }
}
