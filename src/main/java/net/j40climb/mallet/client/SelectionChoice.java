package net.j40climb.mallet.client;

import net.j40climb.mallet.Tool;

/** An idle input preference, separate from a server selection and its one-shot offer. */
final class SelectionChoice {
    private String mode = "";
    private boolean alternate;
    private boolean air;

    String mode() { return mode; }
    boolean available() { return Tool.canSwitchSelection(mode); }
    boolean alternate() { return alternate; }
    boolean air() { return air; }
    boolean box() { return Tool.usesBox(mode,alternate); }

    void mode(String next) { mode(next, false); }

    void mode(String next, boolean lockedBrush) {
        if (!mode.equals(next)) {
            if (!lockedBrush || !Tool.BRUSH.modes.contains(mode) || !Tool.BRUSH.modes.contains(next))
                alternate = false;
            air = false;
            mode = next;
        }
    }

    boolean cycle() {
        if (!available()) return false;
        // Outline cycles Path -> Box -> Air. Other tools retain the two-way toggle.
        boolean wasBox = alternate;
        alternate = !alternate && !air;
        air = wasBox && mode.equals("line");
        return true;
    }

    String label() {
        if (air) return "selection_air";
        return box() ? "selection_box" : mode.equals("line") ? "selection_path" : "selection_surface";
    }
}
