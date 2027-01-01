package net.j40climb.mallet.edit;

import java.util.*;

/** The exact preview, payment and replay unit. Only reversible one-item block states enter here. */
public record Plan(String operation, List<Change> changes) {
    // A transaction must fit in a single preview and reversible history entry.
    public static final int MAX_CELLS = 32_768;
    public static final int MAX_HEIGHT = 4096; // signed 12-bit BlockPos Y span
    public static void checkSize(int changes) {
        if (changes > MAX_CELLS) throw new IllegalStateException("Too many blocks for one preview (" + MAX_CELLS + ")");
    }

    public enum Role {
        WALL, ROOF, FLOOR, DETAIL, VEGETATION, LINE, CIRCLE;
        public boolean layered() { return this == LINE || this == CIRCLE; }
    }
    public record Piece(UUID id, Role role, Roof.Footprint roof) {
        // Older journals have no roof parameters. Their gables still use shape inference.
        public Piece(UUID id, Role role) { this(id,role,null); }
        public Piece {
            Objects.requireNonNull(id);
            Objects.requireNonNull(role);
            if (roof != null && role != Role.ROOF) throw new IllegalArgumentException("Expected a roof");
        }
        public static Piece roof(Roof.Footprint roof) { return new Piece(UUID.randomUUID(), Role.ROOF, roof); }
        public static Piece create(Role role) { return new Piece(UUID.randomUUID(), role); }
    }
    public record Point(int x, int y, int z) {
        public Point offset(int dx, int dy, int dz) { return new Point(x+dx, y+dy, z+dz); }

        // The record default hashes (x,y+1,z-31) exactly like (x,y,z). On a wall this
        // also clusters adjacent keys into long probe chains in Map.copyOf and Set.copyOf.
        @Override public int hashCode() {
            int h = x * 0x9e3779b9 + y * 0x85ebca6b + z * 0xc2b2ae35;
            h = (h ^ h >>> 16) * 0x7feb352d;
            return h ^ h >>> 15;
        }
    }
    public static final String AIR = "minecraft:air";
    /** History-only cover, including water. Keep the original plant prefix for existing journals. */
    public static final String PLANT = "@plant/";
    /** The inventory trades items. A state-only change, such as turning a stair, costs nothing. */
    public static String item(String block) {
        int properties = block.indexOf('[');
        return properties < 0 ? block : block.substring(0, properties);
    }
    /** Vertical offset from this column's original path. Older journals default to layer zero. */
    public record Cell(String block, Piece piece, int lineLayer) {
        public Cell(String block, Piece piece) { this(block,piece,0); }
        public Cell {
            Objects.requireNonNull(block);
            if (AIR.equals(block) && piece != null) throw new IllegalArgumentException("Tagged air");
            if (lineLayer < 0 || lineLayer >= MAX_HEIGHT
                    || lineLayer != 0 && (piece == null || !piece.role().layered()))
                throw new IllegalArgumentException("Invalid line layer");
        }
        public Cell painted(String material) { return new Cell(material,piece,lineLayer); }
        public Cell roofsOnly() {
            return piece == null || piece.role() == Role.ROOF ? this : new Cell(block,null);
        }
    }
    public static final Cell EMPTY = new Cell(AIR, null);
    public record Change(Point point, Cell before, Cell after) {
        public Change {
            Objects.requireNonNull(point);
            Objects.requireNonNull(before);
            Objects.requireNonNull(after);
            // Overlapping translations may exchange identical materials with different
            // ownership or layer tags. Engine commits those tags without a world write.
            // A Move may also guard an identical destination. Validate this with the operation below.
        }
        Change reversed() { return new Change(point, after, before); }
    }
    public Plan {
        Objects.requireNonNull(operation);
        changes = List.copyOf(changes);
        if (changes.isEmpty()) throw new IllegalStateException("Nothing to change");
        checkSize(changes.size());
        var seen = new HashSet<Point>();
        boolean modified = false;
        for (var c : changes) {
            if (!seen.add(c.point)) throw new IllegalArgumentException("Duplicate position");
            if (!c.before.equals(c.after)) modified = true;
            else if (!operation.equals("move") || c.before.equals(EMPTY))
                throw new IllegalArgumentException("Unchanged block");
        }
        if (!modified) throw new IllegalStateException("Nothing to change");
    }
    /** Apply to new player edits only. Before cells and historical plans must replay exactly. */
    public Plan roofsOnly() {
        if (changes.stream().noneMatch(c -> c.after.piece != null && c.after.piece.role() != Role.ROOF))
            return this;
        var result = new ArrayList<Change>(changes.size());
        for (Change change : changes) {
            Cell after = change.after.roofsOnly();
            // An identical Move destination still guards the displaced block and its refund.
            if (after == change.after) result.add(change);
            else if (operation.equals("move") || !after.equals(change.before))
                result.add(new Change(change.point,change.before,after));
        }
        return new Plan(operation,result);
    }

    public Plan inverse() {
        return new Plan(operation, changes.reversed().stream().map(Change::reversed).toList());
    }
    // A path is shaped dirt. Undo returns dirt, never an unobtainable path item.
    private static String payment(String state) {
        if (state.startsWith(PLANT)) return AIR;
        return state.equals("minecraft:dirt_path") ? "minecraft:dirt" : item(state);
    }
    public Map<String,Integer> costs() {
        var result = new TreeMap<String,Integer>();
        for (var c : changes) {
            result.merge(payment(c.after.block), 1, Integer::sum);
            result.merge(payment(c.before.block), -1, Integer::sum);
        }
        result.remove(AIR);
        result.values().removeIf(n -> n == 0);
        return Collections.unmodifiableMap(result);
    }
}
