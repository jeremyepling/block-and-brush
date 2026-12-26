package net.j40climb.mallet.client;

import java.util.List;
import net.j40climb.mallet.client.BrushColors.Block;

/** One stable grid per hue. Shade shortcuts reveal a slot without repartitioning the grid. */
final class BrushColumn {
    final BrushLayout.GridScroll view = new BrushLayout.GridScroll();
    private final Block[] cells;

    BrushColumn(List<Block> faces) {
        cells = BrushGrid.arrange(faces, faces.getFirst().tone());
        view.reset(cells.length / BrushColors.SIDE * BrushLayout.TILE);
    }

    int size() { return cells.length; }
    Block cell(int slot) { return cells[slot]; }
    String id(int slot) { return cells[slot] == null ? null : cells[slot].id(); }
    int x(int slot) { return BrushLayout.colorX(slot, this::id); }
    int y(int slot) {
        return BrushLayout.colorY(slot) + Math.max(0, view.height() - view.content()) / 2 - view.offset();
    }

    void reveal(int slot, boolean first, boolean last) {
        int top = slot / BrushColors.SIDE * BrushLayout.TILE;
        int bottom = top + BrushLayout.TILE;
        if (first && bottom <= view.height()) view.jump(0);
        else if (last && top >= view.maximum()) view.jump(view.maximum());
        else view.jump((top + bottom - view.height()) / 2);
    }
}
