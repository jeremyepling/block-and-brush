package net.j40climb.mallet.brush;

import java.util.HashSet;
import java.util.List;
import java.util.SplittableRandom;
import java.util.function.Function;
import net.j40climb.mallet.brush.Pigments.Tone;

/** Perceptual matching is independent of material names, picker groups and painting patterns. */
public final class ColorMatch {
    private ColorMatch() {}

    public static double squared(Tone x, Tone y) {
        double l = x.l() - y.l(), a = x.a() - y.a(), b = x.b() - y.b();
        return l * l + a * a + b * b;
    }

    static double tint(Tone x, Tone y) {
        return Math.hypot(x.a() - y.a(), x.b() - y.b());
    }

    static double distance(Tone x, Tone y) { return Math.sqrt(squared(x, y)); }

    /** Input is sorted by distance. Measure a neighborhood in distinct colors so that a
     * material with many identical sprites cannot shrink the pool. Keep complete ties. */
    static List<String> neighborhood(List<String> sorted, Tone anchor, Function<String,Tone> tone, int needed) {
        var colors = new HashSet<Integer>();
        double radius = Double.POSITIVE_INFINITY;
        for (int i = 0; i < sorted.size(); i++) {
            var candidate = tone.apply(sorted.get(i));
            double distance = distance(anchor, candidate);
            if (distance > radius) return sorted.subList(0, i);
            if (colors.add(candidate.rgb()) && colors.size() == needed)
                radius = Math.max(.04, distance * 1.5);
        }
        return sorted;
    }

    /** One jitter per color, with a fair draw among equally good faces. Seed zero is exact. */
    static final class Best {
        private final int seed;
        private final SplittableRandom ties;
        private final double variation;
        private double score = Double.POSITIVE_INFINITY;
        private int matches;
        private String choice;

        Best(int seed, double variation) {
            this.seed = seed;
            this.variation = variation;
            ties = new SplittableRandom(seed);
        }

        void consider(String id, Tone tone, double cost) {
            if (seed != 0) cost += new SplittableRandom(seed ^ tone.rgb()).nextDouble() * variation;
            if (cost < score) matches = 1;
            if (cost < score || cost == score && seed != 0 && ties.nextInt(++matches) == 0) {
                score = cost;
                choice = id;
            }
        }

        String orElse(String fallback) { return choice == null ? fallback : choice; }
    }
}
