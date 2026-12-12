package net.j40climb.mallet.client;

/** A wheel detent adjusts one axis. Fractional trackpad events accumulate on that axis only. */
final class MalletControls {
    private String axis = "";
    private double remainder;

    static boolean adjustable(String shape) {
        return switch (shape) {
            case "wall", "floor", "roof", "opening" -> true;
            default -> false;
        };
    }

    static String axis(String shape, boolean moving, boolean shift, boolean control, boolean alt) {
        if (!adjustable(shape)) return "";
        if (moving) return control ? "forward" : shift ? "up" : "right";
        if (alt && shape.equals("roof")) return "rise";
        return control ? "preset" : shift ? "height" : "width";
    }

    int steps(String next, double delta) {
        if (!next.equals(axis) || remainder * delta < 0) remainder = 0;
        axis = next;
        remainder += delta;
        int whole = (int) remainder;
        remainder -= whole;
        return Math.clamp(whole, -8, 8);
    }

    void reset() {
        axis = "";
        remainder = 0;
    }
}
