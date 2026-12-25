package net.j40climb.mallet.brush;

import java.util.*;
import net.j40climb.mallet.brush.Pigments.Tone;

/** Builds palettes from visible client faces or the server preview catalog. */
public final class PaletteBuilder {
    private PaletteBuilder() {}

    /** Relationship between colors, independent of how the stroke places them. */
    public enum Scheme { BLEND, GRADIENT }
    public enum Style { TONAL, TEXTURE, ARTISTIC }
    public enum Curve { SMOOTH, FAST }

    /** Start the server preview without requiring access to client textures. */
    public static List<String> automatic(String start, int steps, boolean creative) {
        return generate(start, null, steps, 0, Map.of(), Set.of(), creative);
    }

    public static List<String> generate(String start, String end, int steps, int seed,
                                         Map<Integer,String> locked, Set<String> available, boolean creative) {
        return generate(start, end, steps, seed, locked, available, creative,
                1, 1, Pigments.CATALOG_FACES, Scheme.GRADIENT);
    }

    /** Locks are zero-based. Stock limits suggestions, never the player's explicit swatches. */
    public static List<String> generate(String start, String end, int steps, int seed,
                                         Map<Integer,String> locked, Set<String> available, boolean creative,
                                         int range, int colorShift, Pigments.Faces faces, Scheme scheme) {
        return generate(start, end, steps, seed, locked, available, creative, range, colorShift, faces, scheme,
                Style.TONAL, Curve.SMOOTH);
    }

