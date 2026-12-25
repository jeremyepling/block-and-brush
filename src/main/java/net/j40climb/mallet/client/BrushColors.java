package net.j40climb.mallet.client;

import java.util.*;
import net.j40climb.mallet.brush.Pigments;
import net.j40climb.mallet.brush.Pigments.Tone;

/** One visible block face per choice. Use HSL for the controls and OKLab for matching. */
final class BrushColors {
    static final int SIDE = 9, CENTER = SIDE * SIDE / 2, SHADES = 7;

    record Hsl(double hue, double saturation, double lightness) {
        static Hsl from(int rgb) {
            double r = (rgb >> 16 & 255) / 255., g = (rgb >> 8 & 255) / 255., b = (rgb & 255) / 255.;
            double high = Math.max(r, Math.max(g, b)), low = Math.min(r, Math.min(g, b));
            double span = high - low, light = (high + low) / 2;
            if (span == 0) return new Hsl(0, 0, light);
            double h = high == r ? (g - b) / span : high == g ? 2 + (b - r) / span : 4 + (r - g) / span;
            return new Hsl((h + 6) % 6 / 6, span / (1 - Math.abs(2 * light - 1)), light);
        }

        int rgb() {
            return channel(0) << 16 | channel(8) << 8 | channel(4);
        }

        private int channel(int offset) {
            double k = (offset + hue * 12) % 12;
            double amount = saturation * Math.min(lightness, 1 - lightness);
            double wave = Math.clamp(Math.min(k - 3, 9 - k), -1, 1);
            return (int) Math.round((lightness - amount * wave) * 255);
        }
    }

    private record Block(String id, Tone tone) {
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

    BrushColors(String start, Set<String> stock, boolean creative, Pigments.Faces faces) {
        this.faces = faces;
        blocks = Pigments.suggestions(start, stock, Pigments.shape(start), creative, Pigments.Group.ALL, faces)
                .stream().map(id -> new Block(id, faces.tone(id))).toList();
        center(start);
    }

    String shade(int index) { return shades[index]; }
    String block(int index) { return grid[index]; }
    boolean empty() { return blocks.isEmpty(); }

    String nearest(Hsl color) {
        Tone target = Tone.of(color.rgb());
        return blocks.stream().min(Comparator.comparingDouble(b -> b.distance(target))).map(Block::id).orElse(base);
    }

    void center(String id) {
        if (id.equals(base)) return;
        base = id;
        Tone target = faces.tone(id);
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
        Arrays.fill(grid, null);
        grid[CENTER] = id;
        // The nearest eight surround the base. Order each successive ring light to dark.
        var nearest = blocks.stream().filter(b -> !b.id.equals(id))
                .sorted(Comparator.comparingDouble(b -> b.distance(target))).limit(grid.length - 1).toList();
        for (int radius = 1, first = 0; radius <= SIDE / 2 && first < nearest.size(); radius++) {
            int end = Math.min(first + radius * 8, nearest.size());
            var ring = new ArrayList<>(nearest.subList(first, end));
            ring.sort(Comparator.comparingDouble((Block b) -> b.tone.l()).reversed());
            int index = 0;
            for (int dy = -radius; dy <= radius; dy++) for (int dx = -radius; dx <= radius; dx++) {
                if (Math.max(Math.abs(dx), Math.abs(dy)) != radius || index == ring.size()) continue;
                grid[CENTER + dy * SIDE + dx] = ring.get(index++).id;
            }
            first = end;
        }
    }
}
