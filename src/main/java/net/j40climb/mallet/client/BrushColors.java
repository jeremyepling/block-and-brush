package net.j40climb.mallet.client;

import java.util.*;
import net.j40climb.mallet.brush.BrushColor;
import net.j40climb.mallet.brush.Pigments;
import net.j40climb.mallet.brush.Pigments.Tone;

/** One visible block face per choice. Each group has a fixed layout independent of the selection. */
final class BrushColors {
    static final int SIDE = 9, CENTER = SIDE * SIDE / 2;

    static final int CAPACITY = SIDE * SIDE;
    private static final List<Integer> SLOTS = java.util.stream.IntStream.range(0, CAPACITY)
            .filter(i -> i != CENTER).boxed()
            .sorted(Comparator.comparingInt(BrushColors::radiusSquared)).toList();

    private static int radiusSquared(int i) {
        int x = i % SIDE - SIDE / 2, y = i / SIDE - SIDE / 2;
        return x * x + y * y;
    }

    record Block(String id, Tone tone) {
        double distance(Tone target) {
            return net.j40climb.mallet.brush.ColorMatch.squared(tone, target);
        }
    }

    private final List<Block> blocks;
    private final Pigments.Faces faces;
    private final Block[] grid = new Block[CAPACITY];
    private String base;
    private BrushAtlas atlas;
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
        atlas();
        return grid[index] == null ? null : grid[index].id();
    }
    // Reuse the same map as the player moves between swatches in this material group.
    private BrushAtlas atlas() {
        if (atlas == null) {
            atlas = new BrushAtlas(blocks, faces::components);
            updateSelection();
        }
        return atlas;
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

    Tone tone(int index) { return block(index) == null ? null : grid[index].tone(); }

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
        if (group < 0) {
            // Keep a saved, out-of-stock target visible until an available group is chosen.
            active = -1;
            Arrays.fill(grid, null);
            grid[CENTER] = new Block(base, color.tone(faces, base));
            selectedSlot = CENTER;
            return;
        }
        if (group != active) {
            active = group;
            arrangeGroup();
        }
        selectedSlot = -1;
        for (int i = 0; i < grid.length; i++) {
            if (grid[i] != null && grid[i].id.equals(base)) {
                selectedSlot = i;
                break;
            }
        }
    }

    private void arrangeGroup() {
        Arrays.fill(grid, null);
        Block tile = atlas.tile(active);
        grid[CENTER] = tile;
        // Anchor the grid to the group's representative, including when returning to this group.
        var nearest = atlas.members(active).stream()
                .filter(b -> !b.id.equals(tile.id) && colorFor(b.id, active) != BrushColor.ACCENT)
                .sorted(Comparator.comparingDouble((Block b) -> b.distance(tile.tone)).thenComparing(Block::id))
                .toList();
        for (int i = 0; i < nearest.size(); i++) grid[SLOTS.get(i)] = nearest.get(i);
    }
}
