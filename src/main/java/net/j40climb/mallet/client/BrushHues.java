package net.j40climb.mallet.client;

import java.util.*;
import net.j40climb.mallet.brush.ColorMatch;
import net.j40climb.mallet.brush.Pigments.Tone;
import net.j40climb.mallet.client.BrushColors.Block;

/** Primary hue depends only on the face. Overlap is a browser-only view of eligible colors. */
final class BrushHues {
    // Upper bounds in hue order, with red straddling zero and lighter pinks wrapping to purple.
    private static final double[] EDGES = {33, 78, 123, 168, 295, 348};
    static final int COLUMNS = 1 + EDGES.length;
    private static final int NEIGHBORS = 5;
    private static final double CLOSE = .025, TINT = .015, EDGE_DEGREES = 3;

    private BrushHues() {}

    private static double hue(Tone tone) {
        return (Math.toDegrees(Math.atan2(tone.b(), tone.a())) + 360) % 360;
    }

    static int column(Tone tone) {
        if (Math.hypot(tone.a(), tone.b()) < Math.max(.027, .02 + .02 * tone.l())) return 0;
        double angle = hue(tone);
        if (angle >= EDGES[EDGES.length - 1] || angle < 12) return tone.l() >= .65 ? EDGES.length : 1;
        for (int i = 0; i < EDGES.length; i++) if (angle < EDGES[i]) return i + 1;
        throw new IllegalArgumentException("Invalid hue");
    }

    private record Sample(Tone tone, int column) {}

    static Map<Integer, Integer> overlap(List<Block> faces) {
        // Rank each RGB once, with a stable order for ties. Duplicate sprites cannot add votes.
        var distinct = new TreeMap<Integer, Sample>();
        for (var face : faces) {
            var tone = face.tone();
            int family = column(tone);
            if (family != 0) distinct.putIfAbsent(tone.rgb(), new Sample(tone, family));
        }
        var samples = List.copyOf(distinct.values());
        var result = new HashMap<Integer, Integer>();
        for (Sample face : samples) {
            int second = neighbor(face, samples);
            if (second != -1) result.put(face.tone.rgb(), second);
        }
        return result;
    }

    private static int neighbor(Sample face, List<Sample> samples) {
        int left = face.column == 1 ? EDGES.length : face.column - 1;
        int right = face.column == EDGES.length ? 1 : face.column + 1;
        double angle = hue(face.tone);
        double lower = lowerBound(face.column, face.tone.l());
        double upper = lowerBound(right, face.tone.l());
        int across = angularDistance(angle, lower) <= EDGE_DEGREES ? left
                : angularDistance(angle, upper) <= EDGE_DEGREES ? right : -1;
        int tintMatches = 0;
        double[] distances = new double[NEIGHBORS];
        int[] columns = new int[NEIGHBORS];
        Arrays.fill(distances, Double.POSITIVE_INFINITY);
        for (Sample candidate : samples) {
            if (candidate == face) continue;
            double da = face.tone.a() - candidate.tone.a();
            if (Math.abs(da) > CLOSE) continue;
            double db = face.tone.b() - candidate.tone.b();
            if (candidate.column == across && da * da + db * db <= TINT * TINT) tintMatches++;
            double d = ColorMatch.squared(face.tone, candidate.tone);
            if (d > CLOSE * CLOSE || d >= distances[NEIGHBORS - 1]) continue;
            int i = NEIGHBORS - 1;
            while (i > 0 && d < distances[i - 1]) {
                distances[i] = distances[i - 1];
                columns[i] = columns[i - 1];
                i--;
            }
            distances[i] = d;
            columns[i] = candidate.column;
        }
        // The first qualifying neighbor wins even if both sides have support.
        for (int i = 0; i < NEIGHBORS; i++) {
            int family = columns[i];
            if (family != left && family != right) continue;
            for (int j = i + 1; j < NEIGHBORS; j++) if (columns[j] == family) return family;
        }
        return tintMatches >= 2 ? across : -1;
    }

    private static double lowerBound(int column, double lightness) {
        return column == 1 ? (lightness >= .65 ? 12 : EDGES[EDGES.length - 1]) : EDGES[column - 2];
    }

    private static double angularDistance(double a, double b) {
        return Math.abs((a - b + 540) % 360 - 180);
    }
}
