package net.j40climb.mallet.client;

import java.util.*;
import net.j40climb.mallet.brush.BrushColor;
import net.j40climb.mallet.brush.Pigments;
import net.j40climb.mallet.brush.Pigments.Tone;

/** One visible block face per choice. Each group has a fixed layout independent of the selection. */
final class BrushColors {
    static final int SIDE = 9, CENTER = SIDE * SIDE / 2;

    static final int CAPACITY = SIDE * SIDE;
    record Block(String id, Tone tone) {
        double distance(Tone target) {
            return net.j40climb.mallet.brush.ColorMatch.squared(tone, target);
        }
    }

    private final List<Block> blocks;
    private final Pigments.Faces faces;
    private BrushColumn column;
    private String base;
    private BrushAtlas atlas;
    private BrushLayout.AtlasColumns columns;
    private int active = -1, selectedSlot = -1;
    private BrushColor color;

    BrushColors(String start, Set<String> stock, boolean creative, Pigments.Faces faces) {
        this.faces = faces;
        blocks = Pigments.suggestions(start, stock, Pigments.paletteShape(start), creative, Pigments.Group.ALL, faces)
                .stream().map(id -> new Block(id, primary(id).tone(faces, id))).toList();
        select(start);
    }

    // A saved rotation may share its sprite with another orientation. Rebuild once so
    // SwatchFace can prefer that exact ID, even when the material shape did not change.
    boolean canSelect(String id) {
        return base.equals(id) || blocks.stream().anyMatch(b -> b.id.equals(id));
    }
    boolean empty() { return blocks.isEmpty(); }
    String block(int index) {
        return current().id(index);
    }
    // Reuse the same map as the player moves between swatches in this material group.
    private BrushAtlas atlas() {
        if (atlas == null) {
            atlas = new BrushAtlas(blocks, faces::components);
            // Each shade column starts in row zero, even when that row is scrolled away.
            columns = new BrushLayout.AtlasColumns(i -> atlas.rows() > 0 && atlas.tile(i) != null);
            updateSelection();
        }
        return atlas;
    }

    BrushLayout.AtlasColumns columns() {
        atlas();
        return columns;
    }

    int rows() { return atlas().rows(); }
    Block atlas(int index) { return atlas().tile(index); }
    int group(String id) { return atlas().group(id); }
    int highlighted() {
        atlas();
        return active;
    }

    int selectedSlot() {
        atlas();
        return selectedSlot;
    }

    List<String> members(int index) {
        return atlas().members(index).stream().map(Block::id).toList();
    }

    private BrushColor primary(String id) {
        return faces.visibleAverage(id) ? BrushColor.AVERAGE : BrushColor.MAIN;
    }

    BrushColumn column() {
        atlas();
        return column;
    }

    BrushColumn.Cluster current() { return column().cluster(active); }

    Tone tone(int index) {
        var cell = current().cells()[index];
        return cell == null ? null : cell.tone();
    }

    int group(String id, BrushColor role) {
        if (role == primary(id)) return group(id);
        if (role == BrushColor.AVERAGE || faces.components(id).isEmpty()) return -1;
        Tone target = role.tone(faces, id);
        int index = atlas().closest(target);
        return atlas.members(index).stream().anyMatch(b -> b.id.equals(id) && b.tone.equals(target))
                ? index : -1;
    }

    BrushColor colorFor(String id, int index) {
        if (index == group(id)) return primary(id);
        return group(id, BrushColor.MAIN) == index ? BrushColor.MAIN : BrushColor.ACCENT;
    }

    void select(String id) { select(id, primary(id)); }

    void select(String id, BrushColor match) {
        // Old palettes keep their accent for generation. Browse their primary group.
        if (match == BrushColor.ACCENT) match = primary(id);
        if (id.equals(base) && match == color) return;
        base = id;
        color = match;
        if (atlas != null) updateSelection();
    }

    private void updateSelection() {
        int group = group(base, color);
        if (group < 0) group = atlas.group(base);
        if (column == null || group < 0 || group % BrushAtlas.COLUMNS != active % BrushAtlas.COLUMNS)
            column = new BrushColumn(group, atlas.rows(), this::arrangeGroup);
        active = group;
        var grid = column.cluster(group).cells();
        selectedSlot = -1;
        for (int i = 0; i < grid.length; i++) {
            if (grid[i] != null && grid[i].id.equals(base)) {
                selectedSlot = i;
                break;
            }
        }
    }

    private Block[] arrangeGroup(int group) {
        var grid = new Block[CAPACITY];
        if (group < 0) {
            // Keep a saved, out-of-stock target visible until an available group is chosen.
            grid[CENTER] = new Block(base, color.tone(faces, base));
            return grid;
        }
        var tile = atlas.tile(group);
        if (tile == null) return null;
        var visible = atlas.members(group).stream()
                .filter(b -> colorFor(b.id, group) != BrushColor.ACCENT).toList();
        BrushGrid.arrange(grid, visible, tile.tone());
        return grid;
    }

    List<String> choices() {
        return blocks.stream().map(Block::id).toList();
    }
}
