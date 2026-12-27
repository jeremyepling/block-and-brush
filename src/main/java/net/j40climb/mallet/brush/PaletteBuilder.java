package net.j40climb.mallet.brush;

import java.util.*;
import java.util.function.IntFunction;
import net.j40climb.mallet.brush.Pigments.Tone;

/** Builds palettes from visible client faces or the server preview catalog. */
public final class PaletteBuilder {
    private PaletteBuilder() {}

    /** Relationship between colors, independent of how the stroke places them. */
    public enum Scheme { BLEND, GRADIENT, SAMPLED }
    public enum Style {
        // Append new values only. Network controls encode the ordinal.
        NATURAL, VALUE, SUBTLE, DARK, DEEP, LIGHT, MOSS, EARTH;

        public static final Style DEFAULT = SUBTLE;

        public static List<Style> options(String pattern) {
            return switch (pattern) {
                case "vertical", "horizontal" -> List.of(DARK, LIGHT, VALUE);
                case "shadow" -> List.of(DARK, DEEP);
                case "ground" -> List.of(MOSS, EARTH);
                case "runoff" -> List.of(DARK, LIGHT, MOSS);
                default -> List.of(DEFAULT, NATURAL, VALUE);
            };
        }

        public static Style initial(String pattern) { return options(pattern).getFirst(); }

        public Style next(String pattern) {
            var choices = options(pattern);
            return choices.get((choices.indexOf(this) + 1) % choices.size());
        }

        public boolean directional() {
            return this != NATURAL && this != VALUE && this != SUBTLE;
        }

        // A target in color space, never a required material. The anchor can be
        // a biome-tinted or resource-pack face, and inventory may be sparse.
        Tone target(Tone from) {
            double light = from.l();
            return switch (this) {
                case MOSS -> new Tone(0, Math.clamp(light - .12, .38, .56), -.075, .085);
                case EARTH -> new Tone(0, Math.clamp(light - .12, .34, .51), .034, .055);
                case DARK, DEEP, LIGHT -> new Tone(0,
                        Math.clamp(light + (this == LIGHT ? .23 : this == DEEP ? -.36 : -.21), 0, 1),
                        from.a() * .8, from.b() * .8);
                default -> throw new IllegalStateException("No automatic endpoint for " + this);
            };
        }

        Tone matchingTone(String id, Pigments.Faces faces) {
            var average = this == NATURAL ? null : faces.averageTone(id);
            return average != null ? average : tone(id, faces);
        }
    }
    public enum Curve { SMOOTH, FAST }

