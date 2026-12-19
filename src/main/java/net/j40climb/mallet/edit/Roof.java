package net.j40climb.mallet.edit;

import java.util.*;
import java.util.function.Predicate;
import net.j40climb.mallet.Tool.Tier;
import net.j40climb.mallet.edit.MalletPlanner.Settings;
import static net.j40climb.mallet.edit.Plan.*;

/** A shell above two wall-top clicks. Rotation runs clockwise from north along the ridge or uphill. */
public record Roof(Style style, int rise, int overhang, int rotation, int elevation) {
    public enum Style {
        GABLE, HIP, CONE, SHED, FLAT;

        public boolean rotates() { return this == GABLE || this == SHED; }
    }
    public record Footprint(Point first, Point second, Roof roof, boolean corners) {
        public Footprint(Point first, Point second, Roof roof) {
            this(first,second,roof,true);
        }

        public Footprint {
            // Older journals stored cones as center + edge. Normalize once, excluding overhang.
            if (!corners && roof.style() == Style.CONE) {
                int radius = Math.toIntExact(Math.round(Math.hypot((long) second.x() - first.x(),
                        (long) second.z() - first.z())));
                second = first.offset(radius,0,radius);
                first = first.offset(-radius,0,-radius);
            }
            corners = true;
        }
    }

    public static Roof defaults(Point first, Point second, int rotation) {
        int facing = Math.floorMod(rotation,4);
        return new Roof(Style.GABLE,defaultRise(first,second,facing,1),1,facing,0);
    }

    private static int defaultRise(Point first, Point second, int rotation, int overhang) {
        long span = rotation % 2 == 0 ? (long) first.x() - second.x() : (long) first.z() - second.z();
        return Math.clamp(Math.abs(span) / 2 + overhang,1,MAX_HEIGHT - 1);
    }

    public Roof adjust(String axis, int steps, Point first, Point second) {
        if (steps == 0) return this;
        return switch (axis) {
            case "style" -> {
                Style next = Style.values()[Math.floorMod((long) style.ordinal() + steps,Style.values().length)];
                if (style == next) yield this;
                int pitch = next == Style.FLAT ? 0 : style == Style.FLAT
                        ? defaultRise(first,second,rotation,overhang) : rise;
                yield new Roof(next,pitch,overhang,rotation,elevation);
            }
            case "rise" -> new Roof(style,Math.clamp((long) rise + steps,style == Style.FLAT ? 0 : 1,
                    MAX_HEIGHT - 1),overhang,rotation,elevation);
            case "overhang" -> new Roof(style,rise,Math.clamp((long) overhang + steps,0,
                    (int) Math.sqrt(MAX_CELLS / Math.PI)),rotation,elevation);
            case "rotation" -> style.rotates()
                    ? new Roof(style,rise,overhang,Math.floorMod((long) rotation + steps,4),elevation) : this;
            case "elevation" -> new Roof(style,rise,overhang,rotation,
                    Math.clamp((long) elevation + steps,1 - MAX_HEIGHT,MAX_HEIGHT - 1));
            default -> throw new IllegalArgumentException("Unknown roof adjustment");
        };
    }

    public MalletPlanner.Preview preview(Point first, Point second, String material, Tier tier,
                                         Predicate<Point> occupied) {
        Bounds bounds = bounds(first,second);
        if (bounds == null) return MalletPlanner.invalid("roof",Settings.DEFAULT,List.of(first,second),
                "Roof exceeds the preview bounds");
        Settings size = new Settings(bounds.width(),1,bounds.length(),rise,0,elevation,0);
        if (bounds.run() == 0 && style != Style.FLAT)
            return MalletPlanner.invalid("roof",size,List.of(first,second),"Widen the roof or increase overhang");
        Set<Point> shell = shell(bounds);
        if (shell.isEmpty()) return MalletPlanner.invalid("roof",size,List.of(first,second),
                "Roof exceeds " + MAX_CELLS + " blocks");
        return MalletPlanner.construction("roof",size,tier,shell,Piece.roof(new Footprint(first,second,this)),
                material,occupied,Map.of(),p -> 0);
    }

