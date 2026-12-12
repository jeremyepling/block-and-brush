package net.j40climb.mallet.edit;

import java.util.*;
import java.util.function.Function;
import net.j40climb.mallet.Tool.Tier;
import static net.j40climb.mallet.edit.Plan.*;

/** Pure shape and brush algorithms. Callers choose the piece and seed exactly once per stroke. */
public final class Planner {
    private Planner() {}

    public static Plan build(String mode, Point anchor, int dx, int dz, String block,
                             Function<Point,Cell> read) {
        return build(mode, anchor, dx, dz, block, Tier.BASIC, read);
    }

    public static Plan build(String mode, Point anchor, int dx, int dz, String block,
                             Tier tier, Function<Point,Cell> read) {
        checkFacing(dx, dz);
        Role role = switch (mode) {
            case "wall" -> Role.WALL;
            case "roof" -> Role.ROOF;
            case "floor" -> Role.FLOOR;
            case "single" -> Role.DETAIL;
            case "grow" -> Role.VEGETATION;
            default -> throw new IllegalArgumentException("Unknown build operation");
        };
        var piece = Piece.create(role);
        var result = new ArrayList<Change>();
        int width = switch (role) {
            case DETAIL -> 1;
            case VEGETATION -> tier.gardenWidth;
            default -> tier.width;
        };
        int half = width / 2;
        int depth = role == Role.WALL ? 1 : width;
        int height = role == Role.WALL ? tier.wallHeight : 1;
        for (int i=-half; i<=half; i++) {
            int rise = role == Role.ROOF ? half-Math.abs(i) : 0;
            for (int j=0; j<depth; j++) for (int k=0; k<height; k++) {
                Point p = anchor.offset(-dz*i+dx*j, rise+k, dx*i+dz*j);
                if (!read.apply(p).equals(EMPTY)) throw new IllegalStateException("Blocked at " + p);
                result.add(new Change(p, EMPTY, new Cell(block, piece)));
            }
        }
        return new Plan(mode, result);
    }

    public static Plan cut(Point start, int dx, int dz, boolean opening, Function<Point,Cell> read) {
        if (opening) checkFacing(dx, dz);
        var result = new ArrayList<Change>();
        Cell first = read.apply(start);
        if (first.equals(EMPTY)) throw new IllegalStateException("Aim at a block");
        for (int i=opening ? -1 : 0; i<=(opening ? 1 : 0); i++) {
            for (int j=0; j<(opening ? 2 : 1); j++) {
                Point p = start.offset(-dz*i,j,dx*i);
                Cell cell = read.apply(p);
                if (!Objects.equals(first.piece(), cell.piece()) || cell.equals(EMPTY))
                    throw new IllegalStateException("Opening crosses a piece boundary");
                result.add(new Change(p,cell,EMPTY));
            }
        }
        return new Plan(opening ? "opening" : "break", result);
    }

    private static void checkFacing(int dx, int dz) {
        if (Math.abs(dx) + Math.abs(dz) != 1) throw new IllegalStateException("Choose a horizontal facing");
    }

    public static Plan paint(String style, Point start, Collection<Point> members, String block,
                             long seed, Function<Point,Cell> read) {
        var changes = new ArrayList<Change>();
        var piece = read.apply(start).piece();
        var targets = piece == null || style.equals("single") ? List.of(start) : members;
        int base = targets.stream().mapToInt(Point::y).min()
                .orElseThrow(() -> new IllegalStateException("Structure changed"));
        for (Point p : targets) {
            var cell = read.apply(p);
            if (!Objects.equals(piece,cell.piece()) || cell.equals(EMPTY))
                throw new IllegalStateException("Structure changed");
            // Two-block patches are stable across iteration order and across negative coordinates.
            long patch = Objects.hash(seed, Math.floorDiv(p.x(),2), Math.floorDiv(p.y(),2), Math.floorDiv(p.z(),2));
            double amount = switch (style) {
                case "paint", "single" -> 1;
                case "texture" -> 0.45;
                case "weather" -> piece != null && piece.role() == Role.ROOF
                        ? (p.y() == base ? 1 : 0.15) : 0.85 / (1+p.y()-base);
                default -> throw new IllegalArgumentException("Unknown brush style");
            };
            if (!cell.block().equals(block) && new SplittableRandom(patch).nextDouble() < amount)
                changes.add(new Change(p, cell, cell.painted(block)));
        }
        return new Plan(style, changes);
    }
}
