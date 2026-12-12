package net.j40climb.toolkit.input;

import java.util.function.Consumer;

/**
 * Recognizes a tap, two taps or a hold on one binding. Supply monotonic milliseconds.
 * A second press up to and including the double-tap deadline claims the first tap.
 * A hold fires once, while the key is still down. Releasing a hold never fires a tap.
 */
public final class TapHoldGesture {
    public enum Action { TAP, DOUBLE_TAP, HOLD }

    private enum State { IDLE, PRESSED, WAITING, SECOND_PRESS, HELD }

    private static final int DOUBLE_TAP_MS = 250;
    private static final int HOLD_MS = 300;

    private State state = State.IDLE;
    private long since;

    public boolean isDown() {
        return state == State.PRESSED || state == State.SECOND_PRESS || state == State.HELD;
    }

    /** Cancel pending input when the binding's context changes. */
    public void reset() {
        state = State.IDLE;
    }

    /**
     * Sample the binding on each tick or physical edge. Drain its queued presses before calling.
     * While down, the physical edge accounts for the press and repeats are ignored. While up,
     * each queued press represents a complete click that fell between samples.
     */
    public void update(boolean down, int clicks, long now, Consumer<Action> dispatch) {
        if (state == State.WAITING && now - since > DOUBLE_TAP_MS) {
            state = State.IDLE;
            dispatch.accept(Action.TAP);
        }
        if (down) {
            if (!isDown()) press(now);
            if (state != State.HELD && now - since >= HOLD_MS) {
                state = State.HELD;
                dispatch.accept(Action.HOLD);
            }
        } else {
            if (isDown()) release(now, dispatch);
            for (int i = 0; i < clicks; i++) {
                press(now);
                release(now, dispatch);
            }
        }
    }

    private void press(long now) {
        state = state == State.WAITING ? State.SECOND_PRESS : State.PRESSED;
        since = now;
    }

    private void release(long now, Consumer<Action> dispatch) {
        // A hold can end before the first tick past its threshold.
        if (state == State.HELD || now - since >= HOLD_MS) {
            state = State.IDLE;
        } else if (state == State.SECOND_PRESS) {
            state = State.IDLE;
            dispatch.accept(Action.DOUBLE_TAP);
        } else {
            state = State.WAITING;
            since = now;
        }
    }
}