    /** Complete design before skipping existing blocks. Invalid or oversized designs have no cells. */
    public Set<Point> cells(Point first, Point second) {
        Bounds bounds = bounds(first,second);
        return bounds == null ? Set.of() : shell(bounds);
    }

    private record Bounds(Point origin, int xSpan, int zSpan, int width, int length, int run) {}

    private Bounds bounds(Point first, Point second) {
        if (style == null || rotation < 0 || rotation > 3 || rise < (style == Style.FLAT ? 0 : 1)
                || rise >= MAX_HEIGHT || overhang < 0 || Math.abs((long) elevation) >= MAX_HEIGHT) return null;
        long dx = (long) second.x() - first.x(), dz = (long) second.z() - first.z();
        long x = (long) Math.min(first.x(),second.x()) - overhang;
        long z = (long) Math.min(first.z(),second.z()) - overhang;
        long xs = Math.abs(dx) + 1 + 2L * overhang, zs = Math.abs(dz) + 1 + 2L * overhang;
        long y = (long) first.y() + 1 + elevation;
        // A disk occupies at least half its bounding square. Check the exact count during generation.
        if (xs > MAX_CELLS || zs > MAX_CELLS || xs * zs > (style == Style.CONE ? 2L : 1L) * MAX_CELLS
                || x < Integer.MIN_VALUE || x + xs - 1 > Integer.MAX_VALUE
                || z < Integer.MIN_VALUE || z + zs - 1 > Integer.MAX_VALUE
                || y < Integer.MIN_VALUE || y + rise > Integer.MAX_VALUE) return null;
        int width = (int) (rotation % 2 == 0 ? xs : zs);
        int length = (int) (rotation % 2 == 0 ? zs : xs);
        int run = switch (style) {
            case GABLE -> (width - 1) / 2;
            case HIP, CONE -> (Math.min(width,length) - 1) / 2;
            case SHED -> length - 1;
            case FLAT -> 0;
        };
        return new Bounds(new Point((int) x,(int) y,(int) z),(int) xs,(int) zs,width,length,run);
    }

    private Set<Point> shell(Bounds b) {
        if (b.run == 0 && style != Style.FLAT) return Set.of();
        var result = new LinkedHashSet<Point>();
        for (int x = 0; x < b.xSpan; x++) {
            for (int z = 0; z < b.zSpan; z++) {
                int edgeX = Math.min(x,b.xSpan - 1 - x), edgeZ = Math.min(z,b.zSpan - 1 - z);
                int step = switch (style) {
                    case GABLE -> rotation % 2 == 0 ? edgeX : edgeZ;
                    case HIP -> Math.min(edgeX,edgeZ);
                    case CONE -> coneStep(b,edgeX,edgeZ);
                    case SHED -> switch (rotation) {
                        case 0 -> b.run - z;
                        case 1 -> x;
                        case 2 -> z;
                        default -> b.run - x;
                    };
                    case FLAT -> Math.min(edgeX,edgeZ) == 0 ? 1 : 0;
                };
                if (step < 0) continue;
                // Adjacent columns differ by at most one step. Bridge only jumps taller than one block.
                int top = style == Style.FLAT ? step * rise : height(step,b.run);
                int bottom = style == Style.FLAT || step == 0 ? 0 : Math.min(top,height(step - 1,b.run) + 1);
                if (result.size() + top - bottom + 1 > MAX_CELLS) return Set.of();
                for (int y = bottom; y <= top; y++) result.add(b.origin.offset(x,y,z));
            }
        }
        return result;
    }

    // Mirror from the edges so even spans share two center cells. Scale both axes into
    // the shorter radius, keeping the half-block rounding margin of a circular cone.
    private static int coneStep(Bounds b, int edgeX, int edgeZ) {
        int rx = (b.xSpan - 1) / 2, rz = (b.zSpan - 1) / 2;
        double x = (rx - edgeX) * (b.run + 0.5) / (rx + 0.5);
        double z = (rz - edgeZ) * (b.run + 0.5) / (rz + 0.5);
        return b.run - (int) Math.round(Math.hypot(x,z));
    }

    private int height(int step, int run) {
        return (int) Math.round((double) rise * step / run);
    }
}
