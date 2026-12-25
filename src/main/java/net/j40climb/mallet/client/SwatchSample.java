package net.j40climb.mallet.client;

import java.util.function.IntBinaryOperator;
import net.j40climb.mallet.brush.Pigments.Tone;

/** Alpha-weighted OKLab population variances over the full source image, before tint or lighting. */
public record SwatchSample(long pixelCount, double colorVariance, double lightnessVariance) {
    public static SwatchSample measure(int width, int height, IntBinaryOperator argb) {
        double weight = 0, meanL = 0, meanA = 0, meanB = 0, lightness = 0, color = 0;
        for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) {
            int pixel = argb.applyAsInt(x, y);
            int alpha = pixel >>> 24;
            if (alpha == 0) continue;

            // Weighted Welford update. Keep the spread on the two color axes
            // separate from contrast so equal-lightness colors still register.
            Tone t = Tone.of(pixel & 0xffffff);
            double dl = t.l() - meanL, da = t.a() - meanA, db = t.b() - meanB;
            double fraction = alpha / (weight + alpha);
            double scale = weight * fraction;
            lightness += scale * dl * dl;
            color += scale * (da * da + db * db);
            meanL += fraction * dl;
            meanA += fraction * da;
            meanB += fraction * db;
            weight += alpha;
        }
        long pixels = (long) width * height;
        if (weight == 0) return new SwatchSample(pixels, 0, 0);
        return new SwatchSample(pixels, color / weight, lightness / weight);
    }
}
