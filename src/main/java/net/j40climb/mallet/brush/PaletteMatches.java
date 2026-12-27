package net.j40climb.mallet.brush;

import java.util.*;
import net.j40climb.mallet.brush.PaletteBuilder.Style;

/** Prepare eligible faces once. Each roll grows a connected row, one distinct shade at a time. */
final class PaletteMatches {
    private record Candidate(String id, PaletteAffinity profile, double cost) {}
    private record Group(PaletteAffinity profile, double cost, List<String> faces) {}

    private final Pigments.Faces faces;
    private final boolean natural;
    private final List<PaletteAffinity> references;
    private final List<Group> groups;
    private final List<Group> accents;

    private PaletteMatches(Pigments.Faces faces, boolean natural, List<PaletteAffinity> references,
                           List<Group> groups, List<Group> accents) {
        this.faces = faces;
        this.natural = natural;
        this.references = references;
        this.groups = groups;
        this.accents = accents;
    }

    private static PaletteAffinity profile(String id, Pigments.Faces faces, Style style) {
        return new PaletteAffinity(style.matchingTone(id, faces), faces.texture(id));
    }

    static PaletteMatches rank(String anchor, Collection<String> pins, List<String> candidates,
                               Pigments.Faces faces, Style style) {
        var base = profile(anchor, faces, style);
        boolean natural = style == Style.NATURAL;
        var used = new HashSet<Integer>();
        used.add(base.tone().rgb());
        var references = new ArrayList<PaletteAffinity>();
        references.add(base);
        boolean needsAccent = style == Style.VALUE;
        for (String pin : new TreeSet<>(pins)) {
            var other = profile(pin, faces, style);
            if (!used.add(other.tone().rgb())) continue;
            if (ColorMatch.tint(base.tone(), other.tone()) >= .045) needsAccent = false;
            // An unrelated pin on the far side of a gradient must not pull this end away.
            if (base.withinSpan(other, natural)) references.add(other);
        }
        var ranked = new ArrayList<Candidate>();
        var accents = new ArrayList<Candidate>();
        for (String id : candidates) {
            var other = profile(id, faces, style);
            if (used.contains(other.tone().rgb())) continue;
            if (!natural && !other.texture().quiet(other.tone())) continue;
            if (base.withinSpan(other, natural))
                ranked.add(new Candidate(id, other, base.distance(other, natural)));
            if (needsAccent && base.accent(other))
                accents.add(new Candidate(id, other, base.accentCost(other)));
        }
        return new PaletteMatches(faces, natural, references, group(ranked), group(accents));
    }

    private static List<Group> group(List<Candidate> ranked) {
        ranked.sort(Comparator.comparingDouble(Candidate::cost));
        // A repeated RGB gets one draw. Only equally good variants share its chance.
        var byColor = new LinkedHashMap<Integer, Group>();
        for (var match : ranked) {
            var group = byColor.computeIfAbsent(match.profile.tone().rgb(), key ->
                    new Group(match.profile, match.cost, new ArrayList<>()));
            if (match.cost == group.cost) group.faces.add(match.id);
        }
        return List.copyOf(byColor.values());
    }

    /** Candidates in range. A distant shade still needs an intermediate step during the roll. */
    List<List<String>> pool() {
        return groups.stream().map(group -> List.copyOf(group.faces)).toList();
    }

    // A short step can extend the row. The average distance keeps the result close
    // to the other swatches, and the span check prevents a long chain drifting away.
    private double fit(PaletteAffinity option, List<PaletteAffinity> row) {
        double closest = Double.POSITIVE_INFINITY;
        double total = 0;
        for (var member : row) {
            if (!option.withinSpan(member, natural)) return Double.POSITIVE_INFINITY;
            double distance = option.distance(member, natural);
            if (natural || option.adjacent(member)) closest = Math.min(closest, distance);
            total += distance;
        }
        return .55 * closest + .45 * total / row.size();
    }

    private String unused(Group group, Set<Object> seen, SplittableRandom random) {
        int start = random == null ? 0 : random.nextInt(group.faces.size());
        for (int i = 0; i < group.faces.size(); i++) {
            String id = group.faces.get((start + i) % group.faces.size());
            if (seen.add(faces.textureKey(id))) return id;
        }
        return null;
    }

    private record Draw(List<String> colors, List<PaletteAffinity> row, Set<Object> seen) {}

