package net.j40climb.mallet;

import java.util.ArrayList;
import java.util.List;
import net.j40climb.mallet.edit.ChiselSettings;
import net.j40climb.mallet.edit.ChiselSettings.Mode;
import net.j40climb.mallet.edit.Plan.Point;

/** Only an acknowledged quote can change the pins or commit. A refresh may still be in flight. */
final class ChiselDraft<T> extends PreviewOffer<T> {
    static boolean fixed(Mode mode, List<?> pins) {
        return !pins.isEmpty() && mode.fixedVolume();
    }

    /** Paths include a live endpoint. Pinned volumes stay put while the cursor moves. */
    static List<Point> controls(Mode mode, List<Point> pins, Point cursor) {
        if (mode == Mode.TRAIL && cursor == null) return pins;
        if (pins.isEmpty()) return List.of(cursor);
        if (fixed(mode,pins) || pins.getLast().equals(cursor)) return pins;
        if (pins.size() >= ChiselSettings.MAX_POINTS)
            throw new IllegalStateException("Finish on the last point");
        var path = new ArrayList<>(pins);
        path.add(cursor);
        return path;
    }
}
