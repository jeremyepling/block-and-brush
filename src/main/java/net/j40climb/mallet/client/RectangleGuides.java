package net.j40climb.mallet.client;

import java.util.ArrayList;
import java.util.List;
import net.j40climb.mallet.MalletPreview;
import net.j40climb.mallet.RectangleFrame;
import net.j40climb.mallet.RectanglePlane;
import net.j40climb.mallet.client.RectangleEditor.Handle;
import net.j40climb.mallet.client.WorkshopTarget.Line;
import net.minecraft.client.Minecraft;

/** Draw on the visible face of the confirmed ghost, using the same plane as handle picking. */
final class RectangleGuides {
    private static final int GRID = 0x66c1ffec, EXTENSION = 0x42c1ffec, END = 0x20c1ffec;
    private static final int INK = 0xf0183837, MINT = 0xffbdffee, GOLD = 0xffffce62;
    private List<Line> source, combined;
    private RectangleFrame frame;
    private double depth;
    private Handle hot;
    private boolean locked, held;

    void clear() {
        source = combined = null;
        frame = null;
    }

    List<Line> overlay(List<Line> lines, MalletPreview preview, RectanglePlane plane, RectangleEditor editor, Minecraft mc) {
        var corners = preview.extension();
        if (lines.isEmpty() || corners.isEmpty()) return lines;
        boolean changed = source != lines;
        if (changed) {
            source = lines;
            frame = RectangleFrame.between(new RectanglePlane(corners.getFirst(),plane.face()),corners.getLast());
        }
        var next = editor.hover(mc);
        double face = RectangleEditor.front(frame,mc.player.getEyePosition());
        if (!changed && hot == next && depth == face && locked == editor.active() && held == editor.grabbing()) return combined;
        hot = next;
        held = editor.grabbing();
        depth = face;
        locked = editor.active();
        var result = new ArrayList<>(lines);
        var grid = new Grid(result,frame.plane(),depth);
        for (int u = frame.u0(); u <= frame.u1()+1; u++)
            grid.guide(u,frame.v0(),u,frame.v1()+1,0,1,locked);
        for (int v = frame.v0(); v <= frame.v1()+1; v++)
            grid.guide(frame.u0(),v,frame.u1()+1,v,1,0,locked);
        if (locked) {
            if (hot != null) {
                var center = plane.point(hot.x(frame),hot.y(frame),depth);
                var direction = hot == Handle.CENTER
                        ? MalletArrows.vector(plane.face()).scale(depth > frame.depth()+.5 ? plane.sign() : -plane.sign())
                        : plane.point(hot.u,hot.v,0);
                MalletArrows.arrow(result,center,direction,held ? MalletArrows.GRAB : MalletArrows.GOLD);
            }
            boolean thin = frame.u0() == frame.u1() || frame.v0() == frame.v1();
            for (var h : Handle.values()) {
                double radius = (thin ? .09 : .16) * (h == hot ? 1.3 : 1);
                grid.marker(h.x(frame),h.y(frame),radius,h.u != 0 && h.v != 0,h == hot ? held ? MalletArrows.GRAB : GOLD : MINT);
            }
        }
        return combined = List.copyOf(result);
    }

    record Grid(List<Line> lines, RectanglePlane plane, double depth) {
        void line(double x, double y, double u, double v, int color) {
            var a = plane.point(x,y,depth);
            var b = plane.point(u,v,depth);
            lines.add(new Line(a.x,a.y,a.z,b.x,b.y,b.z,color));
        }

        void guide(int x, int y, int u, int v, int dx, int dy, boolean locked) {
            line(x,y,u,v,GRID);
            if (locked) return;
            line(x,y,x-dx,y-dy,EXTENSION);
            line(u,v,u+dx,v+dy,EXTENSION);
            line(x-dx,y-dy,x-2*dx,y-2*dy,END);
            line(u+dx,v+dy,u+2*dx,v+2*dy,END);
        }

        void marker(double x, double y, double radius, boolean diamond, int color) {
            for (int pass = 0; pass < 3; pass++) {
                double r = radius * (pass == 0 ? 1.24 : pass == 1 ? .76 : 1);
                int stroke = pass == 2 ? color : INK;
                if (diamond) {
                    line(x-r,y,x,y+r,stroke);
                    line(x,y+r,x+r,y,stroke);
                    line(x+r,y,x,y-r,stroke);
                    line(x,y-r,x-r,y,stroke);
                } else {
                    line(x-r,y-r,x+r,y-r,stroke);
                    line(x+r,y-r,x+r,y+r,stroke);
                    line(x+r,y+r,x-r,y+r,stroke);
                    line(x-r,y+r,x-r,y-r,stroke);
                }
            }
        }
    }
}
