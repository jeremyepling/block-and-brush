package net.j40climb.mallet.client;

import net.j40climb.mallet.BrushPackets.Step;

/** Block & Brush tools accumulate fractional input only while the setting and direction stay the same. */
final class WheelSteps {
    private String axis = "";
    private double remainder;

    int steps(String next, double delta) {
        if (!next.equals(axis) || remainder * delta < 0) remainder = 0;
        axis = next;
        remainder += delta;
        int whole = (int) remainder;
        remainder -= whole;
        return Math.clamp(whole, -Step.MAX, Step.MAX);
    }

    void reset() {
        axis = "";
        remainder = 0;
    }
}
