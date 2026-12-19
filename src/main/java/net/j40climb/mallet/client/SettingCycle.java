package net.j40climb.mallet.client;

import java.util.List;

/** Cycle only the settings currently shown by the HUD, in display order. */
final class SettingCycle {
    private SettingCycle() {}

    static <T> T next(List<T> visible, T current) {
        return visible.get((visible.indexOf(current) + 1) % visible.size());
    }
}