    /** Start the server preview without requiring access to client textures. */
    public static List<String> automatic(String start, int steps, boolean creative) {
        return blend(start, Map.of(), Set.of(), creative, Pigments.CATALOG_FACES, Style.DEFAULT).roll(steps, 0);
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
                Style.NATURAL, Curve.SMOOTH);
    }

    public static List<String> generate(String start, String end, int steps, int seed,
                                         Map<Integer,String> locked, Set<String> available, boolean creative,
                                         int range, int colorShift, Pigments.Faces faces, Scheme scheme,
                                         Style style, Curve curve) {
        if (steps < 2 || steps > BrushSettings.MAX_MIX || !BrushSettings.Scale.LEVEL.accepts(range)
                || !BrushSettings.Scale.LEVEL.accepts(colorShift))
            throw new IllegalArgumentException("Invalid palette controls");

        if (scheme != Scheme.GRADIENT)
            return blend(start, locked, available, creative, faces, style).roll(steps, seed);

        var ramp = new String[steps];
        ramp[0] = start;
        ramp[steps - 1] = end;
        for (int i = 1; i < steps; i++) if (ramp[i] == null) ramp[i] = locked.get(i);

        fillGradient(ramp, 0, steps - 1, candidates(start, available, creative, faces, style),
                new Controls(colorShift, seed, faces, style), range, curve);
        var pins = new HashSet<>(locked.keySet());
        pins.add(0);
        if (end != null) pins.add(steps - 1);
        return compact(ramp, pins, faces);
    }

    // Automatic slots cannot reuse a visible texture. Explicit pins retain their order.
    private static List<String> compact(String[] ramp, Set<Integer> pins, Pigments.Faces faces) {
        var occupied = new HashSet<Object>();
        for (int slot : pins) {
            if (slot >= 0 && slot < ramp.length && ramp[slot] != null)
                occupied.add(faces.textureKey(ramp[slot]));
        }
        var colors = new ArrayList<String>();
        for (int slot = 0; slot < ramp.length; slot++) {
            var id = ramp[slot];
            if (id != null && (pins.contains(slot) || occupied.add(faces.textureKey(id)))) colors.add(id);
        }
        return List.copyOf(colors);
    }

    /** Interpolate between stops and rank the companions outside them once per shuffle. */
    public static IntFunction<List<String>> anchored(int size, Map<Integer, String> stops, Set<String> available,
                                                     boolean creative, Pigments.Faces faces) {
        return anchored(size, stops, available, creative, faces, Style.NATURAL);
    }

    public static IntFunction<List<String>> anchored(int size, Map<Integer, String> stops, Set<String> available,
                                                     boolean creative, Pigments.Faces faces, Style style) {
        if (size < 1 || size > BrushSettings.MAX_MIX || stops.isEmpty())
            throw new IllegalArgumentException("Invalid palette stops");
        int first = Collections.min(stops.keySet()), last = Collections.max(stops.keySet());
        if (first < 0 || last >= size) throw new IllegalArgumentException("Stop outside the palette");
        var template = new String[size];
        stops.forEach((slot, id) -> template[slot] = id);
        String from = template[first], to = template[last];
        var inside = style.directional() || last - first + 1 > stops.size() ? candidates(from, available, creative, faces, style) : List.<String>of();
        var left = !style.directional() && (first > 0 || first == last)
                ? blend(from, stops, available, creative, faces, style) : null;
        var right = !style.directional() && last < size - 1 && last != first
                ? blend(to, stops, available, creative, faces, style) : null;
        return seed -> {
            var ramp = template.clone();
            // A second pin replaces the automatic target. Interpolate the same
            // interior in every quiet style, regardless of the selected pattern.
            var controls = new Controls(1, seed, faces, style);
            if (first != last) fillGradient(ramp, first, last, inside, controls, 1, Curve.SMOOTH);
            if (style.directional()) {
                controls.extend(ramp, last, size - 1, inside);
                controls.extend(ramp, first, 0, inside);
                return compact(ramp, stops.keySet(), faces);
            }
            // A single stop uses one pool for both sides, so its neighbors do not mirror each other.
            int leftSlots = first == last ? size - 1 : first;
            Iterator<String> before = left == null ? Collections.emptyIterator() : left.choices(seed, right == null ? leftSlots : 0);
            Iterator<String> after = right == null ? before : right.choices(seed, size - last - 1);
            var occupied = new HashSet<Object>();
            for (String id : ramp) if (id != null) occupied.add(faces.textureKey(id));
            for (int distance = 1; first >= distance || last + distance < size; distance++) {
                if (first >= distance) ramp[first - distance] = nextUnused(before, occupied, faces);
                if (last + distance < size) ramp[last + distance] = nextUnused(after, occupied, faces);
            }
            return compact(ramp, stops.keySet(), faces);
        };
    }

    private static String nextUnused(Iterator<String> choices, Set<Object> occupied, Pigments.Faces faces) {
        while (choices.hasNext()) {
            String id = choices.next();
            if (occupied.add(faces.textureKey(id))) return id;
        }
        return null;
    }

    private static void fillGradient(String[] ramp, int first, int last, List<String> candidates,
                                     Controls controls, int range, Curve curve) {
        var faces = controls.faces;
        var used = new HashSet<Integer>();
        var occupied = new HashSet<Object>();
        for (String id : ramp) if (id != null) {
            used.add(controls.style.matchingTone(id, faces).rgb());
            occupied.add(faces.textureKey(id));
        }

        int left = first;
        for (int right = first + 1; right <= last; right++) {
            if (ramp[right] == null && right < last) continue;
            if (ramp[left].equals(ramp[right])) {
                Arrays.fill(ramp, left + 1, right, ramp[left]);
                left = right;
                continue;
            }
            Tone from = controls.style.matchingTone(ramp[left], faces);
            if (ramp[right] == null) {
                double span = .16 + .16 * range;
                int direction = from.l() > .55 ? -1 : 1;
                double target = from.l() + direction * span;
                Tone aim = new Tone(0, target, from.a(), from.b());
                ramp[right] = controls.closest(candidates, used, occupied, aim, ramp[left], ramp[left], 0, 1);
            }
            Tone to = controls.style.matchingTone(ramp[right], faces);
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
                ramp[i] = controls.closest(candidates, used, occupied, aim, ramp[i - step], step == 1 ? ramp[right] : ramp[left],
                        Math.min(from.l(), to.l()), Math.max(from.l(), to.l()));
            }
            // Sparse inventories can put the closest matches out of order. Project onto the
            // segment in OKLab, including hue-only ramps, without moving either anchor.
            Arrays.sort(ramp, left + 1, right, Comparator.comparingDouble(id -> {
                Tone c = controls.style.matchingTone(id, faces);
                return c.l() * (to.l() - from.l()) + c.a() * (to.a() - from.a()) + c.b() * (to.b() - from.b());
            }));
            left = right;
        }
    }

    /** Prepare the eligible range once, then choose each shade in the context of the row. */
    public static Blend blend(String anchor, Map<Integer,String> locked, Set<String> available,
                              boolean creative, Pigments.Faces faces) {
        return blend(anchor, locked, available, creative, faces, Style.NATURAL);
    }

    public static Blend blend(String anchor, Map<Integer,String> locked, Set<String> available,
                              boolean creative, Pigments.Faces faces, Style style) {
        var matches = PaletteMatches.rank(anchor, locked.values(), candidates(anchor, available, creative, faces, style),
                faces, style);
        return new Blend(anchor, Map.copyOf(locked), matches);
    }

    public static final class Blend {
        private final String anchor;
        private final Map<Integer,String> locked;
        private final PaletteMatches matches;

        private Blend(String anchor, Map<Integer,String> locked, PaletteMatches matches) {
            this.anchor = anchor;
            this.locked = locked;
            this.matches = matches;
        }

        public List<List<String>> pool() { return matches.pool(); }

        private Iterator<String> choices(int seed, int slots) { return matches.choices(seed, anchor, locked.values(), slots); }

        public String nextCompanion(int seed) {
            var next = choices(seed, 1);
            return next.hasNext() ? next.next() : anchor;
        }

        public List<String> roll(int steps, int seed) {
            int slots = steps - 1;
            for (int pin : locked.keySet()) if (pin > 0 && pin < steps) slots--;
            var options = choices(seed, slots);
            var colors = new ArrayList<String>();
            colors.add(anchor);
            for (int i = 1; i < steps; i++) {
                if (locked.containsKey(i)) colors.add(locked.get(i));
                else if (options.hasNext()) colors.add(options.next());

            }
            return List.copyOf(colors);
        }
    }

    public static double lightness(String id, Pigments.Faces faces) {
        return tone(id, faces).l();
    }

    private static Tone tone(String id, Pigments.Faces faces) {
        Tone visible = faces.tone(id);
        return visible != null ? visible : Tone.of(Pigments.rgb(id));
    }

    private static List<String> candidates(String start, Set<String> available, boolean creative,
                                           Pigments.Faces faces, Style style) {
        return Pigments.candidates(start, available, Pigments.paletteShape(start), creative, faces, true,
                item -> faces.allowAutomatic(item, style));
    }

    /** Rank eligible neighbors for nearby palettes and single-color strokes, closest first. */
    public static List<String> neighbors(String anchor, Set<String> available, boolean creative, Pigments.Faces faces) {
        Tone base = tone(anchor, faces);
        return Pigments.candidates(anchor, available, Pigments.paletteShape(anchor), creative, faces, true).stream()
                .filter(id -> !anchor.equals(id))
                .sorted(Comparator.comparingDouble(id -> ColorMatch.squared(base, tone(id, faces)))).toList();
    }

    public static List<String> neighborhood(String anchor, List<String> sorted, Pigments.Faces faces, int needed) {
        return ColorMatch.neighborhood(sorted, tone(anchor, faces), id -> tone(id, faces), needed);
    }

    private record Controls(int colorShift, int seed, Pigments.Faces faces, Style style) {
        // Walk out from a pin. Project onto the requested path so scarce stock
        // can shorten a ramp but cannot reverse a shadow or a highlight.
        void extend(String[] ramp, int start, int end, List<String> options) {
            if (start == end) return;
            Tone base = style.matchingTone(ramp[start], faces);
            Tone target = style.target(base);
            double dl = target.l() - base.l(), da = target.a() - base.a(), db = target.b() - base.b();
            double span = ColorMatch.squared(target, base);
            if (span < .0001) return;
            var occupied = new HashSet<Object>();
            for (String id : ramp) if (id != null) occupied.add(faces.textureKey(id));
            int step = Integer.signum(end - start);
            double progress = 0;
            boolean shade = style != Style.MOSS && style != Style.EARTH;
            double previous = base.l();
            for (int i = start + step; i != end + step; i += step) {
                double amount = (double) (i - start) / (end - start);
                var aim = new Tone(0, base.l() + amount * dl, base.a() + amount * da, base.b() + amount * db);
                var best = new ColorMatch.Best(seed, .05);
                for (String id : options) {
                    if (occupied.contains(faces.textureKey(id))) continue;
                    Tone c = style.matchingTone(id, faces);
                    double along = (c.l() - base.l()) * dl + (c.a() - base.a()) * da + (c.b() - base.b()) * db;
                    if (along <= progress || along > span * 1.35 || shade && (c.l() - previous) * dl <= 0) continue;
                    var detail = faces.texture(id);
                    double tint = ColorMatch.tint(c, aim);
                    if (tint > .065 || !detail.quiet(c)) continue;
                    // Earth reads as worn soil when the grain is visible and scattered.
                    // Avoid featureless bands and strong parallel stripes.
                    double textureCost = style == Style.EARTH
                            ? .55 * Math.abs(detail.edges() - .09) + .055 * Math.abs(detail.direction())
                            : .2 * detail.distance(Pigments.Texture.NONE);
                    best.consider(id, c, Math.hypot(c.l() - aim.l(), tint * 1.6)
                            + textureCost + .1 * detail.motif());
                }
                String next = best.orElse(null);
                if (next == null) break;
                ramp[i] = next;
                occupied.add(faces.textureKey(next));
                Tone c = style.matchingTone(next, faces);
                previous = c.l();
                progress = (c.l() - base.l()) * dl + (c.a() - base.a()) * da + (c.b() - base.b()) * db;
            }
        }

        String closest(List<String> options, Set<Integer> used, Set<Object> occupied, Tone aim, String previous, String endpoint,
                       double darkest, double lightest) {
            var closest = new ColorMatch.Best(seed, .065);
            double shift = colorShift == 2 ? .04 : colorShift * .012;
            var texture = faces.texture(previous);
            var other = faces.texture(endpoint);
            boolean neutral = Math.hypot(aim.a(), aim.b()) < .025;
            for (String id : options) {
                Tone c = style.matchingTone(id, faces);
                if (used.contains(c.rgb()) || occupied.contains(faces.textureKey(id))) continue;
                double tint = ColorMatch.tint(c, aim);
                double cost = Math.hypot(c.l() - aim.l(), tint - shift);
                // Keep interior shades between the anchors when stock permits. A sparse
                // inventory may still need an outside shade to avoid repeating a block.
                // Nearly equal anchors still need a neighborhood to shuffle through.
                if (lightest - darkest > .08 && (c.l() < darkest || c.l() > lightest)) cost += .15;
                // Avoid introducing a strong hue in an otherwise neutral wall.
                if (neutral) cost += Math.max(0, tint - shift - .015);
                var detail = faces.texture(id);
                if (style == Style.NATURAL) {
                    cost += .25 * (detail.distance(texture) + detail.distance(other));
                } else {
                    // A pinned gradient owns the hue path. Keep Value's one accent outside it.
                    if (!detail.quiet(c)) continue;
                    cost += .4 * detail.distance(Pigments.Texture.NONE)
                            + 4 * Math.max(0, Math.abs(c.l() - aim.l()) - .03);
                }
                closest.consider(id, c, cost);
            }
            // Keep a valid interpolation reference until compact() removes exhausted slots.
            String best = closest.orElse(previous);
            used.add(style.matchingTone(best, faces).rgb());
            occupied.add(faces.textureKey(best));
            return best;
        }
    }
}
