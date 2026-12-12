package net.j40climb.mallet.client;

import java.util.ArrayList;
import java.util.List;
import net.j40climb.mallet.internal.toolkit.input.TapHoldGesture;
import org.junit.jupiter.api.Test;

import static net.j40climb.mallet.internal.toolkit.input.TapHoldGesture.Action.*;
import static org.junit.jupiter.api.Assertions.*;

class ControlGestureTest {
    private final TapHoldGesture gesture = new TapHoldGesture();
    private final List<TapHoldGesture.Action> actions = new ArrayList<>();

    @Test
    void tickPollingRecognizesQueuedTapsWithNoDownSample() {
        gesture.update(false, 1, 0, actions::add);
        gesture.update(false, 0, 250, actions::add);
        assertTrue(actions.isEmpty());
        gesture.update(false, 0, 300, actions::add);
        gesture.update(false, 2, 350, actions::add);
        assertEquals(List.of(TAP, DOUBLE_TAP), actions);
    }

    @Test
    void switchingToolsCancelsPendingClicksAndHolds() {
        gesture.update(false, 1, 0, actions::add);
        gesture.reset();
        gesture.update(true, 1, 100, actions::add);
        assertTrue(gesture.isDown());
        gesture.reset();
        gesture.update(false, 0, 500, actions::add);
        assertTrue(actions.isEmpty());
        gesture.update(true, 1, 600, actions::add);
        gesture.update(true, 0, 900, actions::add);
        gesture.update(false, 0, 950, actions::add);
        gesture.update(false, 0, 1300, actions::add);
        assertEquals(List.of(HOLD), actions);
    }
}
