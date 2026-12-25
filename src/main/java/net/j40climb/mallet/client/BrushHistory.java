package net.j40climb.mallet.client;

import java.util.ArrayDeque;
import net.j40climb.mallet.brush.BrushSettings;

/** Previous restores an editor preview. It never owns a server revision or a world edit. */
final class BrushHistory {
    private static final int LIMIT = 64;
    private final ArrayDeque<Snapshot> previews = new ArrayDeque<>();

    private Snapshot opening;
    private boolean justReset;

    record Snapshot(BrushSettings settings, BrushPalette palette) {}

    void begin(BrushDraft draft, BrushPalette palette) {
        previews.clear();
        justReset = false;
        opening = new Snapshot(draft.settings(), palette.copy());
    }

    Snapshot reset(BrushDraft draft, BrushPalette palette) {
        remember(draft, palette);
        justReset = true;
        return new Snapshot(opening.settings(), opening.palette().copy());
    }

    void remember(BrushDraft draft, BrushPalette palette) {
        justReset = false;
        if (previews.size() == LIMIT) previews.removeFirst();
        previews.addLast(new Snapshot(draft.settings(), palette.copy()));
    }

    // Previous keeps the explicit preview, but its alternatives must fit the current wall and stock.
    void invalidateSuggestions() {
        if (opening != null) opening.palette().choices = null;
        for (var snapshot : previews) snapshot.palette().choices = null;
    }

    boolean hasPrevious() {
        return !previews.isEmpty();
    }

    boolean canReset() {
        return hasPrevious() && !justReset;
    }

    boolean canRestore(BrushRows rows, boolean reset) {
        if (reset ? !canReset() : !hasPrevious()) return false;
        var target = reset ? opening : previews.getLast();
        return !rows.full() || rows.reserved(target.palette.colors);
    }

    Snapshot previous() {
        justReset = false;
        return previews.removeLast();
    }
}
