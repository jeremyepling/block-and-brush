package net.j40climb.mallet.client;

import java.util.List;
import static net.j40climb.mallet.client.MalletControls.Axis.*;
import net.j40climb.mallet.BrushPackets.Step;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MalletControlsTest {
    @Test
    void everyTapSelectsTheNextScrollAction() {
        for (String mode : List.of("wall","floor","roof","edit")) {
            assertEquals(HEIGHT, WIDTH.next(mode));
            assertEquals(MOVE, HEIGHT.next(mode));
            assertEquals(WIDTH, MOVE.next(mode));
        }
        assertEquals(WIDTH, HEIGHT.next("opening"));
        assertEquals("", MOVE.action("opening", false, false, false));
        for (String shape : List.of("single","break","edit","")) {
            for (var axis : MalletControls.Axis.values()) assertEquals("", axis.action(shape,false,false,false));
        }
    }

    @Test
    void retargetingKeepsTheCurrentAxisBeforeTheFirstReply() {
        assertEquals("width", WIDTH.action(null,false,false,false));
        assertEquals("height", HEIGHT.action(null,false,false,false));
        assertEquals("forward", MOVE.action(null,false,false,false));
        assertEquals("preset", WIDTH.action(null,false,true,false));
        assertEquals("rise", HEIGHT.action(null,false,false,true));
    }

    @Test
    void moveUsesFacingForPlacementAndEditWithExtraEditDirections() {
        for (String shape : List.of("wall", "floor", "roof")) {
            assertEquals("forward", MOVE.action(shape,false,false,false));
            assertEquals("forward", MOVE.action(shape,true,false,false));
            assertEquals("right", MOVE.action(shape,true,true,false));
            assertEquals("up", MOVE.action(shape,true,false,true));
            assertEquals("forward", MOVE.action(shape,false,true,true));
            assertEquals("preset", HEIGHT.action(shape,false,true,false));
            assertEquals(shape.equals("roof") ? "rise" : "height", HEIGHT.action(shape,false,false,true));
        }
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
