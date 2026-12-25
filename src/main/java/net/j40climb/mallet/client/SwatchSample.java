package net.j40climb.mallet.client;

import it.unimi.dsi.fastutil.ints.Int2LongOpenHashMap;
import java.util.Arrays;
import java.util.List;
import java.util.function.IntBinaryOperator;
import net.j40climb.mallet.brush.Pigments.Tone;

/** Alpha-weighted OKLab population variances over the full source image, before tint or lighting. */
public record SwatchSample(long pixelCount, double colorVariance, double lightnessVariance, List<Tone> components) {
    private static final double MIN_SEPARATION = .08;
    private static final double MIN_ACCENT_SHARE = .02;

    public static SwatchSample measure(int width, int height, IntBinaryOperator argb) {
        // One native read per pixel. Repeated colors share a conversion and a clustering vote.
        var counts = new Int2LongOpenHashMap();
        for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) {
            int pixel = argb.applyAsInt(x, y);
            int alpha = pixel >>> 24;
            if (alpha != 0) counts.addTo(pixel & 0xffffff, alpha);
        }
        long pixels = (long) width * height;
        if (counts.isEmpty()) return new SwatchSample(pixels, 0, 0, List.of());
        int[] keys = counts.keySet().toIntArray();
        Arrays.sort(keys);
        var colors = new Tone[keys.length];
        var weights = new long[keys.length];
        double weight = 0, meanL = 0, meanA = 0, meanB = 0, lightness = 0, color = 0;
        for (int i = 0; i < keys.length; i++) {
            Tone t = colors[i] = Tone.of(keys[i]);
            long alpha = weights[i] = counts.get(keys[i]);
            // Weighted Welford update keeps color spread independent of brightness.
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
        var mean = new Tone(0, meanL, meanA, meanB);
        return new SwatchSample(pixels, color / weight, lightness / weight, split(colors, weights, mean));
    }

    // Deterministic two-means in OKLab. Main and accent are extra search keys only.
    private static List<Tone> split(Tone[] colors, long[] weights, Tone mean) {
        if (colors.length < 2) return List.of();
        Tone second = farthest(colors, mean), first = farthest(colors, second);
        var left = new Cluster();
        var right = new Cluster();
        for (int step = 0; step < 50; step++) {
            left.clear();
            right.clear();
            for (int i = 0; i < colors.length; i++) {
                Tone t = colors[i];
                var side = distance(first, t) <= distance(second, t) ? left : right;
                side.add(t, weights[i]);
            }
            if (left.weight == 0 || right.weight == 0) return List.of();
            var a = left.center();
            var b = right.center();
            if (a.equals(first) && b.equals(second)) break;
            first = a;
            second = b;
        }
        if (Math.hypot(first.a() - second.a(), first.b() - second.b()) < MIN_SEPARATION) return List.of();
        Cluster main = left.weight >= right.weight ? left : right;
        Cluster accent = main == left ? right : left;
        // A tiny speck or a nearly transparent edge should not add a search result.
        if (main.weight < 2 * accent.weight
                || accent.weight < MIN_ACCENT_SHARE * (main.weight + accent.weight)) return List.of();
        return List.of(main.tone(), accent.tone());
    }

    private static Tone farthest(Tone[] colors, Tone target) {
        Tone result = colors[0];
        double best = -1;
        for (Tone t : colors) {
            double d = distance(t, target);
            if (d > best) {
                result = t;
                best = d;
            }
        }
        return result;
    }

    private static double distance(Tone x, Tone y) {
        double l = x.l() - y.l(), a = x.a() - y.a(), b = x.b() - y.b();
        return l * l + a * a + b * b;
    }

    private static final class Cluster {
        long weight;
        double l, a, b, red, green, blue;

        void clear() {
            weight = 0;
            l = a = b = red = green = blue = 0;
        }

        void add(Tone t, long w) {
            weight += w;
            l += t.l() * w;
            a += t.a() * w;
            b += t.b() * w;
            red += Tone.linear(t.rgb() >> 16) * w;
            green += Tone.linear(t.rgb() >> 8) * w;
            blue += Tone.linear(t.rgb()) * w;
        }

        Tone center() { return new Tone(0, l / weight, a / weight, b / weight); }

        Tone tone() {
            return Tone.of(BrushLayout.channel(red / weight) << 16 | BrushLayout.channel(green / weight) << 8
                    | BrushLayout.channel(blue / weight));
        }
    }
}
