package net.j40climb.mallet.client;

import java.util.ArrayDeque;
import java.util.List;
import net.j40climb.mallet.BrushPackets.Step;
import net.j40climb.mallet.ToolTarget;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

/** Geometry and resize history expire with the selection. Each shape keeps its session control setting. */
abstract class ShapeEditor<F,H> {
    enum Gesture { SCROLL, CLICK, DRAG }
    record Grab<F,H>(H handle, F start, Vec3 cursor, Vec3 eye, float pitch, float yaw, boolean focused) {}
    record Hint(int direction, String key, boolean held) {}

    final WorkshopSelection state;
    final WheelSteps wheel = new WheelSteps();
    private final ArrayDeque<F> history = new ArrayDeque<>();
    F base, current;
    Grab<F,H> grab;
    private boolean changed;
    private Gesture gesture = Gesture.DRAG;
    private Vec3 scrollRay, scrollEye;
    private H scrollHandle;
    F scrollStart;

    ShapeEditor(WorkshopSelection state) { this.state = state; }

    boolean active() { return current != null; }
    boolean grabbing() { return grab != null; }
    boolean changed() { return changed; }
    String gesture() { return gesture.name().toLowerCase(java.util.Locale.ROOT); }
    boolean dragMode() { return gesture == Gesture.DRAG; }
    boolean scrollMode() { return gesture == Gesture.SCROLL; }
    abstract H pickHandle(Minecraft mc);
    abstract Hint hint(Minecraft mc, H handle);
    abstract void grabAtCursor(Minecraft mc);
    abstract F nudge(H handle, int count);
    abstract List<Step> offsets();
    abstract boolean valid(F frame);
    abstract F resize(Minecraft mc);

    void cycle(Minecraft mc) {
        if (MalletWheelInput.screen(mc) != null || state.owner == null
                || !state.owner.equals(MalletWheelInput.Context.capture(mc.player))) return;
        // Switching controls keeps the visible draft and never commits a world edit.
        if (grabbing()) {
            remember(grab.start());
            grab = null;
        }
        gesture = Gesture.values()[(gesture.ordinal()+1)%Gesture.values().length];
        scrollHandle = null;
        wheel.reset();
        var message = Component.translatable("mallet.block_and_brush.rectangle_feedback_" + gesture(),
                Component.translatable("wheel.block_and_brush." + state.choice.mode()));
        //? if >=26.1 {
        mc.player.sendOverlayMessage(message);
        //?} else {
        /*mc.player.displayClientMessage(message,true);
        *///?}
    }

    H hover(Minecraft mc) {
        if (!active()) return null;
        if (grab != null) return grab.handle();
        if (scrollHandle != null && (scrollEye.distanceToSqr(mc.player.getEyePosition()) > .0025
                || scrollRay.distanceToSqr(ToolTarget.look(mc.player)) > .0001)) scrollHandle = null;
        // Continue one burst on the same handle. A different handle can only be
        // picked once the new shape has actually been drawn.
        if (scrollHandle != null) return scrollHandle;
        return state.previewReady() ? pickHandle(mc) : null;
    }

    void scroll(Minecraft mc, double delta) {
        if (grabbing()) return;
        var handle = hover(mc);
        if (handle == null) return;
        int count = wheel.steps(handle.toString(),delta);
        if (count == 0) return;
        // Keep one origin for a scroll burst so repeated proportional resizes don't accumulate rounding.
        if (scrollHandle == null) scrollStart = current;
        scrollHandle = handle;
        scrollEye = mc.player.getEyePosition();
        scrollRay = ToolTarget.look(mc.player);
        for (int i = 0; i < Math.abs(count); i++) {
            var before = current;
            show(nudge(handle,Integer.signum(count)));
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
        scrollHandle = null;
        grabAtCursor(mc);
    }

    Hint dragHint(Minecraft mc) {
        if (!active() || !dragMode() || mc.options.keyAttack.isUnbound()
                || !mc.options.getCameraType().isFirstPerson() || !state.adjusting()) return null;
        H handle = hover(mc);
        return handle == null ? null : hint(mc,handle);
    }

    void lock(F frame) {
        clear();
        base = current = frame;
    }

    void clear() {
        scrollHandle = null;
        scrollStart = null;
        history.clear();
        base = current = null;
        grab = null;
        changed = false;
        wheel.reset();
    }

    List<Step> request() {
        changed = false;
        return offsets();
    }

    void invalidate() {
        changed = true;
        state.withdraw();
        state.queries.expedite();
    }

    void show(F next) {
        if (next.equals(current) || !valid(next)) return;
        current = next;
        invalidate();
    }

    boolean loaded(BlockPos low, BlockPos high) {
        var level = state.level;
        return level.isInWorldBounds(low) && level.isInWorldBounds(high)
                && level.getWorldBorder().isWithinBounds(low) && level.getWorldBorder().isWithinBounds(high)
                && level.hasChunksAt(low,high);
    }

    void remember(F previous) {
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

    void begin(Minecraft mc, H handle, Vec3 cursor) {
        scrollHandle = null;
        wheel.reset();
        grab = new Grab<>(handle,current,cursor,mc.player.getEyePosition(),mc.player.getXRot(),
                mc.player.getYRot(),mc.isWindowActive());
    }

    void finish(Minecraft mc) {
        F next = resize(mc);
        if (next == null) {
            back();
            return;
        }
        show(next);
        remember(grab.start());
        grab = null;
    }

    void tick(Minecraft mc) {
        if (grab == null) return;
        if (!state.adjusting() || grab.focused() && !mc.isWindowActive()) back();
        else if (dragMode() && !mc.options.keyAttack.isDown()) finish(mc);
        else {
            F next = resize(mc);
            if (next != null) show(next);
        }
    }
}
