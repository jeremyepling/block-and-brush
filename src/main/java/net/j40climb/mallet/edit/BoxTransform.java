package net.j40climb.mallet.edit;

import static net.j40climb.mallet.edit.Plan.Point;

/** Clockwise quarter turns about Y, followed by reflection of world X (1), Z (2) or Y (3). */
public record BoxTransform(int turns, int flip) {
    public static final BoxTransform IDENTITY = new BoxTransform(0,0);

    public BoxTransform {
        turns = Math.floorMod(turns,4);
        if (flip < 0 || flip > 3) throw new IllegalArgumentException("Unknown mirror axis");
    }

    public Point apply(Point point, Point first, Point second, Point offset) {
        return apply(point,SelectionBox.between(first,second),offset);
    }

    /** Anchor the rotated minimum corner even for a sparse, non-square selection. */
    Point apply(Point point, SelectionBox box, Point offset) {
        Point min = box.min();
        int x = point.x() - min.x(), z = point.z() - min.z();
        int maxX = box.width() - 1, maxZ = box.length() - 1;
        for (int i = 0; i < turns; i++) {
            int nextX = maxZ - z;
            z = x;
            x = nextX;
            int nextMax = maxZ;
            maxZ = maxX;
            maxX = nextMax;
        }
        if (flip == 1) x = maxX - x;
        if (flip == 2) z = maxZ - z;
        int y = point.y() - min.y();
        if (flip == 3) y = box.height() - 1 - y;
        return new Point(min.x() + x + offset.x(),min.y() + y + offset.y(),min.z() + z + offset.z());
    }

    Roof.Footprint apply(Roof.Footprint footprint, SelectionBox box, Point offset) {
        Roof roof = footprint.roof();
        int direction = (roof.rotation() + turns) % 4;
        if (flip == 1) direction = (4 - direction) % 4;
        if (flip == 2) direction = (6 - direction) % 4;
        return new Roof.Footprint(apply(footprint.first(),box,offset),apply(footprint.second(),box,offset),
                new Roof(roof.style(),roof.rise(),roof.overhang(),direction,roof.elevation()));
    }
}
