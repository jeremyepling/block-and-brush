package net.j40climb.mallet.client;

import java.util.*;
import net.j40climb.mallet.brush.BrushColor;
import net.j40climb.mallet.brush.Pigments;
import net.j40climb.mallet.brush.Pigments.Tone;

/** One visible block face per choice. The map stays fixed as the neighborhood recenters. */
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
    private final int[] accentSlot = new int[CAPACITY];
    private int accentCount;
    private String base;
    private BrushAtlas atlas;
    private int active = -1;
    private BrushColor color;

    BrushColors(String start, Set<String> stock, boolean creative, Pigments.Faces faces) {
        this.faces = faces;
        blocks = Pigments.suggestions(start, stock, Pigments.paletteShape(start), creative, Pigments.Group.ALL, faces)
                .stream().map(id -> new Block(id, primary(id).tone(faces, id))).toList();
        center(start);
    }

    // A saved rotation may share its sprite with another orientation. Rebuild once so
    // SwatchFace can prefer that exact ID, even when the material shape did not change.
    boolean canCenter(String id) {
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
            arrange(color.tone(faces, base));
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

    void center(String id) { center(id, primary(id)); }

    void center(String id, BrushColor match) {
        if (id.equals(base) && match == color) return;
        base = id;
        color = match;
        Tone target = color.tone(faces, id);
        if (atlas != null) arrange(target);
    }

    // Main matches expand from CENTER. Accent-only matches use spare logical slots
    // in reverse order so all members stay addressable, even in a full group.
    boolean accent(int slot) { return accentSlot[slot] >= 0; }
    int accentCount() { return accentCount; }
    int accentIndex(int slot) { return accentSlot[slot]; }

    private void arrange(Tone target) {
        Arrays.fill(grid, null);
        grid[CENTER] = new Block(base, target);
        int index = group(base, color);
        if (index < 0) index = atlas.group(base);
        active = index;
        var nearest = atlas.members(index).stream().filter(b -> !b.id.equals(base))
                .sorted(Comparator.comparingDouble(b -> b.distance(target))).toList();
        Arrays.fill(accentSlot, -1);
        accentCount = 0;
        int main = 0;
        for (Block block : nearest) {
            if (colorFor(block.id, index) == BrushColor.ACCENT) {
                int slot = SLOTS.get(SLOTS.size() - 1 - accentCount);
                grid[slot] = block;
                accentSlot[slot] = accentCount++;
            } else {
                grid[SLOTS.get(main++)] = block;
            }
        }
    }
}
