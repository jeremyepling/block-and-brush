package net.j40climb.mallet.client;

import java.util.List;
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
    void movingReplacesResizeAndPresetGestures() {
        assertEquals("right", MalletControls.axis("wall", true, false, false, false));
        assertEquals("up", MalletControls.axis("wall", true, true, false, false));
        assertEquals("forward", MalletControls.axis("roof", true, false, true, false));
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
        assertEquals(8, control.steps("preset", 123));
        assertEquals(-8, control.steps("up", -123));
    }
}
