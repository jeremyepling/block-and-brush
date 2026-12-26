package net.j40climb.mallet.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.j40climb.mallet.brush.Pigments.Tone;
import net.j40climb.mallet.client.BrushColors.Block;

/** One stable lightness / chroma map per hue, independent of the selected face. */
final class BrushGrid {
    private static final int SIDE = BrushColors.SIDE;
    private static final double MAX_LIGHTNESS_SHIFT = .035;

    private BrushGrid() {}

    static Block[] arrange(List<Block> choices, Tone tile) {
        if (choices.isEmpty()) return new Block[0];
        // Neutral faces have almost no chroma. Keep their cool-to-warm axis.
        boolean gray = BrushAtlas.column(tile) == 0;
        Comparator<Block> warmth = Comparator.comparingDouble(b -> b.tone().b());
        Comparator<Block> vividness = Comparator.comparingDouble(BrushGrid::chroma);
        var tint = (gray ? warmth.thenComparing(vividness) : vividness.thenComparing(warmth))
                .thenComparing(Block::id);
        var ordered = new ArrayList<>(choices);
        ordered.sort(Comparator.comparingDouble((Block b) -> b.tone().l()).reversed().thenComparing(tint));
        int count = ordered.size();
        int width = Math.min(SIDE, (int) Math.ceil(Math.sqrt(count)));
        int rows = Math.ceilDiv(count, width);
        var grid = new Block[rows * SIDE];
        int start = 0;
        for (int row = 0; row < rows; row++) {
            int left = rows - row;
            int end = start + Math.ceilDiv(count - start, left);
            // Prefer a natural lightness break near the end of a row when space permits.
            int lo = Math.max(end - 1, Math.max(start + 1, count - (left - 1) * width));
            int hi = Math.min(start + width, count - left + 1);
            if (left > 1) {
                double gap = .04;
                for (int i = lo; i <= hi; i++) {
                    double delta = ordered.get(i - 1).tone().l() - ordered.get(i).tone().l();
                    if (delta > gap) {
                        end = i;
                        gap = delta;
                    }
                }
            }
            var strip = ordered.subList(start, end);
            strip.sort(tint);
            int x = (SIDE - strip.size()) / 2;
            int split = strip.size() < SIDE ? tintBreak(strip) : -1;
            if (split >= 0) x = (SIDE - strip.size() - 1) / 2;
            for (int i = 0; i < strip.size(); i++) {
                if (i == split) x++;
                grid[row * SIDE + x++] = strip.get(i);
            }
            start = end;
        }
        if (!gray && width > 1) {
            var scale = ordered.stream().mapToDouble(BrushGrid::chroma).summaryStatistics();
            refine(grid, (scale.getMax() - scale.getMin()) / (width - 1));
        }
        return grid;
    }

    private static double chroma(Block face) {
        Tone tone = face.tone();
        return Math.hypot(tone.a(), tone.b());
    }

    // Try exchanges within a row or across its lower boundary. Score only changed
    // edges, so a long modded column still takes bounded work per face per pass.
    private static void refine(Block[] grid, double step) {
        Block[] initial = grid.clone();
        for (int pass = 0; pass < 4; pass++) {
            boolean changed = false;
            for (int i = 0; i < grid.length; i++) {
                Block a = grid[i];
                if (a == null) continue;
                int best = i;
                double gain = 1e-12;
                int end = Math.min(grid.length, (i / SIDE + 2) * SIDE);
                for (int j = i + 1; j < end; j++) {
                    Block b = grid[j];
                    if (b == null || a.tone().equals(b.tone())) continue;
                    double li = initial[i].tone().l(), lj = initial[j].tone().l();
                    if (Math.abs(b.tone().l() - li) > MAX_LIGHTNESS_SHIFT
                            || Math.abs(a.tone().l() - lj) > MAX_LIGHTNESS_SHIFT) continue;
                    // Reduction in squared error to the two axis targets, plus
                    // reduction in four-neighbor OKLab distances. The shared edge cancels.
                    double axes = (a.tone().l() - b.tone().l()) * (lj - li)
                            + (chroma(a) - chroma(b)) * (j % SIDE - i % SIDE) * step;
                    // Compare the axis error with the mean over four neighbor directions.
                    double improvement = 2 * axes + (edgeGain(grid, i, j) + edgeGain(grid, j, i)) / 4;
                    if (improvement > gain) {
                        gain = improvement;
                        best = j;
                    }
                }
                if (best != i) {
                    grid[i] = grid[best];
                    grid[best] = a;
                    changed = true;
                }
            }
            if (!changed) break;
        }
    }

    private static double edgeGain(Block[] grid, int slot, int other) {
        double gain = 0;
        if (slot % SIDE > 0) gain += edgeGain(grid, slot, other, slot - 1);
        if (slot % SIDE < SIDE - 1) gain += edgeGain(grid, slot, other, slot + 1);
        if (slot >= SIDE) gain += edgeGain(grid, slot, other, slot - SIDE);
        if (slot + SIDE < grid.length) gain += edgeGain(grid, slot, other, slot + SIDE);
        return gain;
    }

    private static double edgeGain(Block[] grid, int slot, int other, int neighbor) {
        if (neighbor == other || grid[neighbor] == null) return 0;
        Tone tone = grid[neighbor].tone();
        return grid[slot].distance(tone) - grid[other].distance(tone);
    }

    private static int tintBreak(List<Block> row) {
        double gap = .10;
        int split = -1;
        for (int i = 1; i < row.size(); i++) {
            Tone a = row.get(i - 1).tone(), b = row.get(i).tone();
            double delta = Math.hypot(a.a() - b.a(), a.b() - b.b());
            if (delta > gap) {
                split = i;
                gap = delta;
            }
        }
        return split;
    }
}