    public static List<String> generate(String start, String end, int steps, int seed,
                                         Map<Integer,String> locked, Set<String> available, boolean creative,
                                         int range, int colorShift, Pigments.Faces faces, Scheme scheme,
                                         Style style, Curve curve) {
        if (steps < 2 || steps > BrushSettings.MAX_MIX || !BrushSettings.Scale.LEVEL.accepts(range)
                || !BrushSettings.Scale.LEVEL.accepts(colorShift))
            throw new IllegalArgumentException("Invalid palette controls");

        if (scheme == Scheme.BLEND)
            return blend(start, locked, available, creative, faces, style).roll(steps, seed);

        var ramp = new String[steps];
        ramp[0] = start;
        ramp[steps - 1] = end;
        for (int i = 1; i < steps; i++) if (ramp[i] == null) ramp[i] = locked.get(i);

        var candidates = candidates(start, available, creative, faces);
        var used = new HashSet<Integer>();
        for (String id : ramp) if (id != null) {
            used.add(tone(id, faces).rgb());
        }

        var controls = new Controls(colorShift, seed, faces, style);
        int left = 0;
        for (int right = 1; right < steps; right++) {
            if (ramp[right] == null && right < steps - 1) continue;
            Tone from = tone(ramp[left], faces);
            if (ramp[right] == null) {
                double span = .16 + .16 * range;
                int direction = from.l() > .55 ? -1 : 1;
                double target = from.l() + direction * span;
                Tone aim = new Tone(0, target, from.a(), from.b());
                ramp[right] = controls.closest(candidates, used, aim, ramp[left], false, 0, 1);
            }
            Tone to = tone(ramp[right], faces);
            // Fill from the lighter end so swapping the anchors reverses the same choices.
            int step = from.l() >= to.l() ? 1 : -1;
            for (int i = (step == 1 ? left : right) + step; i > left && i < right; i += step) {
                boolean accent = right - left >= 4 && (i == left + 1 || i == right - 1);
                double t = (i - left) / (double) (right - left);
                // Ease toward the anchors to give detailed textures room beside a similar shade.
                double ease = (range - 1) * .7 + (accent && curve == Curve.SMOOTH ? 1 : 0);
                t = Math.clamp(t + ease * t * (1 - t) * (2 * t - 1), 0, 1);
                // Bias the ramp toward the darker end, including when the player reverses it.
                if (curve == Curve.FAST) t = step == 1 ? 1 - (1 - t) * (1 - t) : t * t;
                Tone aim = new Tone(0, from.l() + t * (to.l() - from.l()),
                        from.a() + t * (to.a() - from.a()), from.b() + t * (to.b() - from.b()));
                ramp[i] = controls.closest(candidates, used, aim, ramp[i - step], accent,
                        Math.min(from.l(), to.l()), Math.max(from.l(), to.l()));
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
        return blend(anchor, locked, available, creative, faces, Style.TONAL);
    }

    public static Blend blend(String anchor, Map<Integer,String> locked, Set<String> available,
                              boolean creative, Pigments.Faces faces, Style style) {
        Tone base = tone(anchor, faces);
        var used = new HashSet<Integer>();
        used.add(base.rgb());
        for (String id : locked.values()) {
            used.add(tone(id, faces).rgb());
        }
        var pool = new ArrayList<String>();
        for (String id : neighbors(anchor, available, creative, faces)) {
            Tone other = tone(id, faces);
            double light = Math.abs(base.l() - other.l());
            boolean eligible = switch (style) {
                case TONAL -> blends(base, other);
                case TEXTURE -> light <= .13 && distance(base, other) <= .055;
                case ARTISTIC -> light <= .20 && distance(base, other) <= .135;
            };
            if (eligible && used.add(other.rgb())) pool.add(id);
            if (style == Style.TONAL && pool.size() == 14) break;
        }
        // Interleave near matches with contrasting textures or accents. Keep both in the shuffle pool.
        if (style != Style.TONAL) {
            var accents = new ArrayList<>(pool);
            accents.sort(Comparator.comparingDouble(id -> {
                Tone c = tone(id, faces);
                double contrast = Math.abs(faces.contrast(anchor) - faces.contrast(id));
                return style == Style.TEXTURE ? Math.hypot(c.l() - base.l(), distance(base, c)) - .14 * contrast
                        : Math.abs(c.l() - base.l()) + Math.abs(distance(base, c) - .095);
            }));
            var mixed = new LinkedHashSet<String>();
            for (int i = 0; i < pool.size() && mixed.size() < 20; i++) {
                mixed.add(pool.get(i));
                mixed.add(accents.get(i));
            }
            pool = new ArrayList<>(mixed);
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

    private static double distance(Tone a, Tone b) {
        return Math.hypot(a.a() - b.a(), a.b() - b.b());
    }

    public static double lightness(String id, Pigments.Faces faces) {
        return tone(id, faces).l();
    }

    private static Tone tone(String id, Pigments.Faces faces) {
        Tone visible = faces.tone(id);
        return visible != null ? visible : Tone.of(Pigments.rgb(id));
    }

    private static List<String> candidates(String start, Set<String> available, boolean creative, Pigments.Faces faces) {
        // Ask for actual items of the painted shape. Full blocks supply the textures of
        // their slab/stair counterparts without changing the geometry or the item cost.
        var items = new LinkedHashSet<String>();
        for (String id : faces.materials(creative, Pigments.shape(start))) {
            if (!available.isEmpty() && !available.contains(id)) continue;
            if (manualOnly(id) || !faces.suggest(id, start)) continue;
            items.addAll(faces.variants(id, start));
        }
        // Rings form conspicuous bullseyes across a wall. Favor the corresponding
        // wood unless matching a log, or only logs are in stock.
        items.removeIf(id -> {
            if (!id.endsWith("_log") && !id.endsWith("_stem")) return false;
            String wood = id.endsWith("_log") ? id.substring(0, id.length() - 4) + "_wood"
                    : id.substring(0, id.length() - 5) + "_hyphae";
            String base = Pigments.swatch(start);
            return items.contains(wood) && (!(base.endsWith("_log") || base.endsWith("_stem"))
                    || tone(id, faces).rgb() == tone(wood, faces).rgb());
        });
        return List.copyOf(items);
    }

    // Tool faces, books and large decorative motifs dominate a wall even when their mean color matches.
    private static boolean manualOnly(String id) {
        return switch (id) {
            case "minecraft:smithing_table", "minecraft:crafting_table", "minecraft:fletching_table",
                    "minecraft:cartography_table", "minecraft:loom", "minecraft:bookshelf" -> true;
            default -> id.endsWith("_glazed_terracotta");
        };
    }

    /** Rank eligible neighbors for nearby palettes and single-color strokes, closest first. */
    public static List<String> neighbors(String anchor, Set<String> available, boolean creative, Pigments.Faces faces) {
        Tone base = tone(anchor, faces);
        return candidates(anchor, available, creative, faces).stream()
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
        for (String id : candidates(anchor, available, creative, faces)) {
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

    private record Controls(int colorShift, int seed, Pigments.Faces faces, Style style) {
        String closest(List<String> options, Set<Integer> used, Tone aim, String previous, boolean accent,
                       double darkest, double lightest) {
            String best = previous;
            double score = Double.POSITIVE_INFINITY;

            double shift = (colorShift == 2 ? .04 : colorShift * .012) + (style == Style.ARTISTIC ? .055 : 0);
            boolean neutral = Math.hypot(aim.a(), aim.b()) < .025;
            boolean natural = neutral && !finished(previous);
            for (String id : options) {
                Tone c = tone(id, faces);
                if (used.contains(c.rgb())) continue;
                double tint = Math.hypot(c.a() - aim.a(), c.b() - aim.b());
                double cost = Math.hypot(c.l() - aim.l(), 1.25 * (tint - shift));
                // Keep interior shades between the anchors when stock permits. A sparse
                // inventory may still need an outside shade to avoid repeating a block.
                // Nearly equal anchors still need a neighborhood to shuffle through.
                if (lightest - darkest > .08 && (c.l() < darkest || c.l() > lightest)) cost += .15;
                // Avoid introducing a strong hue in an otherwise neutral wall.
                if (neutral) cost += Math.max(0, tint - shift - .015);
                if (style == Style.TEXTURE) {
                    cost += .065 * Math.abs(faces.contrast(id) - (accent ? .85 : .2));
                } else if (style == Style.TONAL && natural && finished(id)) cost += .095;
                if (id.endsWith("_coral_block")) cost += .035;
                if (style == Style.TONAL && Pigments.busy(id)) cost += .035 - (accent ? .07 : 0);
                // Seed zero gives the closest mix. Rerolling ranks close alternatives
                // consistently even when the player's stock changes order.
                if (seed != 0) cost += new SplittableRandom(seed ^ id.hashCode()).nextDouble() * .065;
                if (cost < score) {
                    score = cost;
                    best = id;
                }
            }
            // Once stock runs out, extend the neighboring shade rather than moving a lock.
            used.add(tone(best, faces).rgb());
            return best;
        }
    }
}
