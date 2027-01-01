package net.j40climb.mallet.client;

import java.util.ArrayDeque;
import java.util.List;
import net.j40climb.mallet.BrushPackets.Step;
import net.j40climb.mallet.RectangleFrame;
import net.j40climb.mallet.RectanglePlane;
import net.j40climb.mallet.ToolTarget;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

/** Transient input for one locked Rectangle. A gesture edits the draft, never the world. */
final class RectangleEditor {
    enum Gesture { SCROLL, CLICK, DRAG }
    enum Handle {
        SW(-1,-1), S(0,-1), SE(1,-1), W(-1,0), CENTER(0,0), E(1,0), NW(-1,1), N(0,1), NE(1,1);
        final int u, v;
        Handle(int u, int v) { this.u = u; this.v = v; }

        static double position(int side, int min, int max) {
            double inset = min == max ? .15 : min+1 == max ? .32 : .5;
            return side < 0 ? min+inset : side > 0 ? max+1-inset : (min+max+1)*.5;
        }
        double x(RectangleFrame f) { return position(u,f.u0(),f.u1()); }
        double y(RectangleFrame f) { return position(v,f.v0(),f.v1()); }

        static Handle at(RectangleFrame box, Vec3 hit) {
            if (hit == null) return null;
            double x = hit.get(box.plane().u()), y = hit.get(box.plane().v());
            if (x < box.u0()-.15 || x > box.u1()+1.15 || y < box.v0()-.15 || y > box.v1()+1.15) return null;
            int u = side(x,box.u0(),box.u1()), v = side(y,box.v0(),box.v1());
            if (u == 0 && v == 0 && (Math.abs(x-CENTER.x(box)) > .55 || Math.abs(y-CENTER.y(box)) > .55)) return null;
            for (Handle h : values()) if (h.u == u && h.v == v) return h;
            return null;
        }

        private static int side(double value, int min, int max) {
            double margin = Math.min(.9,(max-min+1)*.30);
            return value < min+margin ? -1 : value > max+1-margin ? 1 : 0;
        }

        RectangleFrame nudge(RectangleFrame box, int count) {
            return box.resize(u,v,u*count,v*count,this == CENTER ? count : 0);
        }
    }

    private record Grab(Handle handle, RectangleFrame start, Vec3 cursor, float pitch, boolean focused) {}
    private final WorkshopSelection state;
    private final ArrayDeque<RectangleFrame> history = new ArrayDeque<>();
    private final WheelSteps wheel = new WheelSteps();
    private RectangleFrame base, current;
    private Grab grab;
    private Vec3 scrollRay, scrollEye;
    private Handle scrollHandle;
    private Gesture gesture = Gesture.DRAG;
    private boolean changed;
    KeyMapping comparison;

    RectangleEditor(WorkshopSelection state) { this.state = state; }

    String gesture() { return gesture.name().toLowerCase(java.util.Locale.ROOT); }
    boolean active() { return current != null; }
    boolean grabbing() { return grab != null; }
    boolean changed() { return changed; }

    Handle dragHandle(Minecraft mc) {
        if (!active() || gesture != Gesture.DRAG || mc.options.keyAttack.isUnbound()
                || !mc.options.getCameraType().isFirstPerson() || !state.adjusting()) return null;
        return hover(mc);
    }

    int cursorDirection(Minecraft mc, Handle handle) {
        // Project the resize direction onto the screen so opposite sides of a wall
        // mirror the diagonals. The center always uses vertical motion for depth.
        if (handle == Handle.CENTER) return 2;
        var plane = current.plane();
        float yaw = mc.player.getYRot();
        var right = mc.player.calculateViewVector(0,yaw+90);
        var down = mc.player.calculateViewVector(mc.player.getXRot()+90,yaw);
        double x = handle.u * right.get(plane.u()) + handle.v * right.get(plane.v());
        double y = handle.u * down.get(plane.u()) + handle.v * down.get(plane.v());
        return Math.floorMod((int)Math.round(Math.atan2(y,x)*4/Math.PI),4);
    }

    void lock(RectanglePlane plane, BlockPos end) {
        clear();
        base = current = RectangleFrame.between(plane,end);
    }

    void clear() {
        history.clear();
        base = current = null;
        grab = null;
        scrollHandle = null;
        changed = false;
        wheel.reset();
    }

    List<Step> request() {
        changed = false;
        return current.offsets(base);
    }

    private void show(RectangleFrame next) {
        if (next.equals(current) || !next.inRange(base)) return;
        // Keep both pins and the last quote at the world limits. The server still
        // checks the actual cells, permissions and cost for each accepted draft.
        var low = next.corner(false,false);
        var high = next.corner(true,true);
        var level = state.level;
        if (!level.isInWorldBounds(low) || !level.isInWorldBounds(high)
                || !level.getWorldBorder().isWithinBounds(low) || !level.getWorldBorder().isWithinBounds(high)
                || !level.hasChunksAt(low,high)) return;
        current = next;
        changed = true;
        state.withdraw();
        state.queries.expedite();
    }

