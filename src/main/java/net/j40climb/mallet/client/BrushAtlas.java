package net.j40climb.mallet.client;

import java.util.*;
import net.j40climb.mallet.brush.Pigments;
import net.j40climb.mallet.brush.Pigments.Tone;
import net.j40climb.mallet.client.BrushColors.Block;

/** Quantize visible block colors in OKLab. Every tile is an eligible face, never a synthetic average. */
final class BrushAtlas {
    static final int COLUMNS = 16;
    // The browser groups broadly. Blend's tighter color limits still apply to generated palettes.
    private static final double RADIUS = .125;

    private static final Comparator<Block> COLOR_ORDER =
            Comparator.comparingInt((Block b) -> b.tone().rgb()).thenComparing(Block::id);

    private record Group(Block tile, List<Block> members) {}
    private record Pair(int first, int second, double distance) {}

    private final List<Group> groups;
    private final List<Block> anchors;
    private final Map<String, Integer> membership = new HashMap<>();

    BrushAtlas(List<Block> blocks) {
        this(blocks, id -> List.of());
    }

    BrushAtlas(List<Block> blocks, java.util.function.Function<String, List<Tone>> components) {
        var clusters = cluster(blocks);
        // Keep the original tiles for component lookup even when several share one browser page.
        anchors = clusters.stream().map(Group::tile).toList();
        combineShades(clusters);
        // Bands position tiles after grouping. A column boundary cannot split near-identical colors.
        var columns = new ArrayList<List<Group>>(COLUMNS);
        for (int i = 0; i < COLUMNS; i++) columns.add(new ArrayList<>());
        for (var group : clusters) columns.get(column(group.tile.tone())).add(group);
        groups = new ArrayList<>();
        for (int col = 0; col < COLUMNS; col++) {
            var shades = columns.get(col);
            shades.sort(Comparator.comparingDouble((Group g) -> g.tile.tone().l()).reversed()
                    .thenComparing(g -> g.tile.id()));
            while (rows() < shades.size()) groups.addAll(Collections.nCopies(COLUMNS, null));
            for (int row = 0; row < shades.size(); row++) {
                int index = row * COLUMNS + col;
                var group = shades.get(row);
                groups.set(index, group);
                for (var block : group.members) membership.put(block.id(), index);
            }
        }
        // Keep the original clusters, counts and tiles independent of secondary matches.
        var extras = new HashMap<Integer, Map<Block, Double>>();
        for (var block : blocks) {
            for (Tone component : components.apply(block.id())) {
                if (component.equals(block.tone())) continue;
                int index = closest(component);
                if (index < 0 || index == group(block.id())) continue;
                extras.computeIfAbsent(index, k -> new HashMap<>())
                        .merge(new Block(block.id(), component), tile(index).distance(component), Math::min);
            }
        }
        extras.forEach((index, matches) -> {
            var group = groups.get(index);
            var visible = new ArrayList<>(group.members);
            var seen = new HashSet<String>();
            matches.keySet().stream().sorted(Comparator.<Block>comparingDouble(matches::get).thenComparing(COLOR_ORDER))
                    .filter(b -> seen.add(b.id())).limit(BrushColors.CAPACITY - visible.size()).forEach(visible::add);
            groups.set(index, new Group(group.tile, List.copyOf(visible)));
        });
    }

    int closest(Tone color) {
        int result = -1;
        double best = Double.POSITIVE_INFINITY;
        for (Block candidate : anchors) {
            if (!related(candidate.tone(), color)) continue;
            double distance = candidate.distance(color);
            if (distance > .20 * .20) continue;
            if (distance < best) {
                result = group(candidate.id());
                best = distance;
            }
        }
        return result;
    }

    int rows() { return groups.size() / COLUMNS; }
    int group(String id) { return membership.getOrDefault(id, -1); }

    Block tile(int index) {
        var group = groups.get(index);
        return group == null ? null : group.tile;
    }

    List<Block> members(int index) {
        return index < 0 || groups.get(index) == null ? List.of() : groups.get(index).members;
    }

    private static double chroma(Tone t) { return Math.hypot(t.a(), t.b()); }

    private static final double WHITE_LIGHTNESS = .825;

    // Scale the allowed tint continuously from 0.02 at black to 0.04 at white.
    // WHITE_LIGHTNESS only separates shades after neutral classification.
    private static boolean neutral(Tone t) {
        return chroma(t) < .02 + .02 * t.l();
    }

