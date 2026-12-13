package net.j40climb.mallet.client;

import net.j40climb.mallet.internal.toolkit.radial.RadialWedge;

/** The text below an icon has less room than the center of an angled wedge. */
record WheelLabel(int iconSize, int top, float scale) {
    int textY() { return top + iconSize + 2; }

    static WheelLabel fit(RadialWedge wedge, int width, int lineHeight) {
        int size = wedge.outer() >= 120 ? 24 : wedge.outer() >= 95 && wedge.labelWidth() >= 32 ? 20 : 16;
        float start = wedge.outer() >= 120 && width * 1.25f <= wedge.labelWidth() ? 1.25f : 1;
        for (float scale = start; ; scale -= .125f) {
            int height = Math.round(lineHeight * scale);
            int top = wedge.labelY() - (size + 2 + height) / 2;
            // Keep small labels near the center of narrow wedges without shrinking the text further.
            if (scale == .75f) top -= 2;
            var label = new WheelLabel(size, top, scale);
            double half = width * scale / 2;
            int y = label.textY();
            if (scale <= .75f || fits(wedge, half, y) && fits(wedge, half, y + height - 1)) return label;
        }
    }

    private static boolean fits(RadialWedge wedge, double half, int y) {
        return wedge.painted(wedge.labelX() - half, y) && wedge.painted(wedge.labelX() + half, y);
    }
}
