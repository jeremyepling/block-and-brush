package net.j40climb.toolkit.radial;

/** One ring of equal slots around a circular hub. Coordinates are in GUI pixels. */
public record RadialWheel(int cx, int cy, int outer) {
    public static int fitRadius(int availableWidth, int availableHeight) {
        return Math.min(138, Math.min(availableWidth, availableHeight) / 2);
    }

    public int inner() {
        return outer / 3;
    }

    public boolean containsHub(double x, double y) {
        return Math.hypot(x - cx, y - cy) < inner();
    }

    /** Slot zero points up. Subsequent slots advance clockwise. */
    public RadialWedge wedge(int index, int count) {
        if (index < 0 || index >= count) throw new IndexOutOfBoundsException(index);
        return new RadialWedge(cx, cy, inner(), outer, -Math.PI / 2 + Math.TAU * index / count, Math.PI / count);
    }
}
