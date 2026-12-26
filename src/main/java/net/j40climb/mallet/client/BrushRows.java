package net.j40climb.mallet.client;

import java.util.ArrayList;
import java.util.List;
import net.j40climb.mallet.brush.BrushPreset;
import net.j40climb.mallet.brush.BrushSettings;
import net.j40climb.mallet.client.BrushHistory.Snapshot;

/** One selection owns a working draft and an ordered set of independent comparisons.
 * Reopening J keeps both. No terrain, revision tickets or server offers are cached here. */
final class BrushRows {
    private final List<Snapshot> locks = new ArrayList<>();
    private Snapshot working;
    private int selected = -1;

    int size() { return locks.size(); }
    int selected() { return selected; }
    boolean comparing() { return selected >= 0; }
    Snapshot get(int index) { return locks.get(index); }

    // Only restore editor metadata if the wheel or server has not changed the treatment.
    BrushPalette reopen(BrushDraft draft, String source, boolean inventory) {
        var shown = comparing() ? get(selected) : working;
        if (shown != null && shown.settings().equals(draft.settings())) return shown.palette().copy();
        var palette = new BrushPalette(draft, source);
        palette.steps = Math.max(BrushSettings.DEFAULT_MIX_SIZE, palette.colors.size());
        palette.inventory = inventory;
        remember(draft, palette);
        return palette;
    }

    BrushPalette load(BrushPreset preset, boolean inventory) {
        var palette = BrushPalette.restore(preset, inventory);
        selected = -1;
        working = new Snapshot(preset.settings(), palette.copy());
        return palette;
    }

    void remember(BrushDraft draft, BrushPalette palette) {
        selected = -1;
        working = new Snapshot(draft, palette);
    }

    boolean contains(BrushSettings settings, BrushPalette palette) {
        return locks.stream().anyMatch(row -> row.settings().equals(settings) && row.palette().sameControls(palette));
    }

    void lock(BrushDraft draft, BrushPalette palette) {
        if (comparing() || contains(draft.settings(), palette)) return;
        remember(draft, palette);
        locks.add(working);
    }

    Snapshot compare(int index) {
        selected = selected == index ? -1 : index;
        return (comparing() ? get(selected) : working).copy();
    }

    // Removing the active comparison keeps its visible result as the editable draft.
    void remove(int index) {
        var removed = locks.remove(index);
        if (index == selected) {
            working = removed;
            selected = -1;
        } else if (index < selected) selected--;
    }
}
