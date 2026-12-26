package net.j40climb.mallet.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;
import net.j40climb.mallet.client.BrushColors.Block;

/** The current hue's shade groups share one viewport. Scrolling never changes the chosen face. */
final class BrushColumn {
    private static final int GAP = 6;
    private static final int HEIGHT = BrushLayout.GRID_BOTTOM - BrushLayout.GRID_TOP;

    record Cluster(int group, Block[] cells, int origin, int top, int height) {
        String id(int slot) {
            return cells[slot] == null ? null : cells[slot].id();
        }

        int x(int slot) { return BrushLayout.colorX(slot, this::id); }
    }

    private final List<Cluster> clusters = new ArrayList<>();
    private final int height;
    private int scroll;

    BrushColumn(int selected, int rows, IntFunction<Block[]> arrange) {
        int top = 0;
        int first = selected < 0 ? -1 : selected % BrushAtlas.COLUMNS;
        for (int group = first; group < rows * BrushAtlas.COLUMNS; group += BrushAtlas.COLUMNS) {
            var cells = arrange.apply(group);
            if (cells == null) break;
            int start = 0, end = cells.length - 1;
            while (start <= end && cells[start] == null) start++;
            while (end >= start && cells[end] == null) end--;
            if (start > end) break;
            int origin = top - start / BrushColors.SIDE * BrushLayout.TILE;
            int span = (end / BrushColors.SIDE - start / BrushColors.SIDE + 1) * BrushLayout.TILE;
            clusters.add(new Cluster(group, cells, origin, top, span));
            top += span + GAP;
            if (group < 0) break;
        }
        height = Math.max(0, top - GAP);
        reveal(selected);
    }

    Cluster cluster(int group) {
        return clusters.get(group < 0 ? 0 : group / BrushAtlas.COLUMNS);
    }

    List<Cluster> clusters() { return clusters; }
    boolean visible(Cluster cluster) {
        return cluster.top() + cluster.height() > scroll && cluster.top() < scroll + HEIGHT;
    }

    int height() { return height; }
    int scroll() { return scroll; }
    int maximum() { return Math.max(0, height - HEIGHT); }
    void reveal(int group) { scroll = Math.min(cluster(group).top(), maximum()); }
    void scrollBy(int rows) { scroll = Math.clamp(scroll + rows * BrushLayout.TILE, 0, maximum()); }

    int y(Cluster cluster, int slot) {
        return BrushLayout.colorY(slot) + cluster.origin() + Math.max(0, HEIGHT - height) / 2 - scroll;
    }
}
