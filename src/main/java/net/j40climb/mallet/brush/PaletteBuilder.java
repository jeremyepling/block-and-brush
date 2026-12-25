package net.j40climb.mallet.brush;

import java.util.*;
import net.j40climb.mallet.brush.Pigments.Tone;

/** Builds an editable ramp from the same vanilla side colors as automatic brush mixes. */
public final class PaletteBuilder {
    private PaletteBuilder() {}

    /** Relationship between colors, independent of how the stroke places them. */
    public enum Scheme { BLEND, GRADIENT, VALUE }

    public enum Style { SMOOTH, TEXTURED, BOLD }

    /** Start the server preview and the editor from the same deterministic suggestions. */
    public static List<String> automatic(String start, int steps, boolean creative) {
        return generate(start, null, steps, Style.TEXTURED, 0, Map.of(), Set.of(), creative);
    }

    public static List<String> generate(String start, String end, int steps, Style style, int seed,
                                         Map<Integer,String> locked, Set<String> available, boolean creative) {
        return generate(start, end, steps, style, seed, locked, available, creative, 1, 1, 1);
    }

    /** Locks are zero-based. Stock limits suggestions, never the player's explicit swatches. */
    public static List<String> generate(String start, String end, int steps, Style style, int seed,
                                         Map<Integer,String> locked, Set<String> available, boolean creative,
                                         int range, int colorShift, int texture) {
        return generate(start, end, steps, style, seed, locked, available, creative, range, colorShift,
                texture, Pigments.CATALOG_FACES);
    }

    /** A client can supply the visible sprite for a rotated or uncatalogued anchor. */
    public static List<String> generate(String start, String end, int steps, Style style, int seed,
                                         Map<Integer,String> locked, Set<String> available, boolean creative,
                                         int range, int colorShift, int texture, Pigments.Faces faces) {
        return generate(start, end, steps, style, seed, locked, available, creative,
                range, colorShift, texture, faces, Scheme.GRADIENT);
    }

    public static List<String> generate(String start, String end, int steps, Style style, int seed,
                                         Map<Integer,String> locked, Set<String> available, boolean creative,
                                         int range, int colorShift, int texture, Pigments.Faces faces,
                                         Scheme scheme) {
        if (steps < 2 || steps > BrushSettings.MAX_MIX || !BrushSettings.Scale.LEVEL.accepts(range)
                || !BrushSettings.Scale.LEVEL.accepts(colorShift) || !BrushSettings.Scale.LEVEL.accepts(texture))
            throw new IllegalArgumentException("Invalid palette controls");

        if (scheme == Scheme.BLEND)
            return blend(start, locked, available, creative, faces).roll(steps, seed);

        var ramp = new String[steps];
        ramp[0] = start;
        if (scheme == Scheme.GRADIENT) ramp[steps - 1] = end;
        for (int i = 1; i < steps; i++) if (ramp[i] == null) ramp[i] = locked.get(i);

        var candidates = candidates(start, available, creative);
        var used = new HashSet<Integer>();
        for (String id : ramp) if (id != null) {
            used.add(Pigments.rgb(id));
            used.add(tone(id, faces).rgb());
        }

        if (scheme == Scheme.VALUE)
            return value(ramp, candidates, used, tone(start, faces), seed);
        var controls = new Controls(style, colorShift, texture, seed);
        int left = 0;
        for (int right = 1; right < steps; right++) {
            if (ramp[right] == null && right < steps - 1) continue;
            Tone from = tone(ramp[left], faces);
            if (ramp[right] == null) {
                double span = .16 + .16 * range;
                int direction = from.l() > .55 ? -1 : 1;
                double target = from.l() + direction * span;
                Tone aim = new Tone(0, target, from.a(), from.b());
                ramp[right] = controls.closest(candidates, used, aim, ramp[left], false);
            }
            Tone to = tone(ramp[right], faces);
            // Fill from the lighter end so swapping the anchors reverses the same choices.
            int step = from.l() >= to.l() ? 1 : -1;
            for (int i = (step == 1 ? left : right) + step; i > left && i < right; i += step) {
                boolean accent = right - left >= 4 && (i == left + 1 || i == right - 1);
                double t = (i - left) / (double) (right - left);
                // Ease toward the anchors to give detailed textures room beside a similar shade.
                double ease = (range - 1) * .7 + (accent ? controls.detail() : 0);
                t = Math.clamp(t + ease * t * (1 - t) * (2 * t - 1), 0, 1);
                Tone aim = new Tone(0, from.l() + t * (to.l() - from.l()),
                        from.a() + t * (to.a() - from.a()), from.b() + t * (to.b() - from.b()));
                ramp[i] = controls.closest(candidates, used, aim, ramp[i - step], accent);
            }
            // Sparse inventories can put the closest matches out of order. Project onto the
            // segment in OKLab, including hue-only ramps, without moving either anchor.
            Arrays.sort(ramp, left + 1, right, Comparator.comparingDouble(id -> {
                Tone c = tone(id, faces);
                return c.l() * (to.l() - from.l()) + c.a() * (to.a() - from.a()) + c.b() * (to.b() - from.b());
            }));
            left = right;
        }
        return List.of(ramp);
    }

