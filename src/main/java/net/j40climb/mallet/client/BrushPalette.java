package net.j40climb.mallet.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.j40climb.mallet.brush.BrushColor;
import net.j40climb.mallet.brush.BrushPreset;
import net.j40climb.mallet.brush.BrushSettings;
import net.j40climb.mallet.brush.PaletteBuilder;
import net.j40climb.mallet.brush.Pigments;

/** Mutable editor state shared by the working draft, history, and palette snapshots. */
final class BrushPalette {
    String start;
    private BrushColor.Pick pick = BrushColor.Pick.AUTO;
    int steps = BrushSettings.DEFAULT_MIX_SIZE, seed;
    PaletteBuilder.Scheme scheme = PaletteBuilder.Scheme.GRADIENT;
    final Map<Integer, String> locked = new HashMap<>();
    List<String> colors = List.of();
    boolean inventory;

    BrushPalette(String start) {
        this.start = start;
    }

    BrushPalette(BrushDraft draft) {
        this(draft, draft.mix.getFirst());
    }

    BrushPalette(BrushDraft draft, String source) {
        this(draft.ordered ? draft.mix.getFirst() : source);
        var pattern = BrushPattern.of(draft);
        scheme = pattern.scheme();
        sync(draft);
    }

    BrushPalette copy() {
        var result = new BrushPalette(start);
        result.pick = pick;
        result.steps = steps;
        result.seed = seed;
        result.scheme = scheme;
        result.locked.putAll(locked);
        result.colors = colors;
        result.inventory = inventory;
        return result;
    }

    /** Adopt a preview without generating anything. All editor indices use the displayed order. */
    void sync(BrushDraft draft) {
        var displayed = draft.settings().paletteStrip();
        if (displayed.equals(colors)) return;
        adopt(displayed);
        if (colors.size() > 1) steps = colors.size();
    }

    private void adopt(List<String> next) {
        // A pin identifies one material in one slot, including when sparse stock repeats it.
        locked.entrySet().removeIf(pin -> pin.getKey() >= next.size()
                || !pin.getValue().equals(next.get(pin.getKey())));
        colors = List.copyOf(next);
    }

    // A pin takes precedence until it is removed, even across changes of style.
    String anchor(boolean first) {
        return first ? locked.getOrDefault(0, start) : locked.get(steps - 1);
    }

    BrushColor.Pick pick() {
        return pick.forEndpoints(anchor(true), anchor(false));
    }

    void startWith(String id, BrushColor color) {
        start = id;
        locked.remove(0);
        pick = new BrushColor.Pick(id, color);
    }

    boolean canResize(int delta) {
        int next = Math.clamp(steps + (long) delta, 2, BrushSettings.MAX_MIX);
        return steps != next && locked.keySet().stream().noneMatch(i -> i >= next);
    }

    void resize(int delta) {
        if (canResize(delta)) steps = Math.clamp(steps + (long) delta, 2, BrushSettings.MAX_MIX);
    }

    void toggle(int index) {
        if (locked.remove(index) == null) locked.put(index, colors.get(index));
    }

    boolean changesSlot(int index, String id, BrushColor color) {
        return !id.equals(locked.get(index)) || index == 0 && pick().forFace(id) != color;
    }

    // The hue browser targets exactly one slot. Reusing a block here must
    // leave every other slot and its pin in place, even when colors repeat.
    void paintSlot(BrushDraft draft, int index, String id, BrushColor color) {
        var next = new ArrayList<>(colors);
        next.set(index, id);
        locked.put(index, id);
        if (index == 0) {
            start = id;
            pick = new BrushColor.Pick(id, color);
        }
        choose(draft, seed, next);
    }

    void replace(BrushDraft draft, int index, String id) {
        if (index == colors.size() && (colors.contains(id) || index == BrushSettings.MAX_MIX)) return;
        var pins = pinSlots();
        int existing = colors.indexOf(id);
        if (index == colors.size()) pins.add(null);
        else if (existing >= 0) Collections.swap(pins, existing, index);
        pins.set(index, id);
        draft.colors(colors);
        draft.choose(index, id);
        finishEdit(draft, pins);
    }

