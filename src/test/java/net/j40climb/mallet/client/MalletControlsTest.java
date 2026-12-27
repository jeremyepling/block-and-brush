package net.j40climb.mallet.client;

import java.util.List;
import net.j40climb.mallet.FaceMotion;
import net.j40climb.mallet.ExtrudeStop;
import net.j40climb.mallet.client.MalletControls.ExtrudeSetting;
import net.minecraft.world.phys.AABB;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos;
import static net.j40climb.mallet.client.MalletControls.Axis.*;
import net.j40climb.mallet.BrushPackets.Step;
import net.j40climb.mallet.client.MalletControls.RoofAxis;
import net.j40climb.mallet.edit.Roof;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MalletControlsTest {
    @Test void moveAndPasteCycleFromEveryFaceBeforeRotationAndFlip() {
        for (var face : Direction.values()) {
            var cycle = new MalletControls.MoveCycle(face);
            var axis = face;
            for (int i = 0; i < 3; i++) {
                assertEquals(axis.getAxis(), cycle.direction().getAxis());
                assertEquals("move" + axis.getAxis().name(), cycle.active().action);
                cycle.cycle();
                axis = FaceMotion.next(axis);
            }
            assertNull(cycle.direction());
            assertEquals("turn", cycle.active().action);
            cycle.cycle();
            assertNull(cycle.direction());
            assertEquals("flip", cycle.active().action);
            cycle.cycle();
            assertEquals(face.getAxis(), cycle.direction().getAxis());
        }
    }


    @Test void extrusionSettingsAlwaysMatchTheCurrentScrollCycle() {
        var controls = new MalletControls();
        for (var stop : ExtrudeStop.values()) {
            var cycle = new MalletControls.ExtrudeCycle(4);
            cycle.confirm(stop, 4);
            var expected = stop == ExtrudeStop.MANUAL
                    ? List.of(ExtrudeSetting.DISTANCE, ExtrudeSetting.ROWS, ExtrudeSetting.STOP, ExtrudeSetting.DIRECTION)
                    : List.of(ExtrudeSetting.ROWS, ExtrudeSetting.STOP, ExtrudeSetting.DIRECTION);
            assertEquals(expected, cycle.options());
            var first = ExtrudeSetting.STOP;
            for (int i = 0; i < expected.size(); i++) {
                assertSame(expected.get((expected.indexOf(first) + i) % expected.size()), cycle.active());
                cycle.cycle(controls);
            }
            assertSame(first, cycle.active());
            cycle.confirm(stop, 1);
            assertFalse(cycle.options().contains(ExtrudeSetting.ROWS));
            cycle.confirm(stop, 2);
            assertTrue(cycle.options().contains(ExtrudeSetting.ROWS));
        }
    }

    @Test void hiddenRowsOrDistanceFallBackToStopThenDirection() {
        var controls = new MalletControls();
        var cycle = new MalletControls.ExtrudeCycle(5);
        cycle.cycle(controls); // Direction
        cycle.cycle(controls);
        assertEquals(ExtrudeSetting.ROWS, cycle.active());
        cycle.confirm(ExtrudeStop.MANUAL, 1);
        assertEquals(ExtrudeSetting.STOP, cycle.active());
        cycle.cycle(controls);
        assertEquals(ExtrudeSetting.DIRECTION, cycle.active());
        cycle.cycle(controls);
        assertEquals(ExtrudeSetting.DISTANCE, cycle.active());
        cycle.confirm(ExtrudeStop.PLAYER, 5);
        assertEquals(ExtrudeSetting.STOP, cycle.active());
        cycle.cycle(controls);
        assertEquals(ExtrudeSetting.DIRECTION, cycle.active());
    }

    @Test void freshSelectionStartsAtObstacleWithStopActiveOnTheNewFace() {
        var controls = new MalletControls();
        var first = new MalletControls.ExtrudeCycle(4);
        first.scroll(controls, Direction.NORTH, 1, 1);
        assertEquals(ExtrudeStop.PLAYER, first.stop());
        controls.clear();
        var second = new MalletControls.ExtrudeCycle(1);
        assertSame(ExtrudeStop.OBSTACLE, second.stop());
        assertSame(ExtrudeSetting.STOP, second.active());
        assertFalse(second.options().contains(ExtrudeSetting.DISTANCE));
        assertEquals(Direction.DOWN, second.scroll(controls, Direction.DOWN, -1, 1));
        assertSame(ExtrudeStop.MANUAL, second.stop());
        assertEquals(List.of(new Step("stop", 1)), controls.begin(1));
    }

    @Test void onlyCrossingThePlayerPlaneInvalidatesAStationaryRay() {
        var bounds = new AABB(1.2, 60, -3.5, 1.8, 61.8, -2.9);
        var cycle = new MalletControls.ExtrudeCycle(3);
        cycle.confirm(ExtrudeStop.PLAYER, 3);
        assertFalse(cycle.planeChanged(Direction.EAST, bounds));
        assertFalse(cycle.planeChanged(Direction.EAST, bounds.move(.4, 2, 20)));
        assertTrue(cycle.planeChanged(Direction.EAST, bounds.move(.81, 0, 0)));
        assertFalse(cycle.planeChanged(Direction.EAST, bounds.move(.81, 0, 0)));
        cycle.confirm(ExtrudeStop.OBSTACLE, 3);
        assertFalse(cycle.planeChanged(Direction.EAST, bounds));
        assertFalse(cycle.planeChanged(Direction.EAST, bounds.move(5, 0, 0)));
    }

    @Test void fillRowBurstsStayOrderedAcrossAnAimChangeAndExpireWithSelection() {
        var controls = new MalletControls();
        controls.translate("rows", .75);
        controls.translate("rows", .25);
        assertEquals(List.of(new Step("rows", 1)), controls.begin(1));
        controls.retargetExtrude();
        controls.translate("rows", 2);
        controls.translate("rows", -1);
        controls.chooseFace(Direction.SOUTH);
        assertFalse(controls.complete(1, true));
        assertEquals(List.of(new Step("rows", 2), new Step("rows", -1), FaceMotion.choose(Direction.SOUTH)),
                controls.begin(2));
        controls.translate("rows", 1);
        controls.clear();
        assertFalse(controls.complete(2, true));
        assertTrue(controls.begin(3).isEmpty());
    }

    @Test void firstWheelTurnSurvivesAMissBeforeSelectionReply() {
        var controls = new MalletControls();
        controls.begin(1); // Acknowledging the first click is still in flight.
        controls.extrude(2);
        controls.retargetExtrude();
        controls.chooseFace(Direction.EAST);
        assertFalse(controls.complete(1,true));
        assertEquals(List.of(new Step("height",2),FaceMotion.choose(Direction.EAST)),controls.begin(2));
        controls.retargetExtrude(); // Aim returns to a live block before the adjustment arrives.
        assertFalse(controls.complete(2,true));
        assertTrue(controls.begin(3).isEmpty());
    }

    @Test void rapidStopAndDirectionChangesSendAbsoluteChoicesAndKeepSignedManualDistance() {
        var controls = new MalletControls();
        var cycle = new MalletControls.ExtrudeCycle(4);
        cycle.confirm(ExtrudeStop.MANUAL, 4);
        cycle.cycle(controls); // Direction
        cycle.cycle(controls); // Distance
        cycle.scroll(controls, Direction.UP, 2, -2);
        cycle.cycle(controls);
        assertSame(ExtrudeSetting.ROWS, cycle.active());
        cycle.cycle(controls);
        cycle.scroll(controls, Direction.UP, .75, -.75);
        assertSame(ExtrudeStop.MANUAL, cycle.stop());
        cycle.scroll(controls, Direction.UP, .25, -.25);
        assertSame(ExtrudeStop.OBSTACLE, cycle.stop());
        cycle.scroll(controls, Direction.UP, 1, -1);
        assertSame(ExtrudeStop.PLAYER, cycle.stop());
        cycle.cycle(controls);
        var face = cycle.scroll(controls, Direction.UP, 1, -1);
        assertEquals(Direction.DOWN, face);
        cycle.cycle(controls);
        assertEquals(ExtrudeSetting.ROWS, cycle.active());
        cycle.scroll(controls, face, 1, -1);
        cycle.cycle(controls);
        cycle.scroll(controls, face, 1, -1);
        assertEquals(ExtrudeStop.MANUAL, cycle.stop());
        assertEquals(List.of(new Step("height", -2), new Step("stop", 2), new Step("stop", 3),
                FaceMotion.choose(Direction.DOWN), new Step("rows", 1), new Step("stop", 1)), controls.begin(1));
    }

    @Test void moveAndExtrudeUseWorldUpAndThePlayersSideOfTheOriginalBox() {
        var pivot = MalletControls.Pivot.of(List.of(new BlockPos(-7,64,3),
                new BlockPos(-4,80,8),new BlockPos(-7,64,4)),BlockPos.ZERO);
        assertEquals(new MalletControls.Pivot(-5,6),pivot);
        for (double delta : List.of(-1.0, .25, 1.0)) {
            assertEquals(delta,pivot.scroll(Direction.UP,delta,-9,12));
            assertEquals(-delta,pivot.scroll(Direction.DOWN,delta,0,1));
            assertEquals(delta,pivot.scroll(Direction.EAST,delta,-9,12));
            assertEquals(-delta,pivot.scroll(Direction.EAST,delta,0,12));
            assertEquals(-delta,pivot.scroll(Direction.WEST,delta,-9,12));
            assertEquals(delta,pivot.scroll(Direction.SOUTH,delta,0,1));
            assertEquals(-delta,pivot.scroll(Direction.SOUTH,delta,0,12));
            assertEquals(delta,pivot.scroll(Direction.NORTH,delta,0,12));
            assertEquals(delta,pivot.scroll(Direction.EAST,delta,-5,6));
            assertEquals(delta,pivot.scroll(Direction.SOUTH,delta,-5,6));
        }
        assertEquals(new MalletControls.Pivot(.5,.5),MalletControls.Pivot.of(List.of(),BlockPos.ZERO));
    }

    @Test void pullingAnExposedFaceExtendsItAndPushingCarvesItOnAllSixSides() {
        var pivot = new MalletControls.Pivot(.5,.5);
        for (var face : Direction.values()) {
            var controls = new MalletControls();
            double x = .5+face.getStepX()*4, z = .5+face.getStepZ()*4;
            double outward = face == Direction.UP ? 1 : -1;
            controls.extrude(pivot.scroll(face,outward,x,z));
            var extended = new FaceMotion(face,0).adjust(controls.begin(1),64);
            assertEquals(new FaceMotion(face,1),extended);
            assertTrue(controls.complete(1,true));
            controls.extrude(pivot.scroll(face,-2*outward,x,z));
            assertEquals(new FaceMotion(face,-1),extended.adjust(controls.begin(2),64));
        }
    }

    @Test void cycleExtrusionKeepsSignedDistanceAndOrdersWheelStepsAcrossRetries() {
        for (var first : Direction.values()) {
            var second = FaceMotion.next(first);
            var third = FaceMotion.next(second);
            assertNotEquals(first.getAxis(),second.getAxis());
            assertNotEquals(first.getAxis(),third.getAxis());
            assertEquals(first.getAxis(),FaceMotion.next(third).getAxis());
            for (int distance : List.of(-3,0,4)) {
                var start = new FaceMotion(first,distance);
                var next = start.adjust(List.of(FaceMotion.choose(second)),64);
                assertEquals(new FaceMotion(second,distance),next);
                assertEquals(start,next.adjust(List.of(FaceMotion.choose(first)),64));
            }
        }
        var controls = new MalletControls();
        controls.extrude(.75);
        controls.chooseFace(Direction.WEST);
        controls.extrude(.25);
        controls.extrude(2);
        var batch = controls.begin(1);
        controls.complete(1,false);
        assertEquals(batch,controls.begin(2));
        assertEquals(new FaceMotion(Direction.WEST,5),new FaceMotion(Direction.UP,3).adjust(batch,64));
        assertThrows(IllegalArgumentException.class,() -> new FaceMotion(Direction.UP,3)
                .adjust(List.of(new Step("height",1),new Step("faceX",2)),64));
    }

    @Test void moveCombinesAxesWithoutReusingThePreviousSelection() {
        assertTrue(MalletControls.usesCorners("move"));
        assertFalse(MalletControls.canUse("move",false,1,4,1));
        assertTrue(new MalletControls.Anchor(1,"move","move",false).adjustable());
        var controls = new MalletControls();
        controls.translate("moveX",2);
        controls.translate("moveX",1);
        controls.translate("moveZ",-2);
        assertEquals(List.of(new Step("moveX",3),new Step("moveZ",-2)),controls.begin(1));
        controls.clear();
        assertTrue(controls.begin(2).isEmpty());
    }

    @Test void rapidExtrusionCombinesDetentsWithoutCancellingReversalsAtLimits() {
        var controls = new MalletControls();
        for (int i = 0; i < 96; i++) controls.extrude(1);
        for (int i = 0; i < 95; i++) controls.extrude(-1);
        assertEquals(List.of(new Step("height", 96), new Step("height", -95)), controls.begin(1));
        for (int i = 0; i < 65; i++) controls.extrude(-1);
        assertTrue(controls.complete(1, true));
        assertEquals(List.of(new Step("height", -65)), controls.begin(2));
        controls.retargetExtrude();
        controls.extrude(-1);
        assertFalse(controls.complete(2, false));
        assertEquals(List.of(new Step("height", -65), new Step("height", -1)), controls.begin(3));
        assertTrue(controls.complete(3, true));
        assertFalse(controls.adjusting());
    }

    @Test void fractionalExtrusionBurstsRespectWireBounds() {
        var controls = new MalletControls();
        for (int i = 0; i < 520; i++) controls.extrude(.25);
        assertEquals(List.of(new Step("height", 128), new Step("height", 2)), controls.begin(1));
    }

    @Test void hudShowsExactlyTheReachableSettingsInScrollCycleOrder() {
        for (var style : Roof.Style.values()) {
            var options = RoofAxis.options(style);
            assertEquals(style == Roof.Style.GABLE || style == Roof.Style.SHED ? 5 : 4, options.size());
            var active = RoofAxis.STYLE;
            for (var shown : options) {
                assertSame(active, shown);
                active = active.next(style);
            }
            assertSame(RoofAxis.STYLE, active);
        }
        assertEquals(List.of(WIDTH, HEIGHT, MOVE), MalletControls.Axis.options("floor"));
        assertEquals(List.of(WIDTH, HEIGHT, MOVE), MalletControls.Axis.options("edit"));
        assertEquals(List.of(WIDTH, HEIGHT), MalletControls.Axis.options("opening"));
    }

    @Test void breakCanFinishTheLiveBoxOrUseALockedCorner() {
        assertTrue(MalletControls.canUse("break",false,0,0,1));
        assertTrue(MalletControls.canUse("break",false,1,0,1));
        assertTrue(MalletControls.finishBreak("break",false,1));
        assertFalse(MalletControls.finishBreak("break",false,0));
        assertFalse(MalletControls.finishBreak("break",true,1));
        assertFalse(MalletControls.finishBreak("roof",false,1));
        assertFalse(MalletControls.canUse("roof",false,1,0,1));
        assertTrue(MalletControls.canUse("break",true,1,0,1));
    }

    @Test void circleMustPinItsCenter() {
        var center = new MalletControls.Anchor(1,"circle","circle",false);
        assertTrue(center.radiusOnly());
        assertTrue(center.adjustable());
        assertFalse(MalletControls.canUse("circle",false,0,0,1));
        assertTrue(MalletControls.canUse("circle",true,0,0,1));
    }

    @Test void roofNeedsLockedCornersAndEditKeepsItsSingleAnchor() {
        assertTrue(MalletControls.usesCorners("roof"));
        assertFalse(MalletControls.usesCorners("edit"));
        assertFalse(MalletControls.canUse("roof",false,0,0,1));
        assertFalse(MalletControls.canUse("roof",false,1,0,1));
        assertTrue(MalletControls.canUse("roof",true,1,0,1));
        assertTrue(MalletControls.canUse("edit",false,0,0,1));
        assertTrue(new MalletControls.Anchor(1,"edit","roof",true).roofControls());
        assertFalse(new MalletControls.Anchor(2,"edit","roof",false).roofControls());
    }

    @Test void roofAdjustmentsStartWithStyleAndSkipRotationWhenItDoesNotChangeTheRoof() {
        for (var style : Roof.Style.values()) {
            var axis = RoofAxis.STYLE;
            assertEquals("style",axis.action);
            axis = axis.next(style);
            assertEquals("rise",axis.action);
            axis = axis.next(style);
            assertEquals("overhang",axis.action);
            axis = axis.next(style);
            if (style == Roof.Style.GABLE || style == Roof.Style.SHED) {
                assertEquals("rotation",axis.action);
                axis = axis.next(style);
            }
            assertEquals("elevation",axis.action);
            assertEquals(RoofAxis.STYLE,axis.next(style));
        }
    }

    @Test
    void everyTapSelectsTheNextScrollAction() {
        for (String mode : List.of("wall","floor","roof","edit")) {
            assertEquals(HEIGHT, WIDTH.next(mode));
            assertEquals(MOVE, HEIGHT.next(mode));
            assertEquals(WIDTH, MOVE.next(mode));
        }
        assertEquals(WIDTH, HEIGHT.next("opening"));
        assertEquals("", MOVE.action("opening", false, false, false));
        for (String shape : List.of("single","break","edit","line","extrude","")) {
            for (var axis : MalletControls.Axis.values()) assertEquals("", axis.action(shape,false,false,false));
        }
    }

    @Test
    void anchorCapturesTheResolvedEditShapeButLeavesBreakAndSingleOnTheHotbar() {
        for (var shape : List.of("wall","roof","floor","opening"))
            assertTrue(new MalletControls.Anchor(1,shape,shape,false).adjustable());
        for (var shape : List.of("single","break","edit"))
            assertFalse(new MalletControls.Anchor(2,shape,shape,false).adjustable());
        var anchor = new MalletControls.Anchor(3,"edit","roof",false);
        assertTrue(anchor.adjustable());
        assertEquals("rise", HEIGHT.action(anchor.shape(),true,false,true));
        assertEquals("right", MOVE.action(anchor.shape(),true,true,false));
    }

    @Test
    void lineNeedsPointsAndExtrudeNeedsASelectionAndNonzeroHeight() {
        assertFalse(MalletControls.canUse("line", false, 0, 5, 1));
        assertTrue(MalletControls.canUse("line", false, 1, 0, 1));
        assertTrue(MalletControls.canUse("wall", false, 0, 0, 4));
        assertFalse(MalletControls.canUse("extrude", false, 1, 0, 2));
        assertFalse(MalletControls.canUse("extrude", false, 0, 5, 0));
        assertTrue(MalletControls.canUse("extrude", false, 0, 5, 1));
        assertTrue(MalletControls.canUse("extrude", false, 0, 5, -1));
    }

    @Test
    void extrudeRetargetKeepsHeightStepsButNeverDisplaysTheOldAim() {
        var controls = new MalletControls();
        controls.enqueue("height", 2);
        assertEquals(List.of(new Step("height", 2)), controls.begin(1));
        controls.retargetExtrude();
        controls.enqueue("height", -1);
        controls.retargetExtrude();
        assertFalse(controls.complete(1, true));
        assertEquals(List.of(new Step("height", -1)), controls.begin(2));
        controls.retargetExtrude();
        assertFalse(controls.complete(2, false));
        assertEquals(List.of(new Step("height", -1)), controls.begin(3));
        assertTrue(controls.complete(3, true));
        assertFalse(controls.adjusting());
        controls.begin(4); // A hover with no adjustments needn't delay a new aim.
        controls.retargetExtrude();
        assertFalse(controls.pending());
        assertFalse(controls.complete(4, true));
    }

    @Test
    void pinningDiscardsAnInFlightHoverAndReleaseDropsEveryUnconfirmedStep() {
        var controls = new MalletControls();
        controls.begin(1);
        controls.clear();
        controls.enqueue("width",-1);
        assertEquals(List.of(new Step("width",-1)),controls.begin(2));
        assertFalse(controls.complete(1,true));
        controls.enqueue("height",1);
        controls.enqueue("width",.75);
        controls.clear();
        controls.enqueue("width",.5);
        assertTrue(controls.begin(3).isEmpty());
        assertFalse(controls.complete(2,true));
        assertTrue(controls.complete(3,true));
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
