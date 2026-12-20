package net.j40climb.mallet.client;

import net.j40climb.mallet.internal.toolkit.radial.RadialWheel;

/** A visible tile beside the wheel with room to overshoot it on a fast diagonal flick. */
record HistoryTarget(RadialWheel wheel, boolean undo) {
    private static final int GAP = 5;

    int size() {
        return wheel.outer() >= 120 ? 56 : 48;
    }

    int centerX() {
        return wheel.cx() - wheel.outer() - 8 - size() / 2;
    }

    int centerY() {
        int offset = size() / 2 + GAP;
        return wheel.cy() + (undo ? -offset : offset);
    }

    boolean contains(int x, int y) {
        int left = wheel.cx() - x;
        int offset = undo ? wheel.cy() - y : y - wheel.cy();
        // Leave a neutral strip between actions and a small buffer outside the mode ring.
        return x >= 0 && y >= 0 && offset >= GAP && offset <= left
                && Math.hypot(left, offset) >= wheel.outer() + GAP;
    }
}
