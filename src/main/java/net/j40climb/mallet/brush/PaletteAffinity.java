package net.j40climb.mallet.brush;

import net.j40climb.mallet.brush.Pigments.Texture;
import net.j40climb.mallet.brush.Pigments.Tone;

/** Unordered face comparisons. Stock, visible textures and explicit pins belong to the caller. */
record PaletteAffinity(Tone tone, Texture texture) {
    private double chroma() { return Math.hypot(tone.a(), tone.b()); }

    private double lightness(PaletteAffinity other) { return Math.abs(tone.l() - other.tone.l()); }

    private double tint(PaletteAffinity other) { return ColorMatch.tint(tone, other.tone); }

    // Bound the entire row, even when several intermediate shades connect its extremes.
    boolean withinSpan(PaletteAffinity other, boolean natural) {
        double faint = Math.min(chroma(), other.chroma());
        double strong = Math.max(chroma(), other.chroma());
        if (!natural) return lightness(other) <= .18 && tint(other) <= .07
                && (faint >= .025 || strong <= .048);
        if (faint < .025) return lightness(other) <= .15 && strong <= .048 && tint(other) <= .045;
        return lightness(other) <= .20 && strong - faint <= .095 && faint >= .35 * strong
                && tone.a() * other.tone.a() + tone.b() * other.tone.b() >= faint * strong * Math.cos(Math.toRadians(42));
    }

    // Within a valid span, a quiet shade still needs a direct neighbor on the row.
    boolean adjacent(PaletteAffinity other) {
        double light = lightness(other);
        // At similar brightness a subtle hue change can carry the variation.
        // Keep both the neutral guard and the whole-row span in withinSpan.
        double allowance = .015 * Math.max(0, 1 - light / .06);
        double related = Math.max(0, 1 - quietTint(other) / .035);
        return light <= .09 + .035 * related && tint(other) <= .035 + .25 * Math.min(.10, Math.min(chroma(), other.chroma())) + allowance;
    }

    // Split squared tint distance into change in chroma and the remaining
    // angular component. A muted version of a hue still reads as that hue.
    // Near gray the angle is unstable, so retain the full tint distance.
    double quietTint(PaletteAffinity other) {
        double tint = tint(other);
        double low = Math.min(chroma(), other.chroma()), high = Math.max(chroma(), other.chroma());
        if (low < .025) return tint * (1 + .75 * Math.max(0, 1 - high / .05));
        double radial = high - low;
        double angleSquared = Math.max(0, tint * tint - radial * radial);
        return Math.sqrt(angleSquared + .4 * .4 * radial * radial);
    }

    double distance(PaletteAffinity other, boolean natural) {
        double grain = texture.distance(other.texture);
        double symbols = .07 * (texture.motif() + other.texture.motif());
        if (natural) return Math.hypot(ColorMatch.distance(tone, other.tone), grain) + symbols;
        // Near gray, hue angle is unstable. Prioritize tint and allow a little more lightness range.
        double neutral = Math.max(0, 1 - Math.max(chroma(), other.chroma()) / .05);
        double hue = quietTint(other);
        double related = Math.max(0, 1 - hue / .035);
        return Math.hypot(hue * 1.3, lightness(other) * (1 - .5 * Math.max(neutral, related)))
                + symbols + .35 * grain + .08 * (texture.distance(Texture.NONE) + other.texture.distance(Texture.NONE));
    }

    boolean accent(PaletteAffinity other) {
        return lightness(other) <= .03 && tint(other) >= .045
                && Math.max(chroma(), other.chroma()) <= Math.max(.07, Math.min(chroma(), other.chroma()) + .02);
    }

    double accentCost(PaletteAffinity other) {
        return lightness(other) + .125 * (texture.distance(Texture.NONE) + other.texture.distance(Texture.NONE))
                + .15 * texture.distance(other.texture) - .45 * Math.min(.085, tint(other));
    }
}
