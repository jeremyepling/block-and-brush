package net.j40climb.mallet.client;

import net.j40climb.mallet.internal.toolkit.radial.RadialWedge;

/** Annular quads with a one-display-pixel coverage gradient on the edges. */
record WheelMesh(RadialWedge wedge, int face, int rim, double scale) {
    interface Sink {
        void vertex(float x, float y, int color);
    }

    void emit(Sink sink) {
        double halfPixel = 0.5 / scale;
        double arc = wedge.end() - wedge.start();
        // Keep the chord error below an eighth of a display pixel.
        int segments = Math.max(2, (int) Math.ceil(arc * Math.sqrt(wedge.outer() * scale)));
        Spoke previous = spoke(wedge.start(), -halfPixel, true);
        for (int i = 0; i <= segments; i++) {
            double offset = i == 0 ? halfPixel : i == segments ? -halfPixel : 0;
            Spoke next = spoke(wedge.start() + arc * i / segments, offset, false);
            strip(sink, previous, next, halfPixel);
            previous = next;
        }
        strip(sink, previous, spoke(wedge.end(), halfPixel, true), halfPixel);
    }

    // Offset the entire side perpendicular to its ray so the fade stays the same width at both ends.
    private Spoke spoke(double angle, double offset, boolean transparent) {
        double x = Math.cos(angle), y = Math.sin(angle);
        return new Spoke(wedge.cx() - y * offset, wedge.cy() + x * offset, x, y, transparent);
    }

    private record Spoke(double cx, double cy, double dx, double dy, boolean transparent) {
        void vertex(Sink sink, double radius, int color) {
            sink.vertex((float) (cx + radius * dx), (float) (cy + radius * dy),
                    transparent ? color & 0xffffff : color);
        }
    }

    private void strip(Sink sink, Spoke a, Spoke b, double h) {
        int inner = wedge.inner(), outer = wedge.outer(), border = outer - 2;
        band(sink, a, b, inner - h, inner + h, face & 0xffffff, face);
        band(sink, a, b, inner + h, border - h, face, face);
        band(sink, a, b, border - h, border + h, face, rim);
        band(sink, a, b, border + h, outer - h, rim, rim);
        band(sink, a, b, outer - h, outer + h, rim, rim & 0xffffff);
    }

    private static void band(Sink sink, Spoke a, Spoke b, double from, double to, int start, int end) {
        a.vertex(sink, from, start);
        b.vertex(sink, from, start);
        b.vertex(sink, to, end);
        a.vertex(sink, to, end);
    }
}
