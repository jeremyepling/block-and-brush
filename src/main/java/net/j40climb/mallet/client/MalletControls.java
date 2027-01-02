package net.j40climb.mallet.client;

import java.util.ArrayDeque;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.j40climb.mallet.BrushPackets.Adjust;
import net.j40climb.mallet.BrushPackets.Step;
import net.j40climb.mallet.ExtrudeStop;
import net.j40climb.mallet.edit.Roof;

/** A wheel detent adjusts one axis. Fractional trackpad events accumulate on that axis only. */
final class MalletControls {
    private final WheelSteps wheel = new WheelSteps();
    private final ArrayDeque<Step> queue = new ArrayDeque<>();
    private final PreviewRequests requests = new PreviewRequests();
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
        return canUse(mode, anchored, points, selected, height, ExtrudeStop.MANUAL);
    }

    static boolean canUse(String mode, boolean anchored, int points, int selected, int height, ExtrudeStop stop) {
        return canUse(mode, anchored, points, selected, height, stop, false);
    }

    static boolean canUse(String mode, boolean anchored, int points, int selected, int height, ExtrudeStop stop, boolean alternate) {
        return switch (mode) {
            case "line" -> alternate ? anchored : points > 0;
            case "circle", "rectangle", "cube", "roof", "move", "copy", "cut", "paste" -> anchored;
            case "break" -> points == 0 || points == 1;
            case "extrude" -> selected > 0 && (!stop.manualDistance() || height != 0);
            default -> true;
        };
    }

    /** Keep the resolved shape for Edit even while a replacement preview is in flight. */
    record Anchor(long id, String mode, String shape, boolean roofControls) {
        boolean radiusOnly() { return shape.equals("circle"); }
        boolean singleSetting() { return radiusOnly() || mode.equals("cube"); }
        boolean adjustable() { return transforms(mode) || roofControls || singleSetting() || MalletControls.adjustable(shape); }
    }

    static boolean transforms(String mode) {
        return mode.equals("move") || mode.equals("paste");
    }

    enum MoveSetting {
        X("moveX", Direction.EAST), Y("moveY", Direction.UP), Z("moveZ", Direction.SOUTH),
        ROTATION("turn", null), FLIP("flip", null);

        final String action;
        final Direction direction;

        MoveSetting(String action, Direction direction) {
            this.action = action;
            this.direction = direction;
        }

        static MoveSetting of(Direction face) {
            return valueOf(face.getAxis().name());
        }
    }

    /** Cycle from the clicked face through all three axes before changing orientation. */
    static final class MoveCycle {
        private final List<MoveSetting> options;
        private MoveSetting active;

        MoveCycle(Direction face) {
            var second = net.j40climb.mallet.FaceMotion.next(face);
            var third = net.j40climb.mallet.FaceMotion.next(second);
            active = MoveSetting.of(face);
            options = List.of(active, MoveSetting.of(second), MoveSetting.of(third), MoveSetting.ROTATION, MoveSetting.FLIP);
        }

        List<MoveSetting> options() { return options; }
        MoveSetting active() { return active; }
        void cycle() { active = SettingCycle.next(options,active); }
        Direction direction() { return active.direction; }
    }

    enum RoofAxis {
        STYLE("style"), RISE("rise"), OVERHANG("overhang"), ROTATION("rotation"), ELEVATION("elevation");

        final String action;

        RoofAxis(String action) { this.action = action; }

        static boolean rotates(Roof.Style style) {
            return style.rotates();
        }

        private static final List<RoofAxis> ALL = List.of(values());
        private static final List<RoofAxis> FIXED = List.of(STYLE, RISE, OVERHANG, ELEVATION);

        static List<RoofAxis> options(Roof.Style style) {
            return rotates(style) ? ALL : FIXED;
        }

        RoofAxis next(Roof.Style style) {
            var options = options(style);
            if (this == ROTATION && !rotates(style)) return ELEVATION;
            return SettingCycle.next(options, this);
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
            return SettingCycle.next(options, this);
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

    enum ExtrudeSetting {
        DISTANCE, ROWS, STOP, DIRECTION;

        static List<ExtrudeSetting> options(ExtrudeStop stop, int maxRows) {
            if (stop.manualDistance())
                return ExtrudeStop.hasRows(maxRows) ? List.of(DISTANCE, ROWS, STOP, DIRECTION) : List.of(DISTANCE, STOP, DIRECTION);
            return ExtrudeStop.hasRows(maxRows) ? List.of(ROWS, STOP, DIRECTION) : List.of(STOP, DIRECTION);
        }

        String scroll(int rows) {
            return switch (this) {
                case DISTANCE -> "scroll_extrude";
                case STOP -> "scroll_stop";
                case DIRECTION -> "scroll_direction";
                case ROWS -> rows == 0 ? "scroll_start_strip" : rows == 1 ? "scroll_one_row" : "scroll_rows";
            };
        }
    }

    /** Predict gestures while a batch is in flight. Only the server's rendered offer can authorize Use. */
    static final class ExtrudeCycle {
        private static final List<Direction> FACES = List.of(Direction.UP, Direction.DOWN, Direction.EAST,
                Direction.WEST, Direction.SOUTH, Direction.NORTH);
        private static final List<ExtrudeStop> STOPS = ExtrudeStop.choices();
        private ExtrudeStop stop = ExtrudeStop.DEFAULT;
        private int maxRows;
        private ExtrudeSetting active = ExtrudeSetting.STOP;
        private Integer plane;

        ExtrudeCycle(int candidates) {
            maxRows = candidates;
        }

        void confirm(ExtrudeStop confirmed, int rows) {
            stop = confirmed;
            maxRows = rows;
            if (!options().contains(active)) active = ExtrudeSetting.STOP;
        }

        List<ExtrudeSetting> options() { return ExtrudeSetting.options(stop, maxRows); }
        ExtrudeSetting active() { return active; }
        ExtrudeStop stop() { return stop; }

        void cycle(MalletControls controls) {
            var options = options();
            active = SettingCycle.next(options, active);
            controls.reset();
        }

        Direction scroll(MalletControls controls, Direction current, double delta, double distance) {
            switch (active) {
                case DISTANCE -> controls.extrude(distance);
                case ROWS -> controls.translate("rows", delta);
                case STOP -> {
                    int amount = controls.steps("stop", delta);
                    int index = Math.floorMod(STOPS.indexOf(stop) + amount, STOPS.size());
                    if (STOPS.get(index) != stop) {
                        stop = STOPS.get(index);
                        controls.queue.addLast(new Step("stop", stop.choice()));
                    }
                }
                case DIRECTION -> {
                    int amount = controls.steps("direction", delta);
                    Direction next = FACES.get(Math.floorMod(FACES.indexOf(current) + amount, FACES.size()));
                    if (next != current) controls.queue.addLast(net.j40climb.mallet.FaceMotion.choose(next));
                    return next;
                }
            }
            return current;
        }

        boolean planeChanged(Direction face, net.minecraft.world.phys.AABB bounds) {
            Integer next = stop == ExtrudeStop.PLAYER ? ExtrudeStop.playerPlane(face, bounds) : null;
            boolean changed = plane != null && next != null && !plane.equals(next);
            plane = next;
            return changed;
        }
    }

    void extrude(double delta) {
        translate("height",delta);
    }

    void manual(ExtrudeStop stop) {
        queue.addLast(new Step("stop",stop.choice()));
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
    boolean pending() { return requests.pending(); }

    /** Retain the in-flight prefix until the server confirms it processed the batch. */
    List<Step> begin(long id) {
        requests.begin(id);
        retargeted = false;
        sent = Math.min(queue.size(), Adjust.LIMIT);
        return queue.stream().limit(sent).toList();
    }

    /** Extrude keeps height changes across aims. Retire sent steps once, but ignore the old ray's ghost. */
    void retargetExtrude() {
        if (pending() && sent > 0) retargeted = true;
        else requests.clear();
    }

    boolean complete(long id, boolean processed) {
        if (!requests.complete(id)) return false;
        if (processed) for (int i = 0; i < sent; i++) queue.removeFirst();
        return !retargeted;
    }

    void clear() {
        queue.clear();
        requests.clear();
        reset();
    }

    void reset() {
        wheel.reset();
    }
}