    // OKLab hue is unreliable near gray. Stay in a narrow neutral band there. On colored
    // walls allow more lightness variation while bounding both hue angle and chroma change.
    private static boolean blends(Tone anchor, Tone other) {
        double light = Math.abs(anchor.l() - other.l());
        double base = Math.hypot(anchor.a(), anchor.b());
        double chroma = Math.hypot(other.a(), other.b());
        if (base < .025) return light <= .08 && chroma <= .032 && distance(anchor, other) <= .03;
        return light <= .125 && Math.abs(base - chroma) <= .065
                && chroma >= Math.max(.025, .45 * base) && chroma <= 2 * base
                && anchor.a() * other.a() + anchor.b() * other.b() >= base * chroma * Math.cos(Math.toRadians(28));
    }

    /** Rank once per set of suggestions. A sparse stock can shorten the strip, never widen its hue. */
    public static Blend blend(String anchor, Map<Integer,String> locked, Set<String> available,
                              boolean creative, Pigments.Faces faces) {
        Tone base = tone(anchor, faces);
        var used = new HashSet<Integer>();
        used.add(base.rgb());
        for (String id : locked.values()) {
            used.add(Pigments.rgb(id));
            used.add(tone(id, faces).rgb());
        }
        var pool = new ArrayList<String>();
        for (String id : neighbors(anchor, available, creative, faces)) {
            Tone other = tone(id, faces);
            if (blends(base, other) && used.add(other.rgb())) pool.add(id);
            if (pool.size() == 14) break;
        }
        return new Blend(anchor, Map.copyOf(locked), List.copyOf(pool));
    }

    public record Blend(String anchor, Map<Integer,String> locked, List<String> pool) {
        public List<String> roll(int steps, int seed) {
            var options = new ArrayList<>(pool);
            if (seed != 0) Collections.shuffle(options, new SplittableRandom(seed));
            var colors = new ArrayList<String>();
            colors.add(anchor);
            int lastPin = locked.isEmpty() ? 0 : Collections.max(locked.keySet());
            int next = 0;
            for (int i = 1; i < steps; i++) {
                if (locked.containsKey(i)) colors.add(locked.get(i));
                else if (next < options.size()) colors.add(options.get(next++));
                else if (i < lastPin) colors.add(anchor);
                else break;
            }
            return List.copyOf(colors);
        }
    }

    // Value spreads colors apart in OKLab within the picker lightness band.
    private static List<String> value(String[] ramp, List<String> candidates, Set<Integer> used,
                                      Tone anchor, int seed) {
        var picked = new ArrayList<Tone>();
        picked.add(anchor);
        var random = new SplittableRandom(seed);
        for (int slot = 1; slot < ramp.length; slot++) {
            if (ramp[slot] != null) continue;
            double best = Double.POSITIVE_INFINITY;
            String choice = null;
            for (String id : candidates) {
                Tone tone = Pigments.CATALOG_FACES.tone(id);
                if (used.contains(tone.rgb())) continue;
                double delta = Math.abs(tone.l() - anchor.l());
                if (delta > Pigments.VALUE_TOLERANCE) continue;
                double separation = distance(tone, anchor);
                for (Tone prior : picked) separation = Math.min(separation, distance(tone, prior));
                double score = delta - separation;
                if (seed != 0) score += random.nextDouble() * .11;
                if (score < best) {
                    best = score;
                    choice = id;
                }
            }
            if (choice == null) {
                // Never relax a color constraint or invent stock to fill an empty slot.
                ramp[slot] = ramp[0];
            } else {
                ramp[slot] = choice;
                Tone tone = Pigments.CATALOG_FACES.tone(choice);
                picked.add(tone);
                used.add(tone.rgb());
            }
        }
        return List.of(ramp);
    }

    private static double distance(Tone a, Tone b) {
        return Math.hypot(a.a() - b.a(), a.b() - b.b());
    }

    public static double lightness(String id, Pigments.Faces faces) {
        return tone(id, faces).l();
    }

    private static Tone tone(String id, Pigments.Faces faces) {
        Tone known = Pigments.CATALOG_FACES.tone(id);
        if (known == null || Pigments.oriented(id)) {
            Tone visible = faces.tone(id);
            if (visible != null) return visible;
        }
        return known != null ? known : Tone.of(Pigments.rgb(id));
    }