    void move(BrushDraft draft, int from, int to) {
        if (from == to) return;
        var pins = pinSlots();
        pins.add(to, pins.remove(from));
        draft.colors(colors);
        draft.mix.add(to, draft.mix.remove(from));
        finishEdit(draft, pins);
    }

    void remove(BrushDraft draft, int index) {
        if (colors.size() == 1) return;
        var pins = pinSlots();
        pins.remove(index);
        draft.colors(colors);
        draft.remove(index);
        finishEdit(draft, pins);
    }

    // Sparse inventories can repeat a material. A pin belongs to one particular occurrence.
    private List<String> pinSlots() {
        var pins = new ArrayList<String>(Collections.nCopies(colors.size(), null));
        locked.forEach(pins::set);
        return pins;
    }

    private void finishEdit(BrushDraft draft, List<String> pins) {
        colors = List.copyOf(draft.mix);
        steps = Math.max(2, colors.size());
        locked.clear();
        for (int i = 0; i < pins.size(); i++) if (pins.get(i) != null) locked.put(i, pins.get(i));
        start = colors.getFirst();
        pick = pick();
    }

    BrushPreset.Controls controls() {
        int pins = 0;
        for (int slot : locked.keySet()) pins |= 1 << slot;
        // A pinned first slot can temporarily hide the original base's chosen accent.
        return new BrushPreset.Controls(start, pick, steps, seed, scheme, pins);
    }

    static BrushPalette restore(BrushPreset preset, boolean inventory) {
        var result = new BrushPalette(new BrushDraft(preset.settings()));
        result.inventory = inventory;
        var controls = preset.controls();
        if (controls == null) return result;
        result.start = controls.start();
        result.pick = controls.pick();
        result.steps = controls.steps();
        result.seed = controls.seed();
        result.scheme = controls.scheme();
        for (int i = 0; i < result.colors.size(); i++) {
            if (controls.pinned(i)) result.toggle(i);
        }
        return result;
    }

    boolean sameControls(BrushPalette other) {
        return start.equals(other.start) && pick.equals(other.pick)
                && locked.equals(other.locked) && steps == other.steps && seed == other.seed
                && scheme == other.scheme;
    }

    void pattern(BrushDraft draft, BrushPattern goal) {
        // A sampled gradient may have a different display order than the stored sample.
        if (!draft.ordered) draft.colors(colors);
        draft.mode = goal.mode;
        // Solid is the Paint mode. Its stored pattern field still needs a valid texture ID.
        draft.pattern = goal == BrushPattern.SOLID ? "patches" : goal.pattern;
        scheme = goal.scheme();
    }

    String base(BrushDraft draft) {
        return BrushPattern.of(draft) == BrushPattern.SOLID ? colors.getFirst() : anchor(true);
    }

    boolean prepareFilter(BrushDraft draft, Set<String> available, boolean creative, Pigments.Faces faces) {
        if (BrushPattern.of(draft) == BrushPattern.SOLID) {
            // A free gradient can sort the original base to the end. Only the
            // first swatch is painted by Solid, so filter that material alone.
            String visible = colors.getFirst();
            if (locked.containsKey(0) || eligible(visible, creative, faces)) return false;
            if (!visible.equals(start)) startWith(visible, BrushColor.MAIN);
        }
        return prepareMatches(available, creative, faces);
    }

    // A locked row or a loaded palette can be outside the current filters. Derive
    // alternatives from the closest eligible face without changing the original row.
    boolean prepareMatches(Set<String> available, boolean creative, Pigments.Faces faces) {
        var match = pick().matching(faces);
        if (inventory && available.isEmpty()) return false;
        String base = anchor(true);
        boolean included = eligible(base, creative, faces);
        if (locked.containsKey(0) || included) {
            // Inventory-only can become empty after filtering, even though the raw
            // stock map still has items. Do not collapse a preview to a repeated base.
            return !inventory || included && available.contains(Pigments.swatch(base)) && faces.supported(Pigments.swatch(base))
                    || !PaletteBuilder.neighbors(base, available, creative, match).isEmpty();
        }
        var options = PaletteBuilder.neighbors(start, available, creative, match);
        if (options.isEmpty()) return false;
        startWith(options.getFirst(), BrushColor.MAIN);
        return true;
    }

