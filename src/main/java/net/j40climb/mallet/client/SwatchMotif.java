package net.j40climb.mallet.client;

/** Detect a centered design without treating a straight grain or a tile border as a symbol.
 * Fold each animation frame into the same 16-by-16 grid while scanning its source pixels. */
final class SwatchMotif {
    private static final int SIDE = 12;
    private final double[] sum = new double[SIDE * SIDE];
    private final double[] weights = new double[SIDE * SIDE];

    void add(int x, int y, int width, int height, double lightness, int alpha) {
        int col = (int) ((long) (x % width) * 16 / width) - 2;
        int row = (int) ((long) (y % height) * 16 / height) - 2;
        if (col < 0 || row < 0 || col >= SIDE || row >= SIDE) return;
        int i = row * SIDE + col;
        sum[i] += lightness * alpha;
        weights[i] += alpha;
    }

    double finish() {
        double mean = 0;
        int visible = 0;
        for (int i = 0; i < sum.length; i++) {
            if (weights[i] == 0) continue;
            sum[i] /= weights[i];
            mean += sum[i];
            visible++;
        }
        if (visible < sum.length / 2) return 0;
        mean /= visible;
        for (int i = 0; i < sum.length; i++) if (weights[i] != 0) sum[i] -= mean;
        double energy = 0, horizontal = 0, vertical = 0, turn = 0, diagonal = 0, opposite = 0;
        int last = sum.length - 1;
        for (int i = 0; i < sum.length; i++) {
            int x = i % SIDE, y = i / SIDE;
            double v = sum[i];
            energy += v * v;
            horizontal += v * sum[y * SIDE + SIDE - 1 - x];
            vertical += v * sum[(SIDE - 1 - y) * SIDE + x];
            turn += v * sum[last - i];
            diagonal += v * sum[x * SIDE + y];
            opposite += v * sum[last - x * SIDE - y];
        }
        if (energy < 1e-15) return 0;
        // Highlights can flip to shadows on opposite sides of an engraved feature.
        double engraving = Math.min(Math.abs(diagonal), Math.abs(opposite)) * .7;
        double symmetry = Math.max(engraving, Math.max(Math.min(horizontal, vertical), .9 * turn)) / energy;
        return Math.clamp((symmetry - .36) / .32, 0, 1) * Math.min(1, Math.sqrt(energy / visible) / .03);
    }
}
