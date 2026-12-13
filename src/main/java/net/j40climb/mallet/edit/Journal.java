package net.j40climb.mallet.edit;

import java.util.*;
import java.util.function.Function;
import net.j40climb.mallet.brush.BrushSettings;
import static net.j40climb.mallet.edit.Plan.*;

/** One dimension, separate timelines per player. Membership outlives history eviction. */
public record Journal(int schema, List<Member> members, Map<UUID,Timeline> timelines,
                      Map<UUID,BrushSettings> treatments) {
    public record Member(Point point, Cell cell) {
        public Member {
            Objects.requireNonNull(point);
            Objects.requireNonNull(cell.piece());
        }
    }
    public record Treatment(UUID id, BrushSettings before, BrushSettings after) {
        public Treatment { Objects.requireNonNull(id); Objects.requireNonNull(after); }
    }
    public record Entry(boolean creative, Plan plan, List<Treatment> strokes, String geometry) {
        public Entry {
            Objects.requireNonNull(plan);
            strokes = strokes == null ? List.of() : List.copyOf(strokes);
        }
    }
    public record Timeline(List<Entry> undo, List<Entry> redo) {
        public Timeline { undo = List.copyOf(undo); redo = List.copyOf(redo); }
        public Timeline() { this(List.of(), List.of()); }

        public Entry top(boolean forward) {
            var stack = forward ? redo : undo;
            if (stack.isEmpty()) throw new IllegalStateException(forward ? "Nothing to redo" : "Nothing to undo");
            return stack.getLast();
        }

        Timeline advance(Action action, Entry entry) {
            var past = new ArrayDeque<>(undo);
            var future = new ArrayDeque<>(redo);
            switch (action) {
                case APPLY -> { past.addLast(entry); future.clear(); }
                case UNDO -> future.addLast(past.removeLast());
                case REDO -> past.addLast(future.removeLast());
            }
            int blocks = past.stream().mapToInt(e -> e.plan.changes().size()).sum();
            while (past.size() > 100 || blocks > MAX_CELLS) blocks -= past.removeFirst().plan.changes().size();
            return new Timeline(List.copyOf(past), List.copyOf(future));
        }
    }
    public enum Action { APPLY, UNDO, REDO }
    public Journal {
        if (schema != 1) throw new IllegalArgumentException("Unknown journal version");
        members = List.copyOf(members);
        timelines = Map.copyOf(timelines);
        // Schema 1 journals written before brush treatments omit these fields.
        treatments = treatments == null ? Map.of() : Map.copyOf(treatments);
    }
    public Journal() { this(1, List.of(), Map.of(), Map.of()); }
    Timeline timeline(UUID player) { return timelines.getOrDefault(player,new Timeline()); }

    Journal advance(UUID player, boolean creative, Action action, Plan executed, Map<UUID,BrushSettings> updates,
                    Function<Piece, Set<Point>> indexedMembers) {
        var edits = new HashMap<>(timelines);
        var memory = new HashMap<>(treatments);
        Entry entry;
        if (action == Action.APPLY) {
            var strokes = new ArrayList<Treatment>();
            updates.forEach((id,treatment) -> strokes.add(new Treatment(id,memory.get(id),treatment)));
            entry = new Entry(creative, executed, strokes, PieceGeometry.capture(executed, indexedMembers));
        } else {
            entry = timeline(player).top(action == Action.REDO);
            PieceGeometry.verify(entry, timeline(player), indexedMembers);
        }
        for (Treatment stroke : entry.strokes()) {
            boolean back = action == Action.UNDO;
            BrushSettings expected = back ? stroke.after() : stroke.before();
            if (!Objects.equals(memory.get(stroke.id()), expected))
                throw new IllegalStateException("A later treatment changed this piece");
            BrushSettings next = back ? stroke.before() : stroke.after();
            if (next == null) memory.remove(stroke.id());
            else memory.put(stroke.id(),next);
        }
        edits.put(player, timeline(player).advance(action, entry));
        var changed = new HashSet<Point>();
        var result = new ArrayList<Member>();
        for (var c : executed.changes()) {
            changed.add(c.point());
            if (c.after().piece() != null) result.add(new Member(c.point(), c.after()));
        }
        for (var m : members) if (!changed.contains(m.point())) result.add(m);
        return new Journal(schema, result, edits, memory);
    }
}