    static boolean eligible(String id, boolean creative, Pigments.Faces faces) {
        return Pigments.suggestible(id, creative) && faces.included(id);
    }

    // Change only the material generator. Keep the placement seed and explicit pins.
    boolean shuffle(BrushDraft draft, Set<String> available, boolean creative, Pigments.Faces source) {
        if (inventory && available.isEmpty()) return false;
        var faces = pick().matching(source);
        var goal = BrushPattern.of(draft);
        if (goal == BrushPattern.SOLID) {
            if (locked.containsKey(0)) return false;
            String base = colors.getFirst();
            var neighbors = PaletteBuilder.neighbors(base, available, creative, faces).stream()
                    .filter(id -> !colors.contains(id)).toList();
            var pool = PaletteBuilder.neighborhood(base, neighbors, faces, 6);
            if (pool.isEmpty()) return false;
            String next = pool.get(Math.floorMod(seed, pool.size()));
            solid(draft, next, seed + 1);
            return true;
        }
        if (!BrushLayout.canShuffleColors(this)) return false;
        boolean blend = scheme == PaletteBuilder.Scheme.BLEND;
        var matches = blend ? PaletteBuilder.blend(anchor(true), locked, available, creative, faces) : null;
        var current = Set.copyOf(colors);
        List<String> reordered = null;
        int fallbackSeed = 0;
        for (int i = 1; i <= 16; i++) {
            int attempt = seed + i;
            String target = anchor(false);
            if (!blend && target == null && goal.mode.equals("weather")) {
                boolean moss = goal == BrushPattern.GROUND && (attempt & 1) == 1;
                target = PaletteBuilder.weatherEnd(anchor(true), available, creative, faces, moss, attempt);
                if (moss && target == null) continue;
            }
            var next = blend ? matches.roll(steps, attempt) : roll(attempt, available, creative, faces, target);
            if (next.size() < 2 || next.equals(colors)) continue;
            if (!Set.copyOf(next).equals(current)) {
                choose(draft, attempt, next);
                return true;
            }
            if (reordered == null) {
                reordered = next;
                fallbackSeed = attempt;
            }
        }
        if (reordered == null) return false;
        choose(draft, fallbackSeed, reordered);
        return true;
    }

    // Solid paints only the first slot. The other swatches and pins are still
    // needed when switching back to a multi-color pattern.
    void solid(BrushDraft draft, String first, int nextSeed) {
        if (!first.equals(anchor(true))) startWith(first, BrushColor.MAIN);
        var strip = new ArrayList<>(colors);
        strip.set(0, first);
        choose(draft, nextSeed, strip);
    }

    private List<String> roll(int nextSeed, Set<String> available, boolean creative, Pigments.Faces faces, String target) {
        var next = PaletteBuilder.generate(anchor(true), target, steps, nextSeed, locked,
                available, creative, 1, 1, faces, scheme);
        // Free ramps read light to dark. Pinned slots define their own order.
        if (scheme == PaletteBuilder.Scheme.GRADIENT && locked.isEmpty()) {
            next = next.stream().sorted(Comparator.comparingDouble(
                    (String id) -> PaletteBuilder.lightness(id, faces)).reversed()).toList();
        }
        return next;
    }

    void choose(BrushDraft draft, int nextSeed, List<String> next) {
        seed = nextSeed;
        adopt(next);
        draft.colors(colors);
    }

    void generate(BrushDraft draft, Set<String> available, boolean creative, Pigments.Faces faces) {
        choose(draft, seed, roll(seed, available, creative, pick().matching(faces), anchor(false)));
    }
}
