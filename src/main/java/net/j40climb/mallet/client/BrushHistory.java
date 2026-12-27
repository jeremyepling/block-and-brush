package net.j40climb.mallet.client;

import java.util.ArrayDeque;
import java.util.EnumMap;
import java.util.Objects;
import net.j40climb.mallet.brush.BrushPreset;
import net.j40climb.mallet.brush.BrushSettings;

/** Editor-local history. Only explicit icon switches restore a whole treatment. */
final class BrushHistory {
    private static final int LIMIT = 64;
    enum Section { PATTERN, PALETTE }
    private record Entry(BrushPreset before, long order, boolean switchPattern) {}

    private final EnumMap<BrushPattern, ArrayDeque<Entry>> palettes = new EnumMap<>(BrushPattern.class);
    private final ArrayDeque<Entry> patterns = new ArrayDeque<>();
    private BrushPreset opening;
    private long order;

    void begin(BrushPreset snapshot) {
        palettes.clear();
        patterns.clear();
        opening = snapshot;
    }

    boolean canReset(BrushPreset current) {
        return !opening.equals(current);
    }

    BrushPreset reset(BrushPreset current) {
        rememberChanges(current, opening);
        return opening;
    }

    // A Load or Reset can change both sections. Give them the same place in the timeline.
    void rememberChanges(BrushPreset current, BrushPreset next) {
        var entry = new Entry(current, ++order, false);
        if (!current.settings().paletteStrip().equals(next.settings().paletteStrip())
                || !Objects.equals(current.controls(), next.controls())) push(paletteStack(BrushDraft.icon(next)), entry);
        if (!samePattern(current.settings(), next.settings())) push(patterns, entry);
    }

    private static boolean samePattern(BrushSettings a, BrushSettings b) {
        // Normalize legacy ordering before comparing the placement controls.
        return a.withColors(b.mix()).equals(b.withColors(b.mix()));
    }

    private ArrayDeque<Entry> paletteStack(BrushPattern icon) {
        return palettes.computeIfAbsent(icon, ignored -> new ArrayDeque<>());
    }

    private ArrayDeque<Entry> stack(Section section, BrushPattern icon) {
        return section == Section.PATTERN ? patterns : paletteStack(icon);
    }

    void remember(Section section, BrushPreset current) {
        push(stack(section, BrushDraft.icon(current)), new Entry(current, ++order, false));
    }

    void switchPattern(BrushPreset current) {
        push(patterns, new Entry(current, ++order, true));
    }

    private static void push(ArrayDeque<Entry> history, Entry entry) {
        if (history.size() == LIMIT) history.removeFirst();
        history.addLast(entry);
    }

    boolean hasPrevious(Section section, BrushPattern icon) {
        return !stack(section, icon).isEmpty();
    }

    BrushPreset previous(Section section, BrushPreset current) {
        var icon = BrushDraft.icon(current);
        var entry = stack(section, icon).removeLast();
        var prior = entry.before;
        if (entry.switchPattern) return prior;

        if (section == Section.PATTERN && icon != BrushDraft.icon(prior)) {
            // The current swatches travel with a partial Undo. Move only the outstanding
            // palette edits since Load/Reset, leaving older per-icon history in place.
            var destination = paletteStack(BrushDraft.icon(prior));
            var changes = paletteStack(icon).iterator();
            while (changes.hasNext()) {
                var change = changes.next();
                if (change.order < entry.order) continue;
                push(destination, change);
                changes.remove();
            }
        }
        var placement = section == Section.PATTERN ? prior.settings() : current.settings();
        var colors = section == Section.PALETTE ? prior : current;
        var strip = colors.settings().paletteStrip();
        // Honor exact legacy presets when restoring both original components.
        var settings = placement.paletteStrip().equals(strip) ? placement
                : samePattern(placement, prior.settings()) && prior.settings().paletteStrip().equals(strip)
                ? prior.settings() : placement.withColors(strip);
        return new BrushPreset(settings, colors.controls());
    }
}
