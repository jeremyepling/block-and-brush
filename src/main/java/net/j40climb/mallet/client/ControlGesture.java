package net.j40climb.mallet.client;

/** Adapted from Hammer under the workspace's MIT license. Times are monotonic milliseconds. */
final class ControlGesture {
    static final int DOUBLE_TAP_MS = 250;
    static final int HOLD_MS = 300;

    enum Action { NONE, CYCLE, SINGLE, MENU }

    private long pressedAt;
    private long tapDeadline;
    private boolean pressed;
    private boolean pendingTap;
    private boolean secondTap;
    private boolean opened;

    Action press(long now) {
        if (pressed) return Action.NONE;
        boolean expired = pendingTap && now > tapDeadline;
        secondTap = pendingTap && !expired;
        pendingTap = false;
        pressed = true;
        opened = false;
        pressedAt = now;
        return expired ? Action.CYCLE : Action.NONE;
    }

    Action advance(long now) {
        if (pressed && !opened && now - pressedAt >= HOLD_MS) {
            opened = true;
            return Action.MENU;
        }
        if (pendingTap && now > tapDeadline) {
            pendingTap = false;
            return Action.CYCLE;
        }
        return Action.NONE;
    }

    Action release(long now) {
        if (!pressed) return Action.NONE;
        pressed = false;
        // A hold that ends before the first tick past the threshold has no visible wheel.
        if (opened || now - pressedAt >= HOLD_MS) return Action.NONE;
        if (secondTap) return Action.SINGLE;
        pendingTap = true;
        tapDeadline = now + DOUBLE_TAP_MS;
        return Action.NONE;
    }

    void reset() {
        pressed = false;
        pendingTap = false;
    }
}
