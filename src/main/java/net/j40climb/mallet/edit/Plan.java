package net.j40climb.mallet.edit;

import net.j40climb.mallet.Tool.Tier;
import java.util.*;

/** The exact preview, payment and replay unit. Only reversible one-item block states enter here. */
public record Plan(String operation, List<Change> changes) {
    public enum Role { WALL, ROOF, FLOOR, DETAIL, VEGETATION }
    public record Piece(UUID id, Role role) {
        public Piece { Objects.requireNonNull(id); Objects.requireNonNull(role); }
        public static Piece create(Role role) { return new Piece(UUID.randomUUID(), role); }
    }
    public record Point(int x, int y, int z) {
        public Point offset(int dx, int dy, int dz) { return new Point(x+dx, y+dy, z+dz); }
    }
    public static final String AIR = "minecraft:air";
    /** The inventory trades items. A state-only change, such as turning a stair, costs nothing. */
    public static String item(String block) {
        int properties = block.indexOf('[');
        return properties < 0 ? block : block.substring(0, properties);
    }
    public record Cell(String block, Piece piece) {
        public Cell {
            Objects.requireNonNull(block);
            if (AIR.equals(block) && piece != null) throw new IllegalArgumentException("Tagged air");
        }
        public Cell painted(String material) { return new Cell(material, piece); }
    }
    public static final Cell EMPTY = new Cell(AIR, null);
    public record Change(Point point, Cell before, Cell after) {
        public Change {
            Objects.requireNonNull(point);
            Objects.requireNonNull(before);
            Objects.requireNonNull(after);
            if (before.block.equals(after.block)) throw new IllegalArgumentException("Unchanged block");
        }
        Change reversed() { return new Change(point, after, before); }
    }
    public Plan {
        Objects.requireNonNull(operation);
        changes = List.copyOf(changes);
        if (changes.isEmpty()) throw new IllegalStateException("Nothing to change");
        Tier.MASTERWORK.check(changes.size());
        var seen = new HashSet<Point>();
        for (var c : changes) if (!seen.add(c.point)) throw new IllegalArgumentException("Duplicate position");
    }
    public Plan inverse() {
        return new Plan(operation, changes.reversed().stream().map(Change::reversed).toList());
    }
    public Map<String,Integer> costs() {
        var result = new TreeMap<String,Integer>();
        for (var c : changes) {
            result.merge(item(c.after.block), 1, Integer::sum);
            result.merge(item(c.before.block), -1, Integer::sum);
        }
        result.remove(AIR);
        result.values().removeIf(n -> n == 0);
        return Collections.unmodifiableMap(result);
    }
}
