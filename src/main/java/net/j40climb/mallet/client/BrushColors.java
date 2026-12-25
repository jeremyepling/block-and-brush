package net.j40climb.mallet.client;

import java.util.*;
import net.j40climb.mallet.brush.Pigments;
import net.j40climb.mallet.brush.Pigments.Tone;

/** One visible block face per choice. The map stays fixed as the neighborhood recenters. */
final class BrushColors {
    static final int SIDE = 9, CENTER = SIDE * SIDE / 2, SHADES = 7;

    // Reserve two short rows on the rim for one face from each of six other groups.
    private static final List<Integer> EDGE = List.of(3, 4, 5, 75, 76, 77);
    static final int CAPACITY = SIDE * SIDE - EDGE.size();
    private static final List<Integer> SLOTS = java.util.stream.IntStream.range(0, SIDE * SIDE)
            .filter(i -> i != CENTER && !EDGE.contains(i)).boxed()
            .sorted(Comparator.comparingInt(BrushColors::radiusSquared)).toList();

    private static int radiusSquared(int i) {
        int x = i % SIDE - SIDE / 2, y = i / SIDE - SIDE / 2;
        return x * x + y * y;
    }

    record Block(String id, Tone tone) {
        double distance(Tone target) {
            return squared(tone.l() - target.l()) + squared(tone.a() - target.a()) + squared(tone.b() - target.b());
        }
        private static double squared(double v) { return v * v; }
    }

    private final List<Block> blocks;
    private final Pigments.Faces faces;
    private final String[] shades = new String[SHADES];
    private final String[] grid = new String[SIDE * SIDE];
    private String base;
    private BrushAtlas atlas;
    private int active = -1;
    private BrushColor color;

    BrushColors(String start, Set<String> stock, boolean creative, Pigments.Faces faces) {
        this.faces = faces;
        blocks = Pigments.suggestions(start, stock, Pigments.paletteShape(start), creative, Pigments.Group.ALL, faces)
                .stream().map(id -> new Block(id, faces.tone(id))).toList();
        center(start);
    }

    String shade(int index) { return shades[index]; }
    // A saved rotation may share its sprite with another orientation. Rebuild once so
    // SwatchFace can prefer that exact ID, even when the material shape did not change.
    boolean canCenter(String id) {
        return base.equals(id) || blocks.stream().anyMatch(b -> b.id.equals(id));
    }
    boolean empty() { return blocks.isEmpty(); }
    String block(int index) {
        atlas();
        return grid[index];
    }
    boolean nearby(int index) { return EDGE.contains(index) && block(index) != null; }

    // The home page needs only the shade strip. Build the map once when the browser opens.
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

    BrushColor colorFor(String id, int index) {
        if (index == group(id)) return BrushColor.AVERAGE;
        var pair = faces.components(id);
        if (pair.isEmpty()) return BrushColor.AVERAGE;
        return atlas.closest(pair.getFirst()) == index ? BrushColor.MAIN : BrushColor.ACCENT;
    }

    void center(String id) { center(id, BrushColor.AVERAGE); }

    void center(String id, BrushColor match) {
        if (id.equals(base) && match == color) return;
        base = id;
        color = match;
        Tone target = color.tone(faces, id);
        Arrays.fill(shades, null);
        shades[SHADES / 2] = id;
        for (int sign : new int[]{-1, 1}) {
            double last = target.l();
            for (int i = 1; i <= SHADES / 2; i++) {
                // Use visibly separated steps. Leave the extremes empty at black or white.
                Tone aim = new Tone(0, target.l() + sign * i * .115, target.a(), target.b());
                Block best = null;
                for (Block candidate : blocks) {
                    if (sign * (candidate.tone.l() - last) < .055) continue;
                    if (best == null || candidate.distance(aim) < best.distance(aim)) best = candidate;
                }
                if (best == null) break;
                shades[SHADES / 2 + sign * i] = best.id;
                last = best.tone.l();
            }
        }
        if (atlas != null) arrange(target);
    }

    private void arrange(Tone target) {
        Arrays.fill(grid, null);
        grid[CENTER] = base;
        int index = atlas.group(base);
        if (color != BrushColor.AVERAGE && !faces.components(base).isEmpty()) {
            int match = atlas.closest(target);
            if (atlas.members(match).stream().anyMatch(b -> b.id.equals(base))) index = match;
        }
        active = index;
        var nearest = atlas.members(index).stream().filter(b -> !b.id.equals(base))
                .sorted(Comparator.comparingDouble(b -> b.distance(target))).toList();
        for (int i = 0; i < nearest.size(); i++) grid[SLOTS.get(i)] = nearest.get(i).id();

        var nearby = new ArrayList<>(atlas.nearby(index, target, EDGE.size()));
        nearby.sort(Comparator.comparingDouble((Block b) -> b.tone.l()).reversed());
        for (int i = 0; i < nearby.size(); i++) grid[EDGE.get(i)] = nearby.get(i).id();
    }
}
