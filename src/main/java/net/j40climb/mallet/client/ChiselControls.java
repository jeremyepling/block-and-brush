package net.j40climb.mallet.client;

import net.j40climb.mallet.edit.ChiselSettings;

/** Send the complete requested settings so changing aim cannot lose a wheel detent. */
final class ChiselControls {
    private final WheelSteps wheel = new WheelSteps();
    private ChiselSettings settings = ChiselSettings.DEFAULT;
    private String axis = settings.axes().getFirst();

    ChiselSettings settings() { return settings; }
    String axis() { return axis; }

    void reset() {
        settings = ChiselSettings.DEFAULT;
        axis = settings.axes().getFirst();
        wheel.reset();
    }

    void accept(ChiselSettings value) {
        if (value.mode() != settings.mode() || !value.axes().contains(axis)) {
            axis = value.axes().getFirst();
            wheel.reset();
        }
        settings = value;
    }

    void cycle() {
        var options = settings.axes();
        axis = options.get((options.indexOf(axis) + 1) % options.size());
        wheel.reset();
    }

    boolean scroll(double delta) {
        int steps = wheel.steps(axis, delta);
        if (steps == 0) return false;
        var next = settings.adjust(axis, steps);
        if (next.equals(settings)) return false;
        accept(next);
        return true;
    }
}
