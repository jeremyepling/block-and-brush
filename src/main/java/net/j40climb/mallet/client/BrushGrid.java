package net.j40climb.mallet.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.j40climb.mallet.brush.Pigments.Tone;
import net.j40climb.mallet.client.BrushColors.Block;

/** Compact shade rows. Equal colors always have a stable face order. */
final class BrushGrid {
    private static final int SIDE = BrushColors.SIDE;

    private BrushGrid() {}

    static Block[] arrange(List<Block> choices, Tone tile) {
        if (choices.isEmpty()) return new Block[0];
        // Rotate hue around the group's own color so reds do not split at the hue wrap.
        // Hue is unstable near gray. Use the blue-yellow axis for cool to warm instead.
        boolean gray = BrushAtlas.column(tile) == 0;
        Comparator<Block> tint = Comparator.comparingDouble(b -> gray ? b.tone().b() : hue(b.tone(), tile));
        tint = tint.thenComparingDouble(b -> Math.hypot(b.tone().a(), b.tone().b())).thenComparing(Block::id);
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
        return grid;
    }

    private static double hue(Tone t, Tone tile) {
        return Math.atan2(tile.a() * t.b() - tile.b() * t.a(), tile.a() * t.a() + tile.b() * t.b());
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
