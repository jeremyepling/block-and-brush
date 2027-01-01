package net.j40climb.mallet.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.j40climb.mallet.CubeFrame;
import net.j40climb.mallet.CubeFrame.Handle;
import net.j40climb.mallet.RectanglePlane;
import net.j40climb.mallet.client.WorkshopTarget.Line;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/** Draw on the visible surfaces of the last confirmed Cube, never a speculative resize. */
final class CubeGuides {
    private static final int MINT = 0xffbdffee, GOLD = 0xffffce62, SEAM = 0x96bdffee;
    private List<Line> source, combined;
    private CubeFrame frame;
    private int visible;
    private Handle hot;
    private boolean held;

    void clear() {
        source = combined = null;
        frame = null;
    }

    List<Line> overlay(List<Line> lines, List<BlockPos> corners, Handle handle, boolean grabbing, Vec3 eye) {
        if (lines.isEmpty()) return lines;
        boolean changed = source != lines;
        if (changed) {
            source = lines;
            frame = CubeFrame.between(corners.getFirst(),corners.getLast());
        }
        int faces = 0;
        for (var side : Direction.values()) {
            double distance = eye.get(side.getAxis())-frame.boundary(side);
            if (distance * side.getAxisDirection().getStep() > 0) faces |= 1 << side.ordinal();
        }
        if (!changed && faces == visible && Objects.equals(handle,hot) && held == grabbing) return combined;
        visible = faces;
        hot = handle;
        held = grabbing;
        var result = new ArrayList<>(lines);
        for (var face : Direction.values()) {
            if (faces != 0 && (faces & (1 << face.ordinal())) == 0) continue;
            var plane = new RectanglePlane(frame.low(),face);
            int sign = plane.sign() * (faces == 0 ? -1 : 1);
            var grid = new RectangleGuides.Grid(result,plane,frame.boundary(face)+sign*.008);
            int u0 = frame.low().get(plane.u()), u1 = frame.high().get(plane.u())+1;
            int v0 = frame.low().get(plane.v()), v1 = frame.high().get(plane.v())+1;
            boolean active = hot != null && !hot.edge() && hot.face() == face;
            int accent = held ? MINT : GOLD;
            grid.marker((u0+u1)*.5,(v0+v1)*.5,active ? .20 : .15,false,active ? accent : MINT);
            for (var side : Direction.values()) {
                if (side.getAxis() == face.getAxis()) continue;
                boolean edge = hot != null && (hot.face() == face && hot.adjacent() == side
                        || hot.adjacent() == face && hot.face() == side);
                int color = active || edge ? accent : SEAM;
                double at = frame.boundary(side);
                double inside = at - side.getAxisDirection().getStep() * .045;
                if (side.getAxis() == plane.u()) {
                    grid.line(at,v0,at,v1,color);
                    if (edge || active) grid.line(inside,v0,inside,v1,color);
                } else {
                    grid.line(u0,at,u1,at,color);
                    if (edge || active) grid.line(u0,inside,u1,inside,color);
                }
            }
        }
        return combined = List.copyOf(result);
    }
}