    private static List<String> candidates(String start, Set<String> available, boolean creative) {
        var items = new LinkedHashSet<>(Pigments.catalog(creative, Pigments.shape(start)));
        if (!available.isEmpty()) items.retainAll(available);
        items.remove("minecraft:smithing_table");
        // Bark covers every face of wood. A log's cut end faces the player when painted.
        items.removeIf(id -> id.endsWith("_log") && items.contains(id.replace("_log", "_wood"))
                || id.endsWith("_stem") && items.contains(id.replace("_stem", "_hyphae")));
        return List.copyOf(items);
    }

    /** Rank eligible neighbors for nearby palettes and single-color strokes, closest first. */
    public static List<String> neighbors(String anchor, Set<String> available, boolean creative, Pigments.Faces faces) {
        Tone base = tone(anchor, faces);
        return candidates(anchor, available, creative).stream()
                .filter(id -> !Pigments.swatch(anchor).equals(id))
                .sorted(Comparator.comparingDouble(id -> {
                    Tone candidate = tone(id, faces);
                    return Math.hypot(base.l() - candidate.l(), 1.5 * distance(base, candidate));
                })).toList();
    }

    /** Weathering fades from a darker end back into the wall. Keep the original hue when possible. */
    public static String weatherEnd(String anchor, Set<String> available, boolean creative,
                                    Pigments.Faces faces, boolean moss, int seed) {
        Tone base = tone(anchor, faces);
        double target = Math.max(.16, base.l() - .15 - .055 * Math.floorMod(seed, 5));
        String best = null;
        double score = Double.POSITIVE_INFINITY;
        var random = new SplittableRandom(seed);
        for (String id : candidates(anchor, available, creative)) {
            if (Pigments.swatch(anchor).equals(id)) continue;
            String block = Pigments.base(id);
            boolean green = block.contains("moss") || block.equals("minecraft:grass_block")
                    || block.equals("minecraft:green_terracotta") || block.equals("minecraft:green_concrete");
            if (green != moss) continue;
            Tone c = tone(id, faces);
            if (!moss && c.l() >= base.l() - .06) continue;
            double cost = Math.abs(c.l() - target) + (moss ? 0 : 1.45 * distance(c, base))
                    + random.nextDouble() * .105;
            if (moss && !block.contains("moss")) cost += .16;
            if (!moss && finished(id)) cost += .035;
            if (cost < score) {
                best = id;
                score = cost;
            }
        }
        return best;
    }

    // Regular seams and decorative borders stand out on otherwise unbroken natural surfaces.
    private static boolean finished(String id) {
        String block = Pigments.base(id);
        return block.contains("stripped_") || block.contains("polished_")
                || block.contains("smooth_") || block.contains("chiseled_")
                || block.endsWith("_bricks") || block.endsWith("_tiles") || block.endsWith("_planks")
                || block.endsWith("_concrete") || block.endsWith("_wool") || block.endsWith("_terracotta");
    }

    private record Controls(Style style, int colorShift, int texture, int seed) {
        double detail() {
            return switch (style) {
                case SMOOTH -> .25 * texture;
                case TEXTURED -> texture;
                case BOLD -> .75 * texture;
            };
        }

        String closest(List<String> options, Set<Integer> used, Tone aim, String previous, boolean accent) {
            String best = previous;
            double score = Double.POSITIVE_INFINITY;

            double shift = colorShift * switch (style) {
                case SMOOTH -> .005;
                case TEXTURED -> .012;
                case BOLD -> .06;
            };
            boolean neutral = Math.hypot(aim.a(), aim.b()) < .025;
            boolean natural = neutral && !finished(previous);
            for (String id : options) {
                Tone c = Pigments.CATALOG_FACES.tone(id);
                if (used.contains(c.rgb())) continue;
                double tint = Math.hypot(c.a() - aim.a(), c.b() - aim.b());
                double cost = Math.hypot(c.l() - aim.l(), 1.25 * (tint - shift));
                // Avoid introducing a strong hue in an otherwise neutral wall.
                if (neutral) cost += Math.max(0, tint - shift - .015);
                if (natural && finished(id)) cost += .095 * detail();
                if (id.endsWith("_coral_block")) cost += .035;
                if (Pigments.busy(id)) cost += .035 - (accent ? .07 : 0) * detail();
                // Seed zero gives the closest mix. Rerolling ranks close alternatives
                // consistently even when the player's stock changes order.
                if (seed != 0) cost += new SplittableRandom(seed ^ id.hashCode()).nextDouble() * .065;
                if (cost < score) {
                    score = cost;
                    best = id;
                }
            }
            // Once stock runs out, extend the neighboring shade rather than moving a lock.
            used.add(Pigments.rgb(best));
            return best;
        }
    }
}
