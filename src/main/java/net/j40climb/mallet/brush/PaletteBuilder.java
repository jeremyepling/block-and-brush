package net.j40climb.mallet.brush;

import java.util.*;
import net.j40climb.mallet.brush.Pigments.Tone;

/** Builds an editable ramp from the same vanilla side colors as automatic brush mixes. */
public final class PaletteBuilder {
    private PaletteBuilder() {}

    public enum Style { SMOOTH, TEXTURED, BOLD }

    /** Start the server preview and the editor from the same deterministic suggestions. */
    public static List<String> automatic(String start, int steps, boolean creative) {
        return generate(start, null, steps, Style.TEXTURED, 0, Map.of(), Set.of(), creative);
    }

    /** Match a color chip to an eligible block in the current material family. */
    public static String nearest(String start, int rgb, Set<String> available, boolean creative) {
        Tone target = Tone.of(rgb);
        return candidates(start, available, creative).stream().min(Comparator.comparingDouble(id -> {
            Tone c = Pigments.CATALOG_FACES.tone(id);
            return Math.hypot(c.l() - target.l(), Math.hypot(c.a() - target.a(), c.b() - target.b()));
        })).orElse(start);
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
                range, colorShift, texture, faces, 0, 1);
    }

    public static List<String> generate(String start, String end, int steps, Style style, int seed,
                                         Map<Integer,String> locked, Set<String> available, boolean creative,
                                         int range, int colorShift, int texture, Pigments.Faces faces,
                                         int light, int variation) {
        if (steps < 2 || steps > BrushSettings.MAX_MIX || !BrushSettings.Scale.LEVEL.accepts(range)
                || light < -1 || light > 1 || !BrushSettings.Scale.LEVEL.accepts(variation)
                || !BrushSettings.Scale.LEVEL.accepts(colorShift) || !BrushSettings.Scale.LEVEL.accepts(texture))
            throw new IllegalArgumentException("Invalid palette controls");

        var ramp = new String[steps];
        ramp[0] = start;
        ramp[steps - 1] = end;
        for (int i = 1; i < steps; i++) if (ramp[i] == null) ramp[i] = locked.get(i);

        var candidates = candidates(start, available, creative);
        var used = new HashSet<Integer>();
        for (String id : ramp) if (id != null) {
            used.add(Pigments.rgb(id));
            used.add(tone(id, faces).rgb());
        }

        var controls = new Controls(style, colorShift, texture, seed, variation);
        int left = 0;
        for (int right = 1; right < steps; right++) {
            if (ramp[right] == null && right < steps - 1) continue;
            Tone from = tone(ramp[left], faces);
            if (ramp[right] == null) {
                double span = (.16 + .16 * range) * (.65 + .35 * variation);
                int direction = light != 0 ? light : from.l() > .55 ? -1 : 1;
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
                // Bias only the interior. Explicit endpoints and pins stay exact.
                double bias = light * .28 * t * (1 - t);
                Tone aim = new Tone(0, from.l() + t * (to.l() - from.l()) + bias,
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

    // Regular seams and decorative borders stand out on otherwise unbroken natural surfaces.
    private static boolean finished(String id) {
        String block = Pigments.base(id);
        return block.contains("stripped_") || block.contains("polished_")
                || block.contains("smooth_") || block.contains("chiseled_")
                || block.endsWith("_bricks") || block.endsWith("_tiles") || block.endsWith("_planks")
                || block.endsWith("_concrete") || block.endsWith("_wool") || block.endsWith("_terracotta");
    }

    private record Controls(Style style, int colorShift, int texture, int seed, int variation) {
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

            double shift = colorShift * variation * switch (style) {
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
                if (seed != 0) cost += new SplittableRandom(seed ^ id.hashCode()).nextDouble() * (.025 + .04 * variation);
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
