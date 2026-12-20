package net.j40climb.toolkit.radial;

/** Ordered GUI-space quads. Consumers choose colors and submit the vertices to their own renderer. */
public final class RadialMesh {
    private RadialMesh() {}

    @FunctionalInterface
    public interface Sink {
        void vertex(float x, float y, int color);
    }

    /** A hard edge with a two-unit rim. Inner radius zero also draws a solid hub. */
    public static void solid(int cx, int cy, int inner, int outer, double start, double end,
                             int face, int rim, Sink sink) {
        int segments = Math.max(2, (int) Math.ceil((end - start) * outer / 5));
        Spoke previous = spoke(cx, cy, start, 0, false);
        for (int i = 1; i <= segments; i++) {
            Spoke next = spoke(cx, cy, start + (end - start) * i / segments, 0, false);
            band(sink, previous, next, inner, outer - 2, face, face);
            band(sink, previous, next, outer - 2, outer, rim, rim);
            previous = next;
        }
    }

    /** A ring sector with one display pixel of coverage across each side, rim and inner edge. */
    public static void feathered(RadialWedge wedge, int face, int rim, double scale, Sink sink) {
        if (!(scale > 0) || !Double.isFinite(scale)) throw new IllegalArgumentException("Invalid GUI scale");
        double h = 0.5 / scale;
        double arc = wedge.end() - wedge.start();
        // Limit chord error to an eighth of a display pixel.
        int segments = Math.max(2, (int) Math.ceil(arc * Math.sqrt(wedge.outer() * scale)));
        int cx = wedge.cx(), cy = wedge.cy();
        Spoke previous = spoke(cx, cy, wedge.start(), -h, true);
        for (int i = 0; i <= segments; i++) {
            double offset = i == 0 ? h : i == segments ? -h : 0;
            Spoke next = spoke(cx, cy, wedge.start() + arc * i / segments, offset, false);
            strip(sink, previous, next, wedge, face, rim, h);
            previous = next;
        }
        strip(sink, previous, spoke(cx, cy, wedge.end(), h, true), wedge, face, rim, h);
    }

    // Translate perpendicular to the ray so the coverage width is independent of the radius.
    private static Spoke spoke(int cx, int cy, double angle, double offset, boolean transparent) {
        double x = Math.cos(angle), y = Math.sin(angle);
        return new Spoke(cx - y * offset, cy + x * offset, x, y, transparent);
    }

    private record Spoke(double cx, double cy, double dx, double dy, boolean transparent) {
        void vertex(Sink sink, double radius, int color) {
            sink.vertex((float) (cx + radius * dx), (float) (cy + radius * dy),
                    transparent ? color & 0xffffff : color);
        }
    }

    private static void strip(Sink sink, Spoke a, Spoke b, RadialWedge wedge, int face, int rim, double h) {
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
