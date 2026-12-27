package net.j40climb.mallet.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.function.IntFunction;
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
    // Preserve measured wall colors until the player edits the palette.
    PaletteBuilder.Scheme scheme = PaletteBuilder.Scheme.BLEND;
    PaletteBuilder.Style style = PaletteBuilder.Style.DEFAULT;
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
        style = PaletteBuilder.Style.initial(draft.pattern);
        sync(draft);
    }

    BrushPalette copy() {
        var result = new BrushPalette(start);
        result.pick = pick;
        result.steps = steps;
        result.seed = seed;
        result.scheme = scheme;
        result.style = style;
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
        // Only explicitly chosen duplicates can carry multiple pins.
        locked.entrySet().removeIf(pin -> pin.getKey() >= next.size()
                || !pin.getValue().equals(next.get(pin.getKey())));
        colors = List.copyOf(next);
    }

    // A pin takes precedence until it is removed, even across changes of style.
    String anchor(boolean first) {
        return first ? locked.getOrDefault(0, start) : locked.get(steps - 1);
    }

    BrushColor.Pick pick() {
        return locked.containsValue(pick.face()) ? pick : pick.forEndpoints(anchor(true), anchor(false));
    }

    void startWith(String id, BrushColor color) {
        start = id;
        locked.remove(0);
        pick = new BrushColor.Pick(id, color);
    }

    void toggle(int index) {
        if (locked.remove(index) == null) locked.put(index, colors.get(index));
    }

    boolean changesSlot(int index, String id, BrushColor color) {
        return !id.equals(locked.get(index)) || index == 0 && pick().forFace(id) != color;
    }

    /** The upper row edits stops and regenerates every automatic slot at the displayed size. */
    int setStop(BrushDraft draft, int index, String id, BrushColor color,
                 Set<String> available, boolean creative, Pigments.Faces faces) {
        if (index < 0 || index > colors.size() || index >= BrushSettings.MAX_MIX) return index;
        int size = Math.max(colors.size(), index + 1);
        if (size > colors.size()) steps = size;
        locked.put(index, id);
        if (index == 0 || locked.size() == 1) start = id;
        pick = new BrushColor.Pick(id, color);
        int earlier = (int) locked.keySet().stream().filter(slot -> slot < index).count();
        regenerateStops(draft, size, available, creative, faces);
        return locked.keySet().stream().sorted().skip(earlier).findFirst().orElseThrow();
    }

    void clearStop(BrushDraft draft, int index, Set<String> available, boolean creative, Pigments.Faces faces) {
        locked.remove(index);
        // With no remaining reference, keep the displayed colors until the next choice or shuffle.
        if (!locked.isEmpty() && (!inventory || !available.isEmpty()))
            regenerateStops(draft, colors.size(), available, creative, faces);
    }

    private void regenerateStops(BrushDraft draft, int size, Set<String> available, boolean creative, Pigments.Faces faces) {
        var generator = PaletteBuilder.anchored(size, locked, available, creative, pick().matching(faces), style);
        choose(draft, seed, generator.apply(seed));
    }

    // The hue browser targets exactly one slot. Reusing a block here must
    // leave every other slot and its pin in place, even when colors repeat.
    void paintSlot(BrushDraft draft, int index, String id, BrushColor color) {
        var next = new ArrayList<>(colors);
        if (index == colors.size()) {
            if (index >= BrushSettings.MAX_MIX) return;
            next.add(id);
            steps = next.size();
        } else next.set(index, id);
        locked.put(index, id);
        if (index == 0) {
            start = id;
            pick = new BrushColor.Pick(id, color);
        }
        choose(draft, seed, next);
    }

    // Adding an A extends the strip without rerolling its existing blocks.
    void appendAutomatic(BrushDraft draft, Set<String> available, boolean creative, Pigments.Faces faces) {
        if (colors.size() >= BrushSettings.MAX_MIX || inventory && available.isEmpty()) return;
        String base = locked.isEmpty() ? start : locked.get(java.util.Collections.max(locked.keySet()));
        var occupied = new HashMap<Integer, String>();
        for (int i = 0; i < colors.size(); i++) occupied.put(i, colors.get(i));
        var measured = pick().matching(faces);
        if (style.directional()) {
            var row = PaletteBuilder.anchored(colors.size() + 1, occupied, available, creative, measured, style).apply(seed);
            if (row.size() > colors.size()) {
                steps = row.size();
                choose(draft, seed, row);
            }
            return;
        }
        var pool = PaletteBuilder.blend(base, occupied, available, creative, measured, style);
        var next = new ArrayList<>(colors);
        String companion = pool.nextCompanion(seed);
        if (colors.stream().anyMatch(id -> measured.textureKey(id).equals(measured.textureKey(companion)))) return;
        next.add(companion);
        steps = next.size();
        choose(draft, seed, next);
    }

    void removeSlot(BrushDraft draft, int index) {
        if (colors.size() <= 1) return;
        var next = new ArrayList<>(colors);
        String removed = next.remove(index);
        // Shift by position, even when adjacent swatches use the same block.
        locked.remove(index);
        for (int i = index + 1; i < colors.size(); i++) {
            String pin = locked.remove(i);
            if (pin != null) locked.put(i - 1, pin);
        }
        if (removed.equals(start) && !next.contains(start)) {
            start = next.getFirst();
            pick = BrushColor.Pick.AUTO;
        }
        steps = Math.max(2, next.size());
        choose(draft, seed, next);
    }

    BrushPreset.Controls controls() {
        int pins = 0;
        for (int slot : locked.keySet()) pins |= 1 << slot;
        // A pinned first slot can temporarily hide the original base's chosen accent.
        return new BrushPreset.Controls(start, pick, steps, seed, scheme, pins, style);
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
        result.style = controls.style();
        for (int i = 0; i < result.colors.size(); i++) {
            if (controls.pinned(i)) result.toggle(i);
        }
        return result;
    }

    boolean sameControls(BrushPalette other) {
        return start.equals(other.start) && pick.equals(other.pick)
                && locked.equals(other.locked) && steps == other.steps && seed == other.seed
                && scheme == other.scheme && style == other.style;
    }

    // A locked row or a loaded palette can be outside the current filters. Derive
    // alternatives from the closest eligible face without changing the original row.
    boolean prepareMatches(Set<String> available, boolean creative, Pigments.Faces faces) {
        var match = pick().matching(faces);
        if (inventory && available.isEmpty()) return false;
        String base = anchor(true);
        boolean included = eligible(base, creative, faces);
        if (!locked.isEmpty() || included) {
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

    // Retry a short automatic strip at the requested size when a wider style is chosen.
    // Explicitly shortened palettes, individual paint choices and pins keep their shape.
    // With no pins, use the starting color without turning it into a permanent pin.
    void cycleStyle(BrushDraft draft, Set<String> available, boolean creative, Pigments.Faces faces) {
        style = style.next(draft.pattern);
        adapt(draft, available, creative, faces);
    }

    void adapt(BrushDraft draft, Set<String> available, boolean creative, Pigments.Faces faces) {
        int count = colors.size();
        if (locked.size() == 1 && steps >= BrushSettings.DEFAULT_MIX_SIZE && !draft.mode.equals("paint"))
            count = Math.max(count, steps);
        if (count <= locked.size() || count == 1) return;
        var stops = locked.isEmpty() ? Map.of(0, start) : locked;
        var roll = PaletteBuilder.anchored(count, stops, available, creative, pick().matching(faces), style);
        choose(draft, seed, roll.apply(seed));
    }

    // Change only the material generator. Keep the placement seed and explicit pins.
    boolean shuffle(BrushDraft draft, Set<String> available, boolean creative, Pigments.Faces source) {
        if (inventory && available.isEmpty()) return false;
        var faces = pick().matching(source);
        if (colors.size() == 1) {
            if (locked.containsKey(0)) return false;
            String base = colors.getFirst();
            // A single paint color has no companions to match.
            if (!draft.mode.equals("paint") && style != PaletteBuilder.Style.NATURAL) {
                var pool = PaletteBuilder.blend(base, Map.of(), available, creative, faces, PaletteBuilder.Style.SUBTLE);
                String next = pool.nextCompanion(seed + 1);
                if (next.equals(base)) return false;
                startWith(next, BrushColor.MAIN);
                choose(draft, seed + 1, List.of(next));
                return true;
            }
            var neighbors = PaletteBuilder.neighbors(base, available, creative, faces).stream()
                    .filter(id -> !colors.contains(id)).toList();
            var pool = PaletteBuilder.neighborhood(base, neighbors, faces, 6);
            if (pool.isEmpty()) return false;
            String next = pool.get(Math.floorMod(seed, pool.size()));
            startWith(next, BrushColor.MAIN);
            choose(draft, seed + 1, List.of(next));
            return true;
        }
        if (!BrushLayout.canShuffleColors(this)) return false;
        var roll = generator(colors.size(), available, creative, faces);
        var current = Set.copyOf(colors);
        List<String> reordered = null;
        int fallbackSeed = 0;
        for (int i = 1; i <= 16; i++) {
            int attempt = seed + i;
            var next = roll.apply(attempt);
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

    private IntFunction<List<String>> generator(int count, Set<String> available, boolean creative, Pigments.Faces faces) {
        if (!locked.isEmpty() || style.directional())
            return PaletteBuilder.anchored(count, locked.isEmpty() ? Map.of(0, start) : locked, available, creative, faces, style);
        var blend = PaletteBuilder.blend(start, locked, available, creative, faces, style);
        return attempt -> blend.roll(count, attempt);
    }

    void choose(BrushDraft draft, int nextSeed, List<String> next) {
        if (scheme == PaletteBuilder.Scheme.SAMPLED) scheme = PaletteBuilder.Scheme.BLEND;
        seed = nextSeed;
        if (locked.entrySet().stream().anyMatch(pin -> pin.getKey() >= next.size()
                || !pin.getValue().equals(next.get(pin.getKey())))) {
            // The generator compacts missing slots and never draws a pinned item.
            // Remap pins by occurrence so two explicit identical pins survive.
            var pins = new java.util.TreeMap<>(locked);
            locked.clear();
            int index = 0;
            for (String id : pins.values()) {
                while (index < next.size() && !id.equals(next.get(index))) index++;
                if (index < next.size()) locked.put(index++, id);
            }
        }
        adopt(next);
        draft.colors(colors);
    }

    void generate(BrushDraft draft, Set<String> available, boolean creative, Pigments.Faces faces) {
        var roll = generator(steps, available, creative, pick().matching(faces));
        choose(draft, seed, roll.apply(seed));
    }
}
