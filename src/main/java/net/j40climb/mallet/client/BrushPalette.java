package net.j40climb.mallet.client;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.j40climb.mallet.brush.BrushSettings;
import net.j40climb.mallet.brush.PaletteBuilder;
import net.j40climb.mallet.brush.Pigments;

/** Builder controls live only for this editor. Only a generated mix reaches the brush. */
final class BrushPalette {
    String start, end;
    int steps = 7, seed, range = 1, shift = 1, texture = 1;
    PaletteBuilder.Style style = PaletteBuilder.Style.TEXTURED;
    final Map<Integer, String> locked = new HashMap<>();
    List<String> colors = List.of();
    boolean dirty = true;

    BrushPalette(String start) {
        this.start = start;
    }

    void anchor(boolean first, String id) {
        if (first) start = id;
        else end = id;
        // Choosing an endpoint explicitly replaces a lock in that slot.
        locked.remove(first ? 0 : steps - 1);
        dirty = true;
    }

    void resize(int delta) {
        int next = Math.clamp(steps + delta, 2, BrushSettings.MAX_MIX);
        if (steps == next) return;
        steps = next;
        locked.keySet().removeIf(i -> i >= steps || end != null && i == steps - 1);
        dirty = true;
    }

    void toggle(int index) {
        if (locked.remove(index) == null) locked.put(index, colors.get(index));
    }

    void generate(BrushDraft draft, Set<String> available, boolean creative, Pigments.Faces faces) {
        colors = PaletteBuilder.generate(start, end, steps, style, seed, locked, available, creative,
                range, shift, texture, faces);
        draft.mix.clear();
        draft.mix.addAll(colors);
        if (draft.mode.equals("depth")) {
            draft.depth = 0;
            draft.similar = false;
            java.util.Arrays.fill(draft.overrides, "");
        }
        draft.mode = "gradient";
        draft.pattern = "vertical";
        draft.weight = draft.baseWeight();
        draft.ordered = true;
        draft.reversed = PaletteBuilder.lightness(colors.getFirst(),faces) > PaletteBuilder.lightness(colors.getLast(),faces);
        dirty = false;
    }
}
