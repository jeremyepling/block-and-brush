package net.j40climb.mallet.brush;

import java.util.*;
import net.j40climb.mallet.brush.PaletteBuilder.Style;
import net.j40climb.mallet.brush.Pigments.Texture;
import net.j40climb.mallet.brush.Pigments.Tone;

/** Rank measured faces once, then reroll equivalent colors without weighting repeated sprites. */
final class PaletteMatches {
    private record Candidate(String id, Tone tone, double cost) {}
    private record Group(Tone tone, double cost, List<String> faces) {}

    private final Pigments.Faces faces;
    private final List<Group> groups;
    private final List<Group> nearby;
    private final List<Group> accents;

    private PaletteMatches(Pigments.Faces faces, List<Group> groups, List<Group> nearby, List<Group> accents) {
        this.faces = faces;
        this.groups = groups;
        this.nearby = nearby;
        this.accents = accents;
    }

    static PaletteMatches rank(String anchor, Collection<String> pins, List<String> candidates,
                               Pigments.Faces faces, Style style) {
        Tone base = style.matchingTone(anchor, faces);
        var texture = faces.texture(anchor);
        var used = new HashSet<Integer>();
        used.add(base.rgb());
        for (String pin : pins) used.add(style.matchingTone(pin, faces).rgb());
        boolean needsAccent = style == Style.VALUE && pins.stream().noneMatch(pin ->
                ColorMatch.tint(base, style.matchingTone(pin, faces)) >= .045);
        var ranked = new ArrayList<Candidate>();
        var nearby = new ArrayList<Candidate>();
        var accents = new ArrayList<Candidate>();
        double chroma = Math.hypot(base.a(), base.b());
        for (String id : candidates) {
            var color = style.matchingTone(id, faces);
            if (used.contains(color.rgb())) continue;
            if (style == Style.NATURAL) {
                double distance = ColorMatch.distance(base, color);
                if (PaletteBuilder.blends(base, color))
                    ranked.add(new Candidate(id, color, Math.hypot(distance, texture.distance(faces.texture(id)))));
                continue;
            }

            // Compare the whole face: an isolated dark or bright patch can otherwise
            // make a busy block look like a close match for a uniform surface.
            double lightness = Math.abs(color.l() - base.l());
            if (lightness > .09) continue;
            var detail = faces.texture(id);
            if (!detail.quiet()) continue;
            double variation = detail.distance(Texture.NONE);
            double tint = ColorMatch.tint(base, color);
            double saturation = Math.hypot(color.a(), color.b());
            // As both faces approach gray, favor shared tint and grain over exact lightness.
            double neutral = Math.max(0, 1 - Math.max(chroma, saturation) / .05);
            if (tint <= .035 && saturation <= chroma + .02
                    && PaletteBuilder.blends(base, color)) {
                double fit = Math.hypot(tint * (1 + neutral), lightness * (1 - .8 * neutral));
                var pool = lightness <= .03 * (1 + neutral) ? ranked : nearby;
                pool.add(new Candidate(id, color, fit + .4 * variation + .35 * neutral * detail.distance(texture)));
            } else if (needsAccent && lightness <= .03 && tint >= .045
                    && saturation <= Math.max(.07, chroma + .02)) {
                accents.add(new Candidate(id, color, lightness + .25 * variation
                        + .15 * detail.distance(texture) - .45 * Math.min(.085, tint)));
            }
        }
        return new PaletteMatches(faces, group(ranked, style == Style.NATURAL ? 20 : 16), group(nearby, 16), group(accents, 8));
    }

    private static List<Group> group(List<Candidate> ranked, int limit) {
        if (ranked.isEmpty()) return List.of();
        ranked.sort(Comparator.comparingDouble(Candidate::cost));
        // Only equally good variants share a draw. A busy face with the same RGB
        // must not bypass the texture ranking by sharing a quiet face's bucket.
        var byColor = new LinkedHashMap<Integer, Group>();
        double cutoff = Double.POSITIVE_INFINITY;
        for (var match : ranked) {
            if (match.cost > cutoff) break;
            var group = byColor.computeIfAbsent(match.tone.rgb(), key ->
                    new Group(match.tone, match.cost, new ArrayList<>()));
            if (match.cost == group.cost) group.faces.add(match.id);
            if (byColor.size() == limit) cutoff = match.cost;
        }
        return List.copyOf(byColor.values());
    }

    List<List<String>> pool() {
        return java.util.stream.Stream.concat(groups.stream(), nearby.stream()).map(group -> List.copyOf(group.faces)).toList();
    }

    Iterator<String> choices(int seed, String anchor, Collection<String> pins, int slots) {
        var options = new ArrayList<>(groups);
        var random = new SplittableRandom(seed);
        if (seed != 0) Collections.shuffle(options, random);
        // Widen only after exhausting the closer shades. Keep both orders
        // deterministic so Subtle and Value share the very same companions.
        options.addAll(nearby);
        if (seed != 0) Collections.shuffle(options.subList(groups.size(), options.size()), random);
        // Rotations and even different items can display the same sprite.
        // Distinct faces of the same block are independent choices.
        var seen = new HashSet<Object>();
        seen.add(faces.textureKey(anchor));
        for (String pin : pins) seen.add(faces.textureKey(pin));
        var unique = new ArrayList<String>();
        for (var group : options) {
            int start = seed == 0 ? 0 : random.nextInt(group.faces.size());
            String chosen = group.faces.get(start);
            for (int offset = 0; offset < group.faces.size(); offset++) {
                var face = group.faces.get((start + offset) % group.faces.size());
                if (!seen.contains(faces.textureKey(face))) {
                    chosen = face;
                    break;
                }
            }
            if (seen.add(faces.textureKey(chosen))) unique.add(chosen);
            if (unique.size() == BrushSettings.MAX_MIX) break;
        }
        // Use exactly the Subtle draw, then replace its last requested companion.
        // Keep the quiet row intact when no different texture can supply an accent.
        if (slots > 0 && !accents.isEmpty()) {
            int index = Math.min(slots - 1, unique.size());
            int start = seed == 0 ? 0 : random.nextInt(accents.size());
            for (int i = 0; i < accents.size(); i++) {
                var group = accents.get((start + i) % accents.size());
                for (String id : group.faces) {
                    if (seen.contains(faces.textureKey(id))) continue;
                    unique.add(index, id);
                    return unique.iterator();
                }
            }
        }
        return unique.iterator();
    }
}
