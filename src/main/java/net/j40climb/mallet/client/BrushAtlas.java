package net.j40climb.mallet.client;

import java.util.*;
import java.util.function.Function;
import net.j40climb.mallet.brush.Pigments.Tone;
import net.j40climb.mallet.client.BrushColors.Block;

/** A face chooses its own hue and shade before filtering can change its neighbors. */
final class BrushAtlas {
    static final int COLUMNS = BrushHues.COLUMNS;
    private static final double[] LIGHTNESS = {.825, .68, .51, .34};
    private static final Comparator<Block> ORDER =
            Comparator.comparingInt((Block b) -> b.tone().rgb()).thenComparing(Block::id);

    private record Group(Block tile, List<Block> members) {}
    private final List<Group> groups = new ArrayList<>();
    private final Map<String, Integer> membership = new HashMap<>();
    private final Map<String, Integer> secondary = new HashMap<>();

    BrushAtlas(List<Block> blocks) { this(blocks, id -> List.of()); }

    BrushAtlas(List<Block> blocks, Function<String, List<Tone>> components) {
        var buckets = new TreeMap<Integer, List<Block>>();
        for (var block : blocks) {
            Tone tone = block.tone();
            int shade = 0;
            while (shade < LIGHTNESS.length && tone.l() < LIGHTNESS[shade]) shade++;
            buckets.computeIfAbsent(shade * COLUMNS + column(tone), k -> new ArrayList<>()).add(block);
        }
        // Compact empty shade rows independently. Only real primary faces can anchor a tile.
        int[] heights = new int[COLUMNS];
        buckets.forEach((key, members) -> {
            int col = key % COLUMNS;
            int index = heights[col]++ * COLUMNS + col;
            while (index >= groups.size()) groups.addAll(Collections.nCopies(COLUMNS, null));
            members.sort(ORDER);
            groups.set(index, new Group(representative(members), members));
            for (var block : members) membership.put(block.id(), index);
        });

        // Reuse the nearest existing shade in the neighboring column. Only primary
        // faces participate in the representatives, so a shared face never moves a tile.
        var overlap = BrushHues.overlap(blocks);
        for (Block face : blocks) {
            Integer neighbor = overlap.get(face.tone().rgb());
            if (neighbor != null)
                secondary.put(face.id(), closest(face.tone(), neighbor, Double.POSITIVE_INFINITY));
        }

        // Keep secondary color metadata separate from primary membership and grid layout.
        for (var block : blocks) {
            int primary = group(block.id());
            int previous = -1;
            for (Tone tone : components.apply(block.id())) {
                if (tone.equals(block.tone())) continue;
                int index = closest(tone);
                if (index < 0 || index == primary || index == previous) continue;
                groups.get(index).members.add(new Block(block.id(), tone));
                previous = index;
            }
        }
    }

    private static Block representative(List<Block> members) {
        // Identical faces do not get extra votes for the shade tile.
        double l = 0, a = 0, b = 0;
        int count = 0;
        Block previous = null;
        for (Block block : members) {
            Tone t = block.tone();
            if (previous != null && previous.tone().rgb() == t.rgb()) continue;
            previous = block;
            l += t.l();
            a += t.a();
            b += t.b();
            count++;
        }
        Tone center = new Tone(0, l / count, a / count, b / count);
        return Collections.min(members, Comparator.comparingDouble(block -> block.distance(center)));
    }

    int closest(Tone color) {
        return closest(color, column(color), .20 * .20);
    }

    private int closest(Tone color, int family, double best) {
        int result = -1;
        for (int i = family; i < groups.size() && tile(i) != null; i += COLUMNS) {
            double distance = tile(i).distance(color);
            if (distance < best) {
                result = i;
                best = distance;
            }
        }
        return result;
    }

    int rows() { return groups.size() / COLUMNS; }
    int group(String id) { return membership.getOrDefault(id, -1); }
    int secondaryGroup(String id) { return secondary.getOrDefault(id, -1); }
    Block tile(int index) { return groups.get(index) == null ? null : groups.get(index).tile; }
    List<Block> members(int index) {
        return index < 0 || groups.get(index) == null ? List.of() : groups.get(index).members;
    }

    static int column(Tone tone) {
        return BrushHues.column(tone);
    }
}
