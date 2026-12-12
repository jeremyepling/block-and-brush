package net.j40climb.mallet.edit;

import java.util.*;
import net.j40climb.mallet.Tool.Tier;
import net.j40climb.mallet.edit.MalletPlanner.Settings;
import net.j40climb.mallet.edit.Plan.Point;

/** A piece in local coordinates. Width goes right, length goes forward, height goes up. */
record MalletShape(Point base, int dx, int dz, Settings size) {
    // Even spans give the extra column to the right. The same local coordinates
    // identify surviving paint and holes even if the gable's elevation changes.
    private static int left(int width) { return (width - 1) / 2; }

    private static int elevation(Settings size, int across) {
        if (size.rise() == 0) return 0;
        int column = across + left(size.width());
        int fromEdge = Math.min(column, size.width() - 1 - column);
        return Math.round((float) fromEdge * size.rise() / left(size.width()));
    }

    private Point point(Settings s, int across, int forward, int up) {
        return base.offset(-dz * across + dx * forward + s.moveX(),
                elevation(s, across) + up + s.moveY(), dx * across + dz * forward + s.moveZ());
    }

    /** Destination -> original position, or null for an extension beyond the old bounds. */
    Map<Point,Point> project(Settings target) {
        var result = new LinkedHashMap<Point,Point>();
        int left = left(target.width());
        for (int i = -left; i < target.width() - left; i++) {
            for (int j = 0; j < target.length(); j++) {
                for (int k = 0; k < target.height(); k++) {
                    boolean existing = size != null && i >= -left(size.width()) && i <= size.width() / 2
                            && j < size.length() && k < size.height();
                    result.put(point(target,i,j,k), existing ? point(size,i,j,k) : null);
                }
            }
        }
        return result;
    }

    static MalletShape infer(String shape, Collection<Point> members, int dx, int dz) {
        // Floors have no intrinsic direction. For walls and gables the geometry
        // determines the axis, even if the player is looking along the wall.
        MalletShape aligned = fit(shape,members,dx,dz);
        return aligned != null ? aligned : fit(shape,members,-dz,dx);
    }

    private static MalletShape fit(String shape, Collection<Point> members, int dx, int dz) {
        var across = new IntSummaryStatistics();
        var forward = new IntSummaryStatistics();
        var up = new IntSummaryStatistics();
        for (Point p : members) {
            across.accept(-dz*p.x() + dx*p.z());
            forward.accept(dx*p.x() + dz*p.z());
            up.accept(p.y());
        }
        int width = across.getMax() - across.getMin() + 1;
        int length = forward.getMax() - forward.getMin() + 1;
        int height = up.getMax() - up.getMin() + 1;
        if (width < 1 || width > Tier.MASTERWORK.width || length < 1 || length > Tier.MASTERWORK.width
                || height < 1 || height > Tier.MASTERWORK.wallHeight) return null;
        int rise = shape.equals("roof") ? height - 1 : 0;
        if (shape.equals("floor") && height != 1 || shape.equals("wall") && length != 1
                || shape.equals("roof") && (rise < 1 || rise > left(width))) return null;

        var size = new Settings(width, height - rise, length, rise, 0, 0, 0);
        int center = across.getMin() + left(width);
        int start = forward.getMin();
        var base = new Point(-dz*center + dx*start, up.getMin(), dx*center + dz*start);
        if (rise != 0) {
            for (Point p : members) {
                int column = -dz*p.x() + dx*p.z() - center;
                if (p.y() != base.y() + elevation(size,column)) return null;
            }
        }
        return new MalletShape(base,dx,dz,size);
    }
}
