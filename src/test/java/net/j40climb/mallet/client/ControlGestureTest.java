package net.j40climb.mallet.client;

import static net.j40climb.mallet.client.ControlGesture.Action.*;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ControlGestureTest {
    private final ControlGesture gesture = new ControlGesture();

    @Test
    void shortTapCyclesOnceOnlyAfterTheDoubleTapWindow() {
        assertEquals(NONE, gesture.press(0));
        assertEquals(NONE, gesture.release(30));
        assertEquals(NONE, gesture.advance(280));
        assertEquals(CYCLE, gesture.advance(281));
        assertEquals(NONE, gesture.advance(600));
    }

    @Test
    void secondPressAtTheDeadlineSelectsSingleWithoutCycling() {
        gesture.press(0);
        gesture.release(30);
        assertEquals(NONE, gesture.press(280));
        assertEquals(NONE, gesture.advance(350));
        assertEquals(SINGLE, gesture.release(360));
        assertEquals(NONE, gesture.advance(900));
    }

    @Test
    void expiredTapAndNewPressAreIndependentEvenBetweenTicks() {
        gesture.press(0);
        gesture.release(10);
        assertEquals(CYCLE, gesture.press(261));
        assertEquals(NONE, gesture.release(270));
        assertEquals(CYCLE, gesture.advance(521));
    }

    @Test
    void holdOpensOnceAndReleaseDoesNotCommit() {
        gesture.press(0);
        assertEquals(NONE, gesture.advance(299));
        assertEquals(MENU, gesture.advance(300));
        assertEquals(NONE, gesture.press(380));
        assertEquals(NONE, gesture.advance(420));
        assertEquals(NONE, gesture.release(470));
        assertEquals(NONE, gesture.advance(920));
    }

    @Test
    void lateTickAfterSecondHoldReleaseCannotChooseSingle() {
        gesture.press(0);
        gesture.release(20);
        gesture.press(110);
        assertEquals(NONE, gesture.release(422));
        assertEquals(NONE, gesture.advance(900));
    }

    @Test
    void changingToolCancelsPendingTapsAndHolds() {
        gesture.press(0);
        gesture.release(40);
        gesture.reset();
        assertEquals(NONE, gesture.advance(350));
        gesture.press(400);
        gesture.reset();
        assertEquals(NONE, gesture.advance(700));
        assertEquals(NONE, gesture.release(720));
    }
}
