package net.j40climb.mallet.client;

import java.util.ArrayDeque;
import net.j40climb.mallet.brush.BrushSettings;

/** Previous restores an editor preview. It never owns a server revision or a world edit. */
final class BrushHistory {
    private static final int LIMIT = 64;
    private final ArrayDeque<Snapshot> previews = new ArrayDeque<>();

    record Snapshot(BrushSettings settings, BrushPalette palette) {}

    void remember(BrushDraft draft, BrushPalette palette) {
        if (previews.size() == LIMIT) previews.removeFirst();
        previews.addLast(new Snapshot(draft.settings(), palette.copy()));
    }

    boolean hasPrevious() {
        return !previews.isEmpty();
    }

    Snapshot previous() {
        return previews.removeLast();
    }

    void clear() {
        previews.clear();
    }
}
