package net.j40climb.mallet.brush;

import java.util.*;
import net.j40climb.mallet.brush.PaletteBuilder.Style;
import net.j40climb.mallet.brush.Pigments.Texture;
import net.j40climb.mallet.brush.Pigments.Tone;

/** Rank measured faces once, then reroll equivalent colors without weighting repeated sprites. */
final class PaletteMatches {
    private record Candidate(String id, Tone tone, double cost) {}
    private record Group(Tone tone, double cost, List<String> faces) {}

    private final List<Group> groups;
    private final Tone valueAnchor;

    private PaletteMatches(List<Group> groups, Tone valueAnchor) {
        this.groups = groups;
        this.valueAnchor = valueAnchor;
    }

    static PaletteMatches rank(String anchor, Collection<String> pins, List<String> candidates,
                               Pigments.Faces faces, Style style) {
        Tone base = style.matchingTone(anchor, faces);
        var texture = faces.texture(anchor);
        var used = new HashSet<Integer>();
        used.add(base.rgb());
        for (String pin : pins) used.add(style.matchingTone(pin, faces).rgb());
        var ranked = new ArrayList<Candidate>();
        for (String id : candidates) {
            var color = style.matchingTone(id, faces);
            if (used.contains(color.rgb())) continue;
            double lightness = Math.abs(color.l() - base.l());
            if (style == Style.VALUE ? lightness > .03 : !PaletteBuilder.blends(base, color)) continue;
            double distance = ColorMatch.distance(base, color);
            if (style == Style.SUBTLE && distance > .075) continue;
            double cost = switch (style) {
                case COLOR_ONLY -> distance;
                case NATURAL -> Math.hypot(distance, texture.distance(faces.texture(id)));
                // A gray anchor still permits muted color. Brighter chroma than
                // the reference has to earn its place through a better match.
                case VALUE -> lightness + .27 * texture.distance(faces.texture(id))
                        + Math.max(0, Math.hypot(color.a(), color.b()) - Math.max(.06, Math.hypot(base.a(), base.b())));
                case SUBTLE -> distance + .5 * faces.texture(id).distance(Texture.NONE);
            };
            ranked.add(new Candidate(id, color, cost));
        }
        ranked.sort(Comparator.comparingDouble(Candidate::cost));
        if (style == Style.COLOR_ONLY)
            ranked = new ArrayList<>(ColorMatch.neighborhood(ranked, base, Candidate::tone, 20));

        // Only equally good variants share a draw. A busy face with the same RGB
        // must not bypass the texture ranking by sharing a quiet face's bucket.
        var byColor = new LinkedHashMap<Integer, Group>();
        int limit = switch (style) {
            case SUBTLE -> 8;
            case NATURAL -> 20;
            default -> Integer.MAX_VALUE;
        };
        double cutoff = Double.POSITIVE_INFINITY;
        for (var match : ranked) {
            if (match.cost > cutoff) break;
            var group = byColor.computeIfAbsent(match.tone.rgb(), key ->
                    new Group(match.tone, match.cost, new ArrayList<>()));
            if (match.cost == group.cost) group.faces.add(match.id);
            if (byColor.size() == limit) cutoff = match.cost;
        }
        return new PaletteMatches(List.copyOf(byColor.values()), style == Style.VALUE ? base : null);
    }

    List<List<String>> pool() {
        return groups.stream().map(group -> List.copyOf(group.faces)).toList();
    }

    Iterator<String> choices(int seed, String anchor, Collection<String> pins) {
        var options = new ArrayList<>(groups);
        var random = new SplittableRandom(seed);
        if (valueAnchor != null) options = diverseTints(options, seed);
        else if (seed != 0) Collections.shuffle(options, random);
        // Retain every orientation as a possible draw, but offer a different
        // block before spending two automatic slots on faces of the same item.
        var seen = new HashSet<String>();
        seen.add(Pigments.swatch(anchor));
        for (String pin : pins) seen.add(Pigments.swatch(pin));
        var unique = new ArrayList<String>();
        var alternatives = new ArrayList<String>();
        for (var group : options) {
            int start = seed == 0 ? 0 : random.nextInt(group.faces.size());
            String chosen = group.faces.get(start);
            for (int offset = 0; offset < group.faces.size(); offset++) {
                var face = group.faces.get((start + offset) % group.faces.size());
                if (!seen.contains(Pigments.swatch(face))) {
                    chosen = face;
                    break;
                }
            }
            if (seen.add(Pigments.swatch(chosen))) unique.add(chosen);
            else alternatives.add(chosen);
            if (unique.size() == BrushSettings.MAX_MIX) break;
        }
        unique.addAll(alternatives);
        return unique.iterator();
    }

    // Reward a new tint only up to a moderate separation. Pure saturation should
    // not beat the lightness and texture fit on every draw.
    private ArrayList<Group> diverseTints(List<Group> options, int seed) {
        var selected = new ArrayList<Group>();
        var used = new ArrayList<Tone>();
        used.add(valueAnchor);
        while (!options.isEmpty() && selected.size() < BrushSettings.MAX_MIX) {
            Group best = null;
            double minimum = Double.POSITIVE_INFINITY;
            for (var group : options) {
                double separation = .075;
                for (var color : used) separation = Math.min(separation, ColorMatch.tint(color, group.tone));
                double score = group.cost - .65 * separation;
                if (seed != 0) score += new SplittableRandom(seed ^ group.tone.rgb()).nextDouble() * .04;
                if (score < minimum) {
                    minimum = score;
                    best = group;
                }
            }
            selected.add(best);
            used.add(best.tone);
            options.remove(best);
        }
        return selected;
    }
}
