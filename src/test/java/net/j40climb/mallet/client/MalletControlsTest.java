package net.j40climb.mallet.client;

import java.util.List;
import net.j40climb.mallet.BrushPackets.Step;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MalletControlsTest {
    @Test
    void adjustableModesUseOneAxisPerGesture() {
        for (String shape : List.of("wall", "roof", "opening", "floor")) {
            assertEquals("width", MalletControls.axis(shape, false, false, false, false));
            assertEquals("height", MalletControls.axis(shape, false, true, false, false));
            assertEquals("preset", MalletControls.axis(shape, false, false, true, false));
            assertEquals("roof".equals(shape) ? "rise" : "width", MalletControls.axis(shape, false, false, false, true));
        }
        for (String shape : List.of("single", "break", "edit", "")) {
            assertEquals("", MalletControls.axis(shape, false, false, false, false));
            assertEquals("", MalletControls.axis(shape, true, true, true, true));
        }
    }

    @Test
    void retargetingKeepsControlOfTheWheelBeforeTheFirstReply() {
        assertEquals("width", MalletControls.axis(null, false, false, false, false));
        assertEquals("height", MalletControls.axis(null, false, true, false, false));
        assertEquals("preset", MalletControls.axis(null, false, false, true, false));
        assertEquals("rise", MalletControls.axis(null, false, false, false, true));
        assertEquals("right", MalletControls.axis(null, true, false, false, false));
    }

    @Test
    void movingReplacesResizeAndPresetGestures() {
        assertEquals("right", MalletControls.axis("wall", true, false, false, false));
        assertEquals("up", MalletControls.axis("wall", true, true, false, false));
        assertEquals("forward", MalletControls.axis("roof", true, false, true, false));
    }

    @Test
    void temporaryModifiersOverrideTheSelectedAxis() {
        assertEquals("preset", MalletControls.axis("wall", false, true, true, false));
        assertEquals("rise", MalletControls.axis("roof", false, true, false, true));
        assertEquals("height", MalletControls.axis("roof", false, true, false, false));
        assertEquals("forward", MalletControls.axis("floor", true, true, true, false));
        assertEquals("up", MalletControls.axis("floor", true, true, false, false));
    }

    @Test
    void fractionalDeltasCannotLeakAcrossDirectionsAxesOrTargets() {
        var control = new MalletControls();
        assertEquals(0, control.steps("width", .75));
        assertEquals(0, control.steps("height", .75));
        assertEquals(1, control.steps("height", .5));
        assertEquals(-1, control.steps("height", -1.5));
        control.reset();
        assertEquals(0, control.steps("height", -.75));
        assertEquals(123, control.steps("preset", 123));
        assertEquals(-123, control.steps("up", -123));
    }

    @Test
    void hoverAndStaleRepliesCannotSwallowRapidWheelSteps() {
        var controls = new MalletControls();
        assertTrue(controls.begin(1).isEmpty());
        for (int i = 0; i < 8; i++) controls.enqueue("width", -1);
        controls.enqueue("width", 1);
        controls.enqueue("preset", -2);
        controls.enqueue("height", 1);
        assertThrows(IllegalStateException.class, () -> controls.begin(2));
        assertTrue(controls.complete(1, true));
        assertTrue(controls.adjusting());
        var batch = controls.begin(2);
        assertEquals(11, batch.size());
        for (int i = 0; i < 8; i++) assertEquals(new Step("width", -1), batch.get(i));
        assertEquals(List.of(new Step("width", 1), new Step("preset", -2), new Step("height", 1)),
                batch.subList(8, 11));
        controls.enqueue("right", 2);
        assertFalse(controls.complete(1, true));
        assertTrue(controls.pending());
        assertTrue(controls.complete(2, true));
        assertEquals(List.of(new Step("right", 2)), controls.begin(3));
        assertTrue(controls.complete(3, true));
        assertFalse(controls.adjusting());
    }

    @Test
    void rejectedBatchesRetryInOrderAndRetargetCancelsOnlyTheOldAim() {
        var controls = new MalletControls();
        for (int i = 0; i < 40; i++) controls.enqueue("preset", i % 2 == 0 ? 1 : -1);
        var first = controls.begin(1);
        assertEquals(32, first.size());
        assertTrue(controls.complete(1, false));
        assertEquals(first, controls.begin(2));
        assertTrue(controls.complete(2, true));
        assertEquals(8, controls.begin(3).size());
        controls.clear();
        controls.enqueue("up", 1);
        assertEquals(List.of(new Step("up", 1)), controls.begin(4));
        assertFalse(controls.complete(3, true));
        assertTrue(controls.complete(4, true));
        assertFalse(controls.adjusting());
    }
}