    private static boolean related(Tone a, Tone b) {
        boolean first = neutral(a), second = neutral(b);
        if (first || second) return first && second;
        return Math.hypot(a.a() - b.a(), a.b() - b.b()) <= .025 || nearHue(a, b, 36);
    }

    /** Merge closest colors first. Every pair in a merged group must remain compatible.
     * The number of available materials never forces a merge. */
    private static List<Group> cluster(List<Block> input) {
        var byRgb = new TreeMap<Integer,List<Block>>();
        for (var b : input) byRgb.computeIfAbsent(b.tone().rgb(), k -> new ArrayList<>()).add(b);
        var groups = new ArrayList<Group>();
        for (var same : byRgb.values()) {
            same.sort(COLOR_ORDER);
            int pages = Math.ceilDiv(same.size(), BrushColors.CAPACITY);
            for (int page = 0; page < pages; page++) {
                var part = List.copyOf(same.subList(page * same.size() / pages, (page + 1) * same.size() / pages));
                groups.add(new Group(part.getFirst(), part));
            }
        }
        var edges = new ArrayList<Pair>();
        for (int i = 0; i < groups.size(); i++) for (int j = i + 1; j < groups.size(); j++) {
            Block a = groups.get(i).tile, b = groups.get(j).tile;
            if (compatible(a,b)) edges.add(new Pair(i, j, a.distance(b.tone())));
        }
        edges.sort(Comparator.comparingDouble(Pair::distance));
        int[] owner = java.util.stream.IntStream.range(0, groups.size()).toArray();
        for (var edge : edges) {
            int a = owner[edge.first], b = owner[edge.second];
            if (a == b) continue;
            var left = groups.get(a).members;
            var right = groups.get(b).members;
            if (left.size() + right.size() > BrushColors.CAPACITY || !compatible(left, right)) continue;
            var joined = new ArrayList<>(left);
            joined.addAll(right);
            joined.sort(COLOR_ORDER);
            var distinct = new ArrayList<Block>();
            for (var block : joined)
                if (distinct.isEmpty() || block.tone().rgb() != distinct.getLast().tone().rgb()) distinct.add(block);
            var mean = average(distinct);
            var center = distinct.stream().min(Comparator.comparingDouble(x -> x.distance(mean))).orElseThrow();
            if (distinct.stream().anyMatch(x -> x.distance(center.tone()) > RADIUS * RADIUS)) continue;
            groups.set(a, new Group(center, List.copyOf(joined)));
            groups.set(b, null);
            for (int i = 0; i < owner.length; i++) if (owner[i] == b) owner[i] = a;
        }
        groups.removeIf(Objects::isNull);
        mergeSparse(groups);
        return groups;
    }

    // Give small groups a second chance after the strict, all-pairs pass. Keep
    // the receiving tile fixed so a chain of merges cannot walk across the spectrum.
    private static void mergeSparse(List<Group> groups) {
        var edges = new ArrayList<Pair>();
        for (int i = 0; i < groups.size(); i++) {
            Group from = groups.get(i);
            if (from.members.size() >= 6) continue;
            for (int j = 0; j < groups.size(); j++) {
                Group to = groups.get(j);
                if (i == j) continue;
                double distance = from.tile.distance(to.tile.tone());
                if (distance <= .15 * .15) edges.add(new Pair(i, j, distance));
            }
        }
        edges.sort(Comparator.comparingDouble(Pair::distance));
        for (Pair edge : edges) {
            Group from = groups.get(edge.first), to = groups.get(edge.second);
            if (from == null || to == null || from.members.size() >= 6
                    || from.members.size() > to.members.size()
                    || from.members.size() + to.members.size() > BrushColors.CAPACITY) continue;
            if (!from.members.stream().allMatch(b -> closeToTile(b, to.tile.tone()))) continue;
            var merged = new ArrayList<>(to.members);
            merged.addAll(from.members);
            groups.set(edge.second, new Group(to.tile, List.copyOf(merged)));
            groups.set(edge.first, null);
        }
        groups.removeIf(Objects::isNull);
    }

