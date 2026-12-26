package net.j40climb.mallet.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.j40climb.mallet.brush.BrushSettings;
import net.j40climb.mallet.brush.PaletteBuilder;
import net.j40climb.mallet.brush.Pigments;

/** Builder controls live only for this editor. Only a generated mix reaches the brush. */
final class BrushPalette {
    String start, end;
    private BrushColor.Pick pick = BrushColor.Pick.AUTO;
    BrushRows rows = new BrushRows();
    int steps = BrushSettings.DEFAULT_MIX_SIZE, seed, range = 1, shift = 1;
    PaletteBuilder.Style style = PaletteBuilder.Style.TONAL;
    PaletteBuilder.Curve curve = PaletteBuilder.Curve.SMOOTH;
    PaletteBuilder.Scheme scheme = PaletteBuilder.Scheme.GRADIENT;
    final Map<Integer, String> locked = new HashMap<>();
    List<String> colors = List.of();
    boolean inventory;
    BrushChoices choices;
    int selected;
    int generation;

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
        result.rows = rows;
        result.end = end;
        result.pick = pick;
        result.steps = steps;
        result.seed = seed;
        result.scheme = scheme;
        result.style = style;
        result.curve = curve;
        result.range = range;
        result.shift = shift;
        result.locked.putAll(locked);
        result.colors = colors;
        result.inventory = inventory;
        result.choices = choices;
        result.selected = selected;
        result.generation = generation;
        return result;
    }

    /** Adopt a preview without generating anything. All editor indices use the displayed order. */
    void sync(BrushDraft draft) {
        var displayed = draft.settings().paletteStrip();
        if (displayed.equals(colors)) return;
        choices = null;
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
        return first ? locked.getOrDefault(0, start) : locked.getOrDefault(steps - 1, end);
    }

    BrushColor.Pick pick() {
        return pick.forEndpoints(anchor(true), anchor(false));
    }

    void startWith(String id, BrushColor color) {
        anchor(true, id);
        pick = new BrushColor.Pick(id, color);
    }

    void editEndpoints(String first, String last) {
        start = first;
        end = last;
        pick = pick();
    }

    void anchor(boolean first, String id) {
        if (first) start = id;
        else end = id;
        // Choosing an endpoint explicitly replaces a lock in that slot.
        locked.remove(first ? 0 : steps - 1);
        pick = pick();
    }

    boolean canResize(int delta) {
        int next = Math.clamp(steps + (long) delta, 2, BrushSettings.MAX_MIX);
        return steps != next && locked.keySet().stream().noneMatch(i -> i >= next
                || i == next - 1 && end != null && !end.equals(locked.get(i)));
    }

    void resize(int delta) {
        if (canResize(delta)) steps = Math.clamp(steps + (long) delta, 2, BrushSettings.MAX_MIX);
    }

    void toggle(int index) {
        choices = null;
        if (locked.remove(index) == null) locked.put(index, colors.get(index));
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
        choices = null;
        colors = List.copyOf(draft.mix);
        steps = Math.max(2, colors.size());
        locked.clear();
        for (int i = 0; i < pins.size(); i++) if (pins.get(i) != null) locked.put(i, pins.get(i));
        editEndpoints(colors.getFirst(), end != null && colors.size() > 1 ? colors.getLast() : null);
    }

    // A free gradient may show its base at the dark end. Remember it when the row is locked.
    record Suggestion(int seed, List<String> colors, String base, String end, BrushColor.Pick pick) {
        Suggestion(int seed, List<String> colors, String base, String end) {
            this(seed, colors, base, end, BrushColor.Pick.AUTO);
        }

        Suggestion(int seed, List<String> colors) {
            this(seed, colors, colors.isEmpty() ? null : colors.getFirst(), null);
        }
    }

    Suggestion current() {
        return new Suggestion(seed, colors, anchor(true), end, pick());
    }

    void pattern(BrushDraft draft, BrushPattern goal) {
        // A sampled gradient may have a different display order than the stored sample.
        if (!draft.ordered) draft.colors(colors);
        draft.mode = goal.mode;
        // Solid is the Paint mode. Its stored pattern field still needs a valid texture ID.
        draft.pattern = goal == BrushPattern.SOLID ? "patches" : goal.pattern;
        scheme = end == null ? goal.scheme() : PaletteBuilder.Scheme.GRADIENT;
        generation++;
        choices = null;
    }

    // A locked row or a loaded palette can be outside the current filters. Derive
    // alternatives from the closest eligible face without changing the original row.
    boolean prepareMatches(Set<String> available, boolean creative, Pigments.Faces faces) {
        var match = pick().matching(faces);
        locked.values().removeIf(id -> !eligible(id, creative, faces));
        if (end != null && !eligible(end, creative, faces)) end = null;
        if (eligible(start, creative, faces)) {
            // Inventory-only can become empty after filtering, even though the raw
            // stock map still has items. Do not collapse a preview to a repeated base.
            return !inventory || available.contains(Pigments.swatch(start)) && faces.supported(Pigments.swatch(start))
                    || !PaletteBuilder.neighbors(start, available, creative, match).isEmpty();
        }
        var options = PaletteBuilder.neighbors(start, available, creative, match);
        if (options.isEmpty()) return false;
        startWith(options.getFirst(), BrushColor.MAIN);
        return true;
    }

    static boolean eligible(String id, boolean creative, Pigments.Faces faces) {
        return Pigments.suggestible(id, creative) && faces.included(id);
    }

    void invalidateIfFiltered(int row, boolean creative, Pigments.Faces faces) {
        if (choices != null && row >= 0 && row != selected && !rows.locked(row)
                && choices.rows().get(row).colors().stream().anyMatch(id -> !eligible(id, creative, faces)))
            choices = null;
    }

    void rows(BrushPattern pattern, Set<String> available, boolean creative, Pigments.Faces faces, boolean shuffle) {
        if (choices != null && !shuffle) return;
        if (shuffle) generation++;
        choices = BrushChoices.build(this, pattern, available, creative, faces, shuffle ? choices : null);
        selected = rows.active(selected, colors);
    }

    boolean canShuffleRows() {
        for (int i = 0; i < choices.rows().size(); i++)
            if (i != selected && !rows.locked(i) && !choices.rows().get(i).colors().isEmpty()) return true;
        return false;
    }

    void select(BrushDraft draft, int index) {
        selected = index;
        var choice = choices.rows().get(index);
        choose(draft, choice);
        restoreGenerator(choice, draft);
    }

    void attachRows(BrushRows selection, BrushDraft draft, boolean opening) {
        rows = selection;
        if (opening) steps = rows.openingSize(colors);
        var previous = rows.matching(colors);
        if (previous == null && opening) previous = rows.lastChoice(colors);
        if (previous != null) restoreGenerator(previous, draft);
    }

    private void restoreGenerator(Suggestion choice, BrushDraft draft) {
        steps = Math.max(steps, colors.size());
        seed = choice.seed();
        start = choice.base();
        pick = choice.pick();
        end = choice.end();
        // A selected face parked at the last slot of a free palette is a pin.
        // Turning it into an explicit endpoint would silently switch Blend to Gradient.
        if (end == null && !pick.face().equals(start) && pick.face().equals(colors.getLast())) {
            // A locked strip can be shorter than the current palette size.
            steps = colors.size();
            locked.put(steps - 1, pick.face());
        }
        scheme = end == null ? BrushPattern.of(draft).scheme() : PaletteBuilder.Scheme.GRADIENT;
    }

    Suggestion roll(int nextSeed, Set<String> available, boolean creative, Pigments.Faces faces, String target) {
        var next = PaletteBuilder.generate(anchor(true), target, steps, nextSeed, locked,
                available, creative, range, shift, faces, scheme, style, curve);
        // Free ramps read light to dark. A manually chosen end or pin defines its own order.
        if (scheme == PaletteBuilder.Scheme.GRADIENT && end == null && locked.isEmpty()) {
            next = next.stream().sorted(Comparator.comparingDouble(
                    (String id) -> PaletteBuilder.lightness(id, faces)).reversed()).toList();
        }
        return new Suggestion(nextSeed, next, anchor(true), end, pick());
    }

    void choose(BrushDraft draft, Suggestion suggestion) {
        seed = suggestion.seed();
        adopt(suggestion.colors());
        draft.colors(colors);
    }

    void generate(BrushDraft draft, Set<String> available, boolean creative, Pigments.Faces faces) {
        choices = null;
        choose(draft, roll(seed, available, creative, pick().matching(faces), anchor(false)));
    }
}
