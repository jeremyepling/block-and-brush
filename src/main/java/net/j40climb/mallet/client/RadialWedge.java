package net.j40climb.mallet.client;

import java.util.ArrayList;
import java.util.List;

/** Adapted from Hammer. Positions start at noon and advance clockwise. */
record RadialWedge(int cx, int cy, int inner, int outer, double direction, double halfAngle) {
    static RadialWedge at(int cx, int cy, int inner, int outer, int index, int count) {
        return new RadialWedge(cx, cy, inner, outer, -Math.PI / 2 + Math.TAU * index / count, Math.PI / count);
    }

    private double radius() {
        return (inner + outer) / 2.0;
    }

    int labelX() {
        return cx + (int) Math.round(radius() * Math.cos(direction));
    }

    int labelY() {
        return cy + (int) Math.round(radius() * Math.sin(direction));
    }

    boolean contains(double x, double y) {
        return contains(x, y, 0);
    }

    boolean painted(double x, double y) {
        return contains(x, y, 0.9 / radius());
    }

    record Span(int x, int y, int end, boolean rim) {}

    /** Compute the ring once per layout. Use pixel centers so opposing sectors are symmetric. */
    List<Span> spans() {
        var rows = new ArrayList<Span>();
        int rimStart = (outer - 2) * (outer - 2);
        for (int y = cy - outer; y < cy + outer; y++) {
            int start = cx + outer;
            boolean rim = false;
            for (int x = cx - outer; x <= cx + outer; x++) {
                double dx = x + 0.5 - cx, dy = y + 0.5 - cy;
                boolean visible = painted(x + 0.5, y + 0.5);
                boolean edge = dx * dx + dy * dy >= rimStart;
                if (start < x && (!visible || edge != rim)) {
                    rows.add(new Span(start, y, x, rim));
                    start = cx + outer;
                }
                if (visible && start >= x) {
                    start = x;
                    rim = edge;
                }
            }
        }
        return rows;
    }

    private boolean contains(double x, double y, double gap) {
        double dx = x - cx;
        double dy = y - cy;
        double radiusSquared = dx * dx + dy * dy;
        if (radiusSquared < inner * inner || radiusSquared >= outer * outer) return false;
        double angle = Math.IEEEremainder(Math.atan2(dy, dx) - direction, Math.TAU);
        return angle >= -halfAngle + gap && angle < halfAngle - gap;
    }
}