    // Combine neighboring sparse shades for browsing. Bound the full span so a chain
    // of small groups cannot bridge unrelated hues. Never force a full page.
    private static void combineShades(List<Group> groups) {
        var links = new ArrayList<Pair>();
        int[] owner = new int[groups.size()];
        var tiles = new ArrayList<List<Tone>>();
        for (int i = 0; i < groups.size(); i++) {
            owner[i] = i;
            Group a = groups.get(i);
            Tone x = a.tile.tone();
            tiles.add(new ArrayList<>(List.of(x)));
            for (int j = 0; j < i; j++) {
                Group b = groups.get(j);
                Tone y = b.tile.tone();
                if (neutral(x) != neutral(y)) continue;
                int small = Math.min(a.members.size(), b.members.size());
                if (neutral(x)) {
                    if (Math.max(x.l(), y.l()) >= WHITE_LIGHTNESS || small > 2 * BrushColors.SIDE) continue;
                    links.add(new Pair(i, j, a.tile.distance(y)));
                } else {
                    if (small >= BrushColors.SIDE) continue;
                    boolean bothSparse = Math.max(a.members.size(), b.members.size()) < BrushColors.SIDE;
                    if (!nearHue(x, y, bothSparse ? 40 : 24)) continue;
                    // Rows carry lightness. Prefer the closest tint when several families fit.
                    double dl = (x.l() - y.l()) * .25, da = x.a() - y.a(), db = x.b() - y.b();
                    links.add(new Pair(i, j, dl * dl + da * da + db * db));
                }
            }
        }
        links.sort(Comparator.comparingDouble(Pair::distance));
        for (var edge : links) {
            int a = owner[edge.first], b = owner[edge.second];
            if (a == b) continue;
            Group left = groups.get(a), right = groups.get(b);
            boolean gray = neutral(left.tile.tone());
            int limit = gray ? BrushColors.CAPACITY : 3 * BrushColors.SIDE;
            if (left.members.size() + right.members.size() > limit) continue;
            if (!tiles.get(a).stream().allMatch(x -> tiles.get(b).stream().allMatch(y ->
                    gray ? Math.abs(x.l() - y.l()) <= .16 :
                            nearHue(x, y, 48) && Math.abs(x.l() - y.l()) <= .42))) continue;
            var merged = new ArrayList<>(left.members);
            merged.addAll(right.members);
            Block tile = left.members.size() > right.members.size() ? left.tile : right.tile;
            groups.set(a, new Group(tile, List.copyOf(merged)));
            groups.set(b, null);
            tiles.get(a).addAll(tiles.get(b));
            for (int i = 0; i < owner.length; i++) if (owner[i] == b) owner[i] = a;
        }
        groups.removeIf(Objects::isNull);
    }

    private static boolean nearHue(Tone x, Tone y, int degrees) {
        return x.a() * y.a() + x.b() * y.b() >= chroma(x) * chroma(y) * Math.cos(Math.toRadians(degrees));
    }

    private static boolean closeToTile(Block block, Tone tile) {
        Tone tone = block.tone();
        if (block.distance(tile) > .16 * .16) return false;
        double tint = Math.hypot(tone.a() - tile.a(), tone.b() - tile.b());
        if (tint <= .035) return true;
        return related(tone, tile) && tint <= .095;
    }

    private static boolean compatible(List<Block> a, List<Block> b) {
        for (var x : a) for (var y : b) if (!compatible(x,y)) return false;
        return true;
    }

    private static boolean compatible(Block x, Block y) {
        Tone a = x.tone(), b = y.tone();
        if (!related(a, b)) return false;
        if (column(a) == 0) return neutralBand(a) == neutralBand(b);
        return Math.abs(chroma(a) - chroma(b)) <= .085 && x.distance(b) <= .20 * .20;
    }

    private static int neutralBand(Tone tone) {
        double l = tone.l();
        if (l < .34) return 0;
        if (l < .51) return 1;
        if (l < .68) return 2;
        return l < WHITE_LIGHTNESS ? 3 : 4;
    }

    // A fixed OKLCh hue interval stays in the same place even when the stock filter changes.
    // Center the red band near 29 degrees so warm reds stay together across the spectrum.
    static int column(Tone tone) {
        if (neutral(tone)) return 0;
        double degrees = Math.toDegrees(Math.atan2(tone.b(), tone.a()));
        return 1 + (int) (((degrees + 360 - 17) % 360) * (COLUMNS - 1) / 360);
    }

    private static Tone average(List<Block> members) {
        double l = 0, a = 0, b = 0;
        for (Block block : members) {
            l += block.tone().l();
            a += block.tone().a();
            b += block.tone().b();
        }
        int count = members.size();
        return new Tone(0, l / count, a / count, b / count);
    }
}
