package net.j40climb.mallet.client;

import java.util.*;
import net.j40climb.mallet.brush.Pigments.Tone;
import net.j40climb.mallet.client.BrushColors.Block;

/** Quantize visible block colors in OKLab. Every tile is an eligible face, never a synthetic average. */
final class BrushAtlas {
    static final int COLUMNS = 16, ROWS = 6, SIZE = COLUMNS * ROWS;

    private BrushAtlas() {}

    static Block[] build(List<Block> blocks) {
        var tiles = new Block[SIZE];
        if (blocks.isEmpty()) return tiles;
        // Shared textures (including waxed variants) should have no extra influence.
        var unique = new TreeMap<Integer, Block>();
        for (var b : blocks) unique.merge(b.tone().rgb(), b,
                (a, other) -> a.id().compareTo(other.id()) < 0 ? a : other);
        var clusters = new PriorityQueue<Cluster>(Comparator.comparingDouble(Cluster::error).reversed()
                .thenComparingInt(c -> c.members.getFirst().tone().rgb()));
        clusters.add(new Cluster(List.copyOf(unique.values())));
        // Split the group with the most color variation. Dense ranges get finer steps,
        // but a stack of almost identical shades cannot fill the map.
        while (clusters.size() < SIZE && clusters.element().error > 0) {
            var group = clusters.remove();
            var low = new ArrayList<Block>();
            var high = new ArrayList<Block>();
            for (var block : group.members)
                (group.lower(block.tone()) ? low : high).add(block);
            clusters.add(new Cluster(low));
            clusters.add(new Cluster(high));
        }
        var colors = new ArrayList<Block>();
        for (var group : clusters) colors.add(group.representative());
        colors.sort(Comparator.comparingDouble(BrushAtlas::hue).thenComparing(Block::id));
        int columns = Math.min(COLUMNS, colors.size());
        for (int col = 0; col < columns; col++) {
            var stripe = colors.subList(col * colors.size() / columns, (col + 1) * colors.size() / columns);
            stripe.sort(Comparator.comparingDouble((Block b) -> b.tone().l()).reversed());
            for (int row = 0; row < stripe.size(); row++) tiles[row * COLUMNS + col] = stripe.get(row);
        }
        return tiles;
    }

    // Separate grays before ordering hue so minute tints do not scatter the stone shades.
    private static double hue(Block block) {
        Tone t = block.tone();
        if (Math.hypot(t.a(), t.b()) < .025) return -1;
        double h = Math.atan2(t.b(), t.a());
        return h < 0 ? h + Math.PI * 2 : h;
    }

    private record Cluster(List<Block> members, Tone mean, int axis, double error) {
        Cluster(List<Block> members) {
            this(members, average(members));
        }

        private Cluster(List<Block> members, Tone mean) {
            this(members, mean, variance(members, mean));
        }

        private Cluster(List<Block> members, Tone mean, double[] variance) {
            this(members, mean, variance[0] >= Math.max(variance[1], variance[2]) ? 0
                            : variance[1] >= variance[2] ? 1 : 2,
                    members.size() > 1 && members.stream().anyMatch(b -> b.distance(mean) > .016 * .016)
                            ? variance[0] + variance[1] + variance[2] : 0);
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

        boolean lower(Tone t) {
            return switch (axis) {
                case 0 -> t.l() < mean.l();
                case 1 -> t.a() < mean.a();
                default -> t.b() < mean.b();
            };
        }

        Block representative() {
            return members.stream().min(Comparator.comparingDouble(b -> b.distance(mean))).orElseThrow();
        }
    }
}
