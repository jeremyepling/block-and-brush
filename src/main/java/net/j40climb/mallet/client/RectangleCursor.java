package net.j40climb.mallet.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Shared directional cursor for shape handles. */
final class RectangleCursor {
    static final int BOTH = 4;
    private static final int OUTLINE = 0xff102022;
    private RectangleCursor() {}

    static int direction(double x, double y) {
        return Math.floorMod((int)Math.round(Math.atan2(y,x)*4/Math.PI),4);
    }

    static void draw(GuiGraphicsExtractor g, int x, int y, int direction, int accent) {
        if (direction == BOTH) {
            draw(g,x,y,0,accent);
            draw(g,x,y,2,accent);
            return;
        }
        // Stroke first, then the bright center. Leave a sighting dot at the exact pick point.
        for (int pad = 1; pad >= 0; pad--) {
            int color = pad == 1 ? OUTLINE : accent;
            for (int side = -1; side <= 1; side += 2) {
                if (direction % 2 == 0) {
                    int dx = direction == 0 ? side : 0, dy = direction == 2 ? side : 0;
                    for (int i = 2; i <= 8; i++) pixel(g,x+i*dx,y+i*dy,pad,color);
                    for (int i = 1; i <= 3; i++) {
                        pixel(g,x+(8-i)*dx+i*dy,y+(8-i)*dy+i*dx,pad,color);
                        pixel(g,x+(8-i)*dx-i*dy,y+(8-i)*dy-i*dx,pad,color);
                    }
                } else {
                    int dx = side, dy = direction == 1 ? side : -side;
                    for (int i = 2; i <= 6; i++) pixel(g,x+i*dx,y+i*dy,pad,color);
                    for (int i = 2; i < 6; i++) {
                        pixel(g,x+i*dx,y+6*dy,pad,color);
                        pixel(g,x+6*dx,y+i*dy,pad,color);
                    }
                }
            }
            pixel(g,x,y,pad,pad == 1 ? OUTLINE : 0xffffffff);
        }
    }

    private static void pixel(GuiGraphicsExtractor g, int x, int y, int pad, int color) {
        g.fill(x-pad,y-pad,x+pad+1,y+pad+1,color);
    }
}
