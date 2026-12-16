package net.j40climb.mallet.client;

import java.util.ArrayDeque;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.j40climb.mallet.BrushPackets.Adjust;
import net.j40climb.mallet.BrushPackets.Step;
import net.j40climb.mallet.edit.Roof;

/** A wheel detent adjusts one axis. Fractional trackpad events accumulate on that axis only. */
final class MalletControls {
    private final WheelSteps wheel = new WheelSteps();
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

    static boolean usesCorners(String mode) {
        return net.j40climb.mallet.Tool.usesCorners(mode);
    }

    static boolean finishBreak(String mode, boolean anchored, int points) {
        return mode.equals("break") && !anchored && points == 1;
    }

    static boolean canUse(String mode, boolean anchored, int points, int selected, int height) {
        return switch (mode) {
            case "line" -> points > 0;
            case "circle", "roof", "move" -> anchored;
            case "break" -> points == 0 || points == 1;
            case "extrude" -> selected > 0 && height != 0;
            case "fill" -> selected > 0;
            default -> true;
        };
    }

    /** Keep the resolved shape for Edit even while a replacement preview is in flight. */
    record Anchor(long id, String mode, String shape, boolean roofControls) {
        boolean radiusOnly() { return shape.equals("circle"); }
        boolean adjustable() { return mode.equals("move") || roofControls || radiusOnly() || MalletControls.adjustable(shape); }
    }

    enum RoofAxis {
        STYLE("style"), RISE("rise"), OVERHANG("overhang"), ROTATION("rotation"), ELEVATION("elevation");

        final String action;

        RoofAxis(String action) { this.action = action; }

        static boolean rotates(Roof.Style style) {
            return style == Roof.Style.GABLE || style == Roof.Style.SHED;
        }

        private static final List<RoofAxis> ALL = List.of(values());
        private static final List<RoofAxis> FIXED = List.of(STYLE, RISE, OVERHANG, ELEVATION);

        static List<RoofAxis> options(Roof.Style style) {
            return rotates(style) ? ALL : FIXED;
        }

        RoofAxis next(Roof.Style style) {
            var options = options(style);
            if (this == ROTATION && !rotates(style)) return ELEVATION;
            return options.get((options.indexOf(this) + 1) % options.size());
        }
    }

    enum Axis {
        WIDTH, HEIGHT, MOVE;

        private static final List<Axis> ALL = List.of(values());
        private static final List<Axis> SIZE = List.of(WIDTH, HEIGHT);

        static List<Axis> options(String mode) {
            return "opening".equals(mode) ? SIZE : ALL;
        }

        Axis next(String mode) {
            var options = options(mode);
            return options.get((options.indexOf(this) + 1) % options.size());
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

    /** The source box stays put while a translated preview moves past the player. */
    record Pivot(double x, double z) {
        static Pivot of(List<BlockPos> sources, BlockPos fallback) {
            if (sources.isEmpty()) return new Pivot(fallback.getX()+.5,fallback.getZ()+.5);
            int left = Integer.MAX_VALUE, right = Integer.MIN_VALUE, near = left, far = right;
            for (var pos : sources) {
                left = Math.min(left,pos.getX());
                right = Math.max(right,pos.getX());
                near = Math.min(near,pos.getZ());
                far = Math.max(far,pos.getZ());
            }
            return new Pivot((left+1.0+right)/2,(near+1.0+far)/2);
        }

        // At an exact tie, wheel up always chooses the positive world axis.
        Direction wheelUp(Direction.Axis axis, double playerX, double playerZ) {
            return switch (axis) {
                case Y -> Direction.UP;
                case X -> playerX > x ? Direction.WEST : Direction.EAST;
                case Z -> playerZ > z ? Direction.NORTH : Direction.SOUTH;
            };
        }

        double scroll(Direction positive, double delta, double playerX, double playerZ) {
            return wheelUp(positive.getAxis(),playerX,playerZ) == positive ? delta : -delta;
        }
    }

    int steps(String next, double delta) {
        return wheel.steps(next,delta);
    }

    void enqueue(String axis, double delta) {
        int n = steps(axis, delta);
        if (n != 0) queue.addLast(new Step(axis, n));
    }

    void chooseFace(net.minecraft.core.Direction face) {
        reset();
        queue.addLast(net.j40climb.mallet.FaceMotion.choose(face));
    }

    /** Belongs to the first selected face, even when another surface is added or the ray misses. */
    static final class FillCycle {
        private final Direction.Axis first;
        private boolean available, rows;

        FillCycle(Direction face, int candidates) {
            first = face.getAxis();
            // Allow a quick cycle after SELECT. Only the server knows the exact hit within the face.
            available = candidates > 1;
        }

        void confirm(int maxRows) {
            available = maxRows > 1;
            if (!available) rows = false;
        }

        boolean rows() { return rows; }

        /** Rows follows the first axis. Advancing from Rows resumes the normal three-axis cycle. */
        boolean enterRows(Direction current) {
            rows = available && !rows && current.getAxis() == first;
            return rows;
        }
    }

    /** Wheel direction selects a side, so repeated notches never toggle or carve. */
    Direction fillDirection(Direction current, double signed) {
        int amount = steps("fill",signed);
        if (amount >= 0) return current;
        Direction next = current.getOpposite();
        chooseFace(next);
        return next;
    }

    void extrude(double delta) {
        translate("height",delta);
    }

    /** Merge only unsent steps on the same axis. Reversals matter at world bounds. */
    void translate(String field, double delta) {
        int amount = steps(field, delta);
        if (amount == 0) return;
        if (queue.size() > (pending() ? sent : 0)) {
            Step tail = queue.getLast();
            if (tail.axis().equals(field) && Integer.signum(tail.steps()) == Integer.signum(amount)
                    && Math.abs(tail.steps() + amount) <= Step.MAX) {
                queue.removeLast();
                amount += tail.steps();
            }
        }
        queue.addLast(new Step(field, amount));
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

    /** Extrude keeps height changes across aims. Retire sent steps once, but ignore the old ray's ghost. */
    void retargetExtrude() {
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
        wheel.reset();
    }
}
