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
    private static final double EARTH_RADIUS = .155;

    private static final int MIN_GROUP = 9;
    private static final Comparator<Block> COLOR_ORDER =
            Comparator.comparingInt((Block b) -> b.tone().rgb()).thenComparing(Block::id);

    private record Group(Block tile, List<Block> members, boolean sparse) {
        Group(Block tile, List<Block> members) {
            this(tile, List.copyOf(members), members.stream().map(b -> Pigments.swatch(b.id()))
                    .distinct().limit(MIN_GROUP).count() < MIN_GROUP);
        }
    }

    private final List<Group> groups;
    private final Map<String, Integer> membership = new HashMap<>();

    BrushAtlas(List<Block> blocks) {
        this(blocks, id -> List.of());
    }

    BrushAtlas(List<Block> blocks, java.util.function.Function<String, List<Tone>> components) {
        var bands = new ArrayList<List<Block>>(COLUMNS);
        for (int i = 0; i < COLUMNS; i++) bands.add(new ArrayList<>());
        for (var block : blocks) bands.get(column(block.tone())).add(block);
        var clusters = new ArrayList<Group>();
        for (int col = 0; col < COLUMNS; col++) {
            var band = bands.get(col);
            if (band.isEmpty()) continue;
            // Stable input makes ties independent of registry order.
            band.sort(COLOR_ORDER);
            if (col == 0) {
                band.stream().collect(java.util.stream.Collectors.groupingBy(b -> neutralBand(b.tone()),
                        TreeMap::new, java.util.stream.Collectors.toList()))
                        .values().forEach(values -> split(values, clusters, Double.POSITIVE_INFINITY));
            } else {
                split(band, clusters, col == 2 || col == 3 ? EARTH_RADIUS : RADIUS);
            }
        }
        mergeSmall(clusters);
        // A merge may cross a hue boundary. File the result by the actual visible tile.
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
                int index = closest(component);
                if (index < 0 || index == group(block.id())) continue;
                extras.computeIfAbsent(index, k -> new HashMap<>())
                        .merge(block, tile(index).distance(component), Math::min);
            }
        }
        extras.forEach((index, matches) -> {
            var group = groups.get(index);
            var visible = new ArrayList<>(group.members);
            matches.keySet().stream().sorted(Comparator.<Block>comparingDouble(matches::get).thenComparing(COLOR_ORDER))
                    .limit(BrushColors.CAPACITY - visible.size()).forEach(visible::add);
            groups.set(index, new Group(group.tile, List.copyOf(visible), group.sparse));
        });
    }

    private int closest(Tone color) {
        // Prefer the matching hue band. If it is empty, avoid matching a bright
        // accent to a different hue just because the two share a lightness.
        int band = column(color), result = -1;
        double best = Double.POSITIVE_INFINITY;
        for (int i = 0; i < groups.size(); i++) {
            Block candidate = tile(i);
            if (candidate == null) continue;
            double distance = candidate.distance(color);
            if (distance > .30 * .30) continue;
            if (i % COLUMNS != band) {
                if (band == 0 || i % COLUMNS == 0) continue;
                double dl = candidate.tone().l() - color.l();
                distance = 1 + distance - .85 * dl * dl;
            }
            if (distance < best) {
                result = i;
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

    List<Block> nearby(int index, Tone target, int limit) {
        var current = index < 0 ? null : groups.get(index);
        return groups.stream().filter(g -> g != null && g != current).map(Group::tile)
                .filter(b -> current == null || !current.members.contains(b))
                .sorted(Comparator.comparingDouble(b -> b.distance(target))).limit(limit).toList();
    }

    // Join the closest pair involving a sparse group first, so adjacent rare colors
    // can form a useful group together before being absorbed by more common colors.
    private static void mergeSmall(List<Group> clusters) {
        while (clusters.size() > 1) {
            Group small = null, nearest = null;
            double best = Double.POSITIVE_INFINITY;
            for (var group : clusters) {
                if (!group.sparse) continue;
                for (var other : clusters) {
                    if (other == group) continue;
                    double distance = group.tile.distance(other.tile.tone());
                    if (distance < best) {
                        small = group;
                        nearest = other;
                        best = distance;
                    }
                }
            }
            if (small == null) return;
            clusters.remove(small);
            clusters.remove(nearest);
            var joined = new ArrayList<>(small.members);
            joined.addAll(nearest.members);
            // Reserve a second tile on overflow. Rotated faces use slots, but
            // only distinct blocks count toward the minimum on the new tile.
            if (joined.size() > BrushColors.CAPACITY) {
                var target = small.tile.tone();
                joined.sort(Comparator.comparingDouble(b -> b.distance(target)));
                var ids = new HashSet<String>();
                var closest = new ArrayList<Block>();
                for (var it = joined.iterator(); it.hasNext() && ids.size() < MIN_GROUP;) {
                    var face = it.next();
                    if (ids.add(Pigments.swatch(face.id()))) {
                        closest.add(face);
                        it.remove();
                    }
                }
                while (joined.size() > BrushColors.CAPACITY) closest.add(joined.removeFirst());
                combine(closest, clusters);
            }
            combine(joined, clusters);
        }
    }

    private static void combine(List<Block> members, List<Group> clusters) {
        members.sort(COLOR_ORDER);
        split(members, clusters, Double.POSITIVE_INFINITY);
    }

    private static int neutralBand(Tone tone) {
        double l = tone.l();
        if (l < .34) return 0;
        if (l < .51) return 1;
        if (l < .68) return 2;
        return l < .84 ? 3 : 4;
    }

    // A fixed OKLCh hue interval stays in the same place even when the stock filter changes.
    // Center the red band near 29 degrees so warm reds stay together across the spectrum.
    static int column(Tone tone) {
        if (Math.hypot(tone.a(), tone.b()) < .035) return 0;
        double degrees = Math.toDegrees(Math.atan2(tone.b(), tone.a()));
        return 1 + (int) (((degrees + 360 - 17) % 360) * (COLUMNS - 1) / 360);
    }

    // Count identical RGBs only once when choosing a split or a tile, but keep every
    // distinct block face browsable. Test the radius against the real selectable tile.
    private static void split(List<Block> members, List<Group> result, double radius) {
        var distinct = new ArrayList<Block>();
        for (var b : members)
            if (distinct.isEmpty() || b.tone().rgb() != distinct.getLast().tone().rgb()) distinct.add(b);
        var mean = average(distinct);
        var tile = distinct.stream().min(Comparator.comparingDouble(b -> b.distance(mean))).orElseThrow();
        if (members.size() <= BrushColors.CAPACITY
                && distinct.stream().allMatch(b -> b.distance(tile.tone()) <= radius * radius)) {
            result.add(new Group(tile, members));
            return;
        }
        if (distinct.size() == 1) {
            // A resource pack can give many different items exactly the same texture.
            for (int i = 0; i < members.size(); i += BrushColors.CAPACITY) {
                var part = members.subList(i, Math.min(i + BrushColors.CAPACITY, members.size()));
                result.add(new Group(part.getFirst(), part));
            }
            return;
        }
        double[] spread = variance(distinct, mean);
        int axis = spread[0] >= Math.max(spread[1], spread[2]) ? 0 : spread[1] >= spread[2] ? 1 : 2;
        var low = new ArrayList<Block>();
        var high = new ArrayList<Block>();
        for (var block : members) {
            Tone t = block.tone();
            boolean lower = switch (axis) {
                case 0 -> t.l() < mean.l();
                case 1 -> t.a() < mean.a();
                default -> t.b() < mean.b();
            };
            (lower ? low : high).add(block);
        }
        split(low, result, radius);
        split(high, result, radius);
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

    private static double[] variance(List<Block> members, Tone mean) {
        double[] sum = new double[3];
        for (Block block : members) {
            Tone t = block.tone();
            sum[0] += (t.l() - mean.l()) * (t.l() - mean.l());
            sum[1] += (t.a() - mean.a()) * (t.a() - mean.a());
            sum[2] += (t.b() - mean.b()) * (t.b() - mean.b());
        }
        return sum;
    }
}
