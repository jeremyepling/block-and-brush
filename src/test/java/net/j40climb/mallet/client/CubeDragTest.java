package net.j40climb.mallet.client;

import java.util.List;
import net.j40climb.mallet.CubeFrame;
import net.j40climb.mallet.CubeFrame.Handle;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CubeDragTest {
    private static final CubeFrame BOX = new CubeFrame(new BlockPos(7,162,11),new BlockPos(9,164,13));
    private static final Vec3 CENTER = new Vec3(8.5,163.5,12.5);
    private static final Vec3 EYE = new Vec3(7.5,162.62,6.5);
    private static final Vec3 RIGHT = new Vec3(-1,0,0), UP = new Vec3(0,1,0);

    @Test void everyBorderStillSelectsItsFaceAndOnlyTheCornersScale() {
        for (var side : Direction.values()) {
            var normal = Vec3.atLowerCornerOf(side.getNormal());
            var eye = CENTER.add(normal.scale(6));
            var face = CubeDrag.pick(BOX,eye,CENTER.subtract(eye));
            assertEquals(Handle.faceOnly(side),face.handle());
            assertEquals(BOX.boundary(side),face.point().get(side.getAxis()),1e-6);
            for (var adjacent : Direction.values()) {
                if (adjacent.getAxis() == side.getAxis()) continue;
                var edge = face.point().add(Vec3.atLowerCornerOf(adjacent.getNormal()).scale(1.4));
                assertEquals(face.handle(),CubeDrag.pick(BOX,eye,edge.subtract(eye)).handle());
                for (var last : Direction.values()) {
                    if (last.getAxis() == side.getAxis() || last.getAxis() == adjacent.getAxis()) continue;
                    var point = edge.add(Vec3.atLowerCornerOf(last.getNormal()).scale(1.4));
                    var handle = CubeDrag.pick(BOX,eye,point.subtract(eye)).handle();
                    assertTrue(handle.corner());
                    for (var dir : List.of(side,adjacent,last)) assertEquals(dir,handle.side(dir.getAxis()));
                }
            }
            assertNull(CubeDrag.pick(BOX,eye,normal));
            assertNull(CubeDrag.pick(BOX,eye.add(normal.scale(40)),normal.scale(-1)));
        }
    }

    @Test void aimingUpPushesAndDownPullsFromAllSixSides() {
        for (var side : Direction.values()) {
            var normal = Vec3.atLowerCornerOf(side.getNormal());
            var eye = CENTER.add(normal.scale(6));
            var up = side.getAxis() == Direction.Axis.Y ? new Vec3(0,0,1) : UP;
            var face = CubeDrag.pick(BOX,eye,CENTER.subtract(eye));
            assertTrue(face.pullToExpand(eye));
            assertEquals(2,face.direction(BOX,eye,RIGHT,up));
            int out = side.getAxisDirection().getStep();
            var ray = face.point().subtract(eye);
            assertEquals(BOX.move(side,-out),face.resize(BOX,eye,eye,ray.add(up),up));
            assertEquals(BOX.move(side,out),face.resize(BOX,eye,eye,ray.subtract(up),up));
            assertNull(face.resize(BOX,eye,eye,up,up));
        }
    }

    @Test void cornerScalesFromOppositeVertexAndCanReturnToTheStartingSize() {
        var hit = new Vec3(9.82,164.82,11);
        var drag = CubeDrag.pick(BOX,EYE,hit.subtract(EYE));
        assertEquals(new Handle(Direction.NORTH,Direction.EAST,Direction.UP),drag.handle());
        var look = hit.add(1,1,0).subtract(EYE);
        assertEquals(new CubeFrame(BOX.low().north(),BOX.high().east().above()),drag.resize(BOX,EYE,EYE,look,UP));
        assertEquals(BOX,drag.resize(BOX,EYE,EYE,hit.subtract(EYE),UP));
        assertEquals(new CubeFrame(BOX.low().south(),BOX.high().west().below()),
                drag.resize(BOX,EYE,EYE,hit.add(-1,-1,0).subtract(EYE),UP));
    }

    @Test void flyingPastTheGrabPlaneKeepsTheGripOffsetAndRectangularProportions() {
        var original = new CubeFrame(BlockPos.ZERO,new BlockPos(2,3,4));
        var eye = new Vec3(3,3,-5);
        var grip = new Vec3(2.69,3.72,0);
        var drag = CubeDrag.pick(original,eye,grip.subtract(eye));
        var doubled = new CubeFrame(new BlockPos(0,0,-5),new BlockPos(5,7,4));
        var target = grip.add(3,4,-5);
        for (var moved : List.of(new Vec3(8,18,4),new Vec3(-8,11,0),new Vec3(-9,15,-17))) {
            assertEquals(doubled,drag.resize(original,eye,moved,target.subtract(moved),UP));
            assertEquals(original,drag.resize(original,eye,moved,grip.subtract(moved),UP));
        }
    }

    @Test void offAxisAimMinimizesScreenDistanceAtTheCurrentDepth() {
        var hit = new Vec3(9.82,164.82,11);
        var drag = CubeDrag.pick(BOX,EYE,hit.subtract(EYE));
        var moved = hit.add(7,1,-13);
        // Looking due south, the projected grip at +3 is (-4/10,2/10).
        // The line on screen runs (1,2), perpendicular to that offset.
        var expected = new CubeFrame(new BlockPos(7,162,8),new BlockPos(12,167,13));
        assertEquals(expected,drag.resize(BOX,EYE,moved,new Vec3(0,0,1),UP));
    }

    @Test void lookingAlongTheDiagonalUsesVerticalMotionAndFlyingThroughItHoldsTheDraft() {
        var hit = new Vec3(9.82,164.82,11);
        var drag = CubeDrag.pick(BOX,EYE,hit.subtract(EYE));
        var eye = hit.add(6,6,-6);
        var up = new Vec3(-1,2,1).normalize();
        var ray = hit.subtract(eye);
        assertEquals(2,drag.direction(BOX,eye,RIGHT,up));
        assertEquals(BOX,drag.resize(BOX,eye,eye,ray.add(1e-6,0,0),up));
        var enlarged = new CubeFrame(BOX.low().north(),BOX.high().east().above());
        assertEquals(enlarged,drag.resize(BOX,eye,eye,ray.add(up.scale(1.4)),up));
        var crossing = drag.project(BOX,enlarged,EYE,eye,ray,UP,f -> f.inRange(BOX));
        assertEquals(enlarged,crossing.frame());
        assertFalse(crossing.limited());
    }

    @Test void anOvershootStopsAtTheLastLegalSizeAndCanBeReversed() {
        var hit = new Vec3(9.82,164.82,11);
        var drag = CubeDrag.pick(BOX,EYE,hit.subtract(EYE));
        var eye = hit.add(-10,0,-10);
        var far = hit.add(50,50,-50).subtract(eye);
        var limit = drag.project(BOX,BOX,EYE,eye,far,UP,f -> f.inRange(BOX));
        assertTrue(limit.limited());
        // Exactly 32 cubed cells. One more exceeds the cell cap even within the face limit.
        assertEquals(new CubeFrame(new BlockPos(7,162,-18),new BlockPos(38,193,13)),limit.frame());
        assertEquals(limit,drag.project(BOX,BOX,EYE,eye,new Vec3(1,1,-1),UP,f -> f.inRange(BOX)));
        var near = drag.project(BOX,limit.frame(),EYE,eye,hit.subtract(eye),UP,f -> f.inRange(BOX));
        assertEquals(BOX,near.frame());
        assertFalse(near.limited());
        var blocked = drag.project(BOX,BOX,EYE,eye,far,UP,f -> f.high().getY() <= 167);
        assertEquals(6,blocked.frame().longest());
        assertTrue(blocked.limited());
        var behind = drag.project(BOX,blocked.frame(),EYE,eye,eye.subtract(hit),UP,f -> f.inRange(BOX));
        assertEquals(blocked.frame(),behind.frame());
        assertTrue(behind.limited());
        var small = drag.project(BOX,BOX,EYE,eye,hit.add(-8,-8,8).subtract(eye),UP,f -> f.inRange(BOX));
        assertEquals(new BlockPos(7,162,13),small.frame().low());
        assertEquals(small.frame().low(),small.frame().high());
        assertTrue(small.limited());
    }

    @Test void tetherUsesTheVisibleCornerAndTheCrosshairAtItsDepth() {
        var drag = CubeDrag.pick(BOX,EYE,new Vec3(9.82,164.82,11).subtract(EYE));
        var visible = new CubeFrame(BOX.low().north(),BOX.high().east().above());
        var tether = drag.tether(visible,EYE,new Vec3(0,0,2));
        assertEquals(new Vec3(11,166,10),tether.corner());
        assertEquals(new Vec3(7.5,162.62,10),tether.aim());
        assertNull(drag.tether(visible,EYE,new Vec3(0,0,-1)));
    }

    @Test void faceArrowPointsOneBlockOutWithoutTracingAnyExtraPerimeter() {
        var guides = new CubeGuides();
        var border = new WorkshopTarget.Line(7,162,11,10,162,11);
        var corners = List.of(BOX.low(),BOX.high());
        for (var side : Direction.values()) {
            var normal = Vec3.atLowerCornerOf(side.getNormal());
            var eye = CENTER.add(normal.scale(6));
            var tip = CENTER.add(normal.scale(2.5));
            var base = CENTER.add(normal.scale(1.516));
            var lines = guides.overlay(List.of(border),corners,Handle.faceOnly(side),false,eye);
            assertTrue(lines.contains(new WorkshopTarget.Line(base.x,base.y,base.z,tip.x,tip.y,tip.z,0xffffdf85)));
            assertEquals(1,lines.stream().filter(line -> new Vec3(line.x1(),line.y1(),line.z1())
                    .distanceToSqr(new Vec3(line.x2(),line.y2(),line.z2())) > 1).count());
        }
    }

    @Test void proportionalScrollRoundsFromOriginalDimensionsEvenAfterShrinkingToOneBlock() {
        var editor = new CubeEditor(null);
        var original = new CubeFrame(BlockPos.ZERO,new BlockPos(2,3,4));
        var corner = new Handle(Direction.NORTH,Direction.EAST,Direction.UP);
        editor.lock(original);
        editor.scrollStart = original;
        for (int i = 0; i < 6; i++) editor.current = editor.nudge(corner,-1);
        assertEquals(new CubeFrame(new BlockPos(0,0,4),new BlockPos(0,0,4)),editor.current);
        for (int i = 0; i < 4; i++) editor.current = editor.nudge(corner,1);
        assertEquals(original,editor.current);
        assertEquals(new CubeFrame(new BlockPos(0,0,-1),new BlockPos(3,4,4)),editor.nudge(corner,1));
        assertEquals(new CubeFrame(new BlockPos(0,0,-5),new BlockPos(5,7,4)),original.scale(corner,10));
    }
}
