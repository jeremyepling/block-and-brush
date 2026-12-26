package net.j40climb.mallet.client;

import java.util.ArrayDeque;
import net.j40climb.mallet.brush.BrushSettings;

/** Previous restores an editor preview. It never owns a server revision or a world edit. */
final class BrushHistory {
    private static final int LIMIT = 64;
    private final ArrayDeque<Snapshot> previews = new ArrayDeque<>();

    private Snapshot opening;
    private boolean justReset;

    record Snapshot(BrushSettings settings, BrushPalette palette) {
        Snapshot(BrushDraft draft, BrushPalette palette) {
            this(draft.settings(), palette.copy());
        }

        Snapshot copy() { return new Snapshot(settings, palette.copy()); }
    }

    void begin(BrushDraft draft, BrushPalette palette) {
        previews.clear();
        justReset = false;
        opening = new Snapshot(draft, palette);
    }

    Snapshot reset(BrushDraft draft, BrushPalette palette) {
        remember(draft, palette);
        justReset = true;
        return opening.copy();
    }

    void remember(BrushDraft draft, BrushPalette palette) {
        justReset = false;
        if (previews.size() == LIMIT) previews.removeFirst();
        previews.addLast(new Snapshot(draft, palette));
    }

    boolean hasPrevious() {
        return !previews.isEmpty();
    }

    boolean canReset() {
        return hasPrevious() && !justReset;
    }

    Snapshot previous() {
        justReset = false;
        return previews.removeLast();
    }
}
