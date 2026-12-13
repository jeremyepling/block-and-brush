package net.j40climb.mallet.client;

import java.util.ArrayDeque;
import java.util.List;
import net.j40climb.mallet.BrushPackets.Adjust;
import net.j40climb.mallet.BrushPackets.Step;

/** A wheel detent adjusts one axis. Fractional trackpad events accumulate on that axis only. */
final class MalletControls {
    private String axis = "";
    private double remainder;
    private final ArrayDeque<Step> queue = new ArrayDeque<>();
    private long pending;
    private int sent;
    private boolean retargeted;

    static boolean adjustable(String shape) {
        return switch (shape) {
            case "wall", "floor", "roof", "opening" -> true;
            default -> false;
        };
    }

    static boolean canUse(String shape, boolean anchored, boolean hasPoints) {
        return switch (shape) {
            case "line" -> hasPoints;
            case "line_resize", "circle", "circle_resize" -> anchored;
            default -> true;
        };
    }

    /** Keep the resolved shape for Edit even while a replacement preview is in flight. */
    record Anchor(long id, String mode, String shape) {
        boolean heightOnly() { return shape.equals("line_resize") || shape.equals("circle_resize"); }
        boolean radiusOnly() { return shape.equals("circle"); }
        boolean adjustable() { return heightOnly() || radiusOnly() || MalletControls.adjustable(shape); }
    }

    enum Axis {
        WIDTH, HEIGHT, MOVE;

        Axis next(String mode) {
            return switch (this) {
                case WIDTH -> HEIGHT;
                case HEIGHT -> "opening".equals(mode) ? WIDTH : MOVE;
                case MOVE -> WIDTH;
            };
        }

        String action(String shape, boolean edit, boolean control, boolean alt) {
            if (!adjustable(shape)) return "";
            if (this == MOVE) {
                if (edit) return control ? "right" : alt ? "up" : "forward";
                if ("opening".equals(shape)) return "";
                return "forward";
            }
            if (alt && shape.equals("roof")) return "rise";
            return control ? "preset" : this == HEIGHT ? "height" : "width";
        }
    }

    int steps(String next, double delta) {
        if (!next.equals(axis) || remainder * delta < 0) remainder = 0;
        axis = next;
        remainder += delta;
        int whole = (int) remainder;
        remainder -= whole;
        return Math.clamp(whole, -Step.MAX, Step.MAX);
    }

    void enqueue(String axis, double delta) {
        int n = steps(axis, delta);
        if (n != 0) queue.addLast(new Step(axis, n));
    }

    boolean adjusting() { return !queue.isEmpty(); }
    boolean pending() { return pending != 0; }

    /** Retain the in-flight prefix until the server confirms it processed the batch. */
    List<Step> begin(long id) {
        if (pending() || id <= 0) throw new IllegalStateException("Invalid Mallet request");
        pending = id;
        retargeted = false;
        sent = Math.min(queue.size(), Adjust.LIMIT);
        return queue.stream().limit(sent).toList();
    }

    /** The path owns height changes across aims. Retire sent steps once, but ignore the old ray's ghost. */
    void retargetLine() {
        if (pending() && sent > 0) retargeted = true;
        else pending = 0;
    }

    boolean complete(long id, boolean processed) {
        if (!pending() || id != pending) return false;
        if (processed) for (int i = 0; i < sent; i++) queue.removeFirst();
        pending = 0;
        return !retargeted;
    }

    void clear() {
        queue.clear();
        pending = 0;
        reset();
    }

    void reset() {
        axis = "";
        remainder = 0;
    }
}