    private Draw draw(String anchor, Collection<String> pins, int limit, SplittableRandom random,
                      boolean diversify, Group start) {
        var remaining = new ArrayList<>(groups);
        var row = new ArrayList<>(references);
        var seen = new HashSet<Object>();
        seen.add(faces.textureKey(anchor));
        for (String pin : pins) seen.add(faces.textureKey(pin));
        var unique = new ArrayList<String>();
        if (start != null) {
            remaining.remove(start);
            String id = unused(start, seen, random);
            if (id == null) return new Draw(unique, row, seen);
            row.add(start.profile);
            unique.add(id);
        }
        while (!remaining.isEmpty() && unique.size() < limit) {
            double best = Double.POSITIVE_INFINITY;
            int index = -1;
            for (int i = 0; i < remaining.size(); i++) {
                var option = remaining.get(i);
                double score = fit(option.profile, row);
                // An exponential race weights draws by exp(-cost / temperature).
                // A fixed jitter window made some eligible reverse matches impossible.
                if (!Double.isFinite(score)) continue;
                if (diversify) {
                    double repeated = 0;
                    for (var member : row)
                        repeated = Math.max(repeated, SurfacePalette.redundancy(option.profile, member, natural));
                    score += (natural ? .045 : .04) * repeated;
                }
                if (random != null) score += (natural ? .045 : .025) * Math.log(random.nextExponential());
                if (score < best) {
                    best = score;
                    index = i;
                }
            }
            if (index == -1) break;
            var group = remaining.remove(index);
            String id = unused(group, seen, random);
            if (id == null) continue;
            row.add(group.profile);
            unique.add(id);
        }
        return new Draw(unique, row, seen);
    }

    private void varyGrain(Draw draw, SplittableRandom random) {
        int slot = SurfacePalette.repeatedShade(draw.row);
        if (slot < 1) return;
        var remaining = new ArrayList<>(draw.row);
        remaining.remove(slot);
        double best = .16;
        Group choice = null;
        for (var option : groups) {
            double score = SurfacePalette.grainScore(option.profile, remaining);
            if (score <= best || !Double.isFinite(fit(option.profile, remaining))) continue;
            if (option.faces.stream().allMatch(id -> draw.seen.contains(faces.textureKey(id)))) continue;
            choice = option;
            best = score;
        }
        if (choice == null) return;
        String next = unused(choice, draw.seen, random);
        draw.colors.remove(slot - 1); // The anchor is only present in the profile list.
        draw.colors.add(next);
    }

    Iterator<String> choices(int seed, String anchor, Collection<String> pins, int slots) {
        // Multiple pins have their own interpolation and can compete for the same
        // remaining texture at either end. Keep alternates for that case.
        boolean multiple = pins.stream().anyMatch(pin -> !anchor.equals(pin));
        int limit = multiple ? BrushSettings.MAX_MIX : slots;
        var random = seed == 0 ? null : new SplittableRandom(seed);
        var best = draw(anchor, pins, limit, random, false, null);
        if (!multiple && slots >= 3 && groups.size() >= 3) {
            // Always include the reciprocal nearest-neighbor result. Compare it
            // to a bounded set of complete alternatives without rescanning sprites.
            var alternatives = new SplittableRandom(seed);
            double cost = SurfacePalette.cost(best.row, natural);
            int trials = seed == 0 ? 12 : 2;
            // A first companion can close off an entire direction in color space.
            // Try distinct starts before revisiting one, without changing Shuffle odds.
            boolean explore = seed == 0 && !natural;
            var starts = groups.iterator();
            for (int i = 0; i < trials; i++) {
                Group start = null;
                if (explore) {
                    // The pool is already sorted by reciprocal distance to the anchor.
                    while (starts.hasNext()) {
                        var option = starts.next();
                        if (option.profile.adjacent(references.getFirst())) {
                            start = option;
                            break;
                        }
                    }
                    if (start == null) break;
                }
                var next = draw(anchor, pins, limit, explore || seed == 0 && i == 0 ? null : alternatives.split(),
                        true, start);
                if (next.colors.size() < best.colors.size()) continue;
                double candidate = SurfacePalette.cost(next.row, natural);
                if (next.colors.size() > best.colors.size() || candidate < cost) {
                    best = next;
                    cost = candidate;
                }
            }
        }
        // A single automatic strip can spare one near-duplicate. Keep the
        // original seeded draws available on Shuffle, including plain textures.
        if (!multiple && !natural && best.colors.size() >= 3 && (seed == 0 || seed % 3 == 0))
            varyGrain(best, random);
        var unique = best.colors;
        var seen = best.seen;
        // Value keeps the matching Subtle prefix and changes one outer slot.
        if (slots > 0 && !accents.isEmpty()) {
            int index = Math.min(slots - 1, unique.size());
            int start = random == null ? 0 : random.nextInt(accents.size());
            for (int i = 0; i < accents.size(); i++) {
                var group = accents.get((start + i) % accents.size());
                String id = unused(group, seen, random);
                if (id != null) {
                    unique.add(index, id);
                    break;
                }
            }
        }
        return unique.iterator();
    }
}