    private void remember(RectangleFrame previous) {
        if (previous.equals(current)) return;
        if (history.size() == 128) history.removeFirst();
        history.addLast(previous);
    }

    boolean back() {
        scrollHandle = null;
        wheel.reset();
        if (grab != null) {
            show(grab.start());
            grab = null;
        } else if (!history.isEmpty()) show(history.removeLast());
        else return false;
        return true;
    }

    static double front(RectangleFrame box, Vec3 eye) {
        return eye.get(box.plane().normal()) < box.depth()+.5 ? box.depth()-.005 : box.depth()+1.005;
    }

    private static Vec3 cursor(Minecraft mc, RectangleFrame box) {
        Vec3 eye = mc.player.getEyePosition();
        return box.plane().project(eye,ToolTarget.look(mc.player),front(box,eye));
    }

    Handle hover(Minecraft mc) {
        if (!active()) return null;
        if (grab != null) return grab.handle();
        if (scrollHandle != null && (scrollEye.distanceToSqr(mc.player.getEyePosition()) > .0025
                || scrollRay.distanceToSqr(ToolTarget.look(mc.player)) > .0001)) scrollHandle = null;
        // Continue one burst on the same handle. A different handle can only be
        // picked once the new shape has actually been drawn.
        if (scrollHandle != null) return scrollHandle;
        return state.previewReady() ? Handle.at(current,cursor(mc,current)) : null;
    }

    void scroll(Minecraft mc, double delta) {
        if (gesture != Gesture.SCROLL) return;
        var handle = hover(mc);
        if (handle == null) return;
        int count = wheel.steps(handle.name(),delta);
        if (count == 0) return;
        // The edge moves out from under the pointer. Continue a scroll burst until the player re-aims.
        scrollHandle = handle;
        scrollEye = mc.player.getEyePosition();
        scrollRay = ToolTarget.look(mc.player);
        for (int i = 0; i < Math.abs(count); i++) {
            var before = current;
            show(handle.nudge(before,Integer.signum(count)));
            remember(before);
        }
    }

    void attack(Minecraft mc) {
        if (gesture == Gesture.SCROLL) return;
        if (grab != null) {
            if (gesture == Gesture.CLICK) finish(mc);
            return;
        }
        if (!state.previewReady() || gesture == Gesture.DRAG && !mc.options.keyAttack.isDown()) return;
        var hit = cursor(mc,current);
        var handle = Handle.at(current,hit);
        if (handle != null) grab = new Grab(handle,current,hit,mc.player.getXRot(),mc.isWindowActive());
    }

    private boolean updateGrab(Minecraft mc) {
        var start = grab.start();
        var h = grab.handle();
        if (h == Handle.CENTER) {
            // The normal can point straight into the camera. Vertical motion still adjusts depth.
            show(h.nudge(start,Math.round((grab.pitch()-mc.player.getXRot())/4)));
            return true;
        }
        Vec3 hit = cursor(mc,start);
        if (hit == null) return false;
        Vec3 delta = hit.subtract(grab.cursor());
        int du = (int)Math.round(delta.get(start.plane().u()));
        int dv = (int)Math.round(delta.get(start.plane().v()));
        var target = start.resize(h.u,h.v,du,dv,0);
        if (!target.inRange(base)) return false;
        show(target);
        return true;
    }

    private void finish(Minecraft mc) {
        if (!updateGrab(mc)) {
            back();
            return;
        }
        remember(grab.start());
        grab = null;
    }

    void cycle(Minecraft mc) {
        if (MalletWheelInput.screen(mc) != null || state.owner == null
                || !state.owner.equals(MalletWheelInput.Context.capture(mc.player))
                || !state.choice.mode().equals("rectangle")) return;
        if (grabbing()) back();
        gesture = Gesture.values()[(gesture.ordinal()+1)%Gesture.values().length];
        scrollHandle = null;
        wheel.reset();
        var message = Component.translatable("mallet.block_and_brush.rectangle_feedback_" + gesture());
        //? if >=26.1 {
        mc.player.sendOverlayMessage(message);
        //?} else {
        /*mc.player.displayClientMessage(message,true);
        *///?}
    }

    void tick(Minecraft mc) {
        // KeyMapping queues keyboard repeats as clicks. Keyboard presses are handled
        // at the event itself. Only a mouse rebind should use this queue.
        while (comparison != null && comparison.consumeClick())
            if (comparison.saveString().startsWith("key.mouse.")) cycle(mc);
        if (grab == null) return;
        if (!state.adjusting() || grab.focused() && !mc.isWindowActive()) back();
        else if (gesture == Gesture.DRAG && !mc.options.keyAttack.isDown()) finish(mc);
        else updateGrab(mc);
    }
}
