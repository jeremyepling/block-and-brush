package net.j40climb.mallet.edit;

import java.util.*;
import static net.j40climb.mallet.edit.Plan.*;

/** One dimension, separate timelines per player. Membership outlives history eviction. */
public record Journal(int schema, List<Member> members, Map<UUID,Timeline> timelines) {
    public record Member(Point point, Cell cell) {
        public Member {
            Objects.requireNonNull(point);
            Objects.requireNonNull(cell.piece());
        }
    }
    public record Entry(boolean creative, Plan plan) {
        public Entry { Objects.requireNonNull(plan); }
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
            while (past.size() > 100 || blocks > 16384) blocks -= past.removeFirst().plan.changes().size();
            return new Timeline(List.copyOf(past), List.copyOf(future));
        }
    }
    public enum Action { APPLY, UNDO, REDO }
    public Journal {
        if (schema != 1) throw new IllegalArgumentException("Unknown journal version");
        members = List.copyOf(members);
        timelines = Map.copyOf(timelines);
    }
    public Journal() { this(1, List.of(), Map.of()); }
    Timeline timeline(UUID player) { return timelines.getOrDefault(player,new Timeline()); }

    Journal advance(UUID player, boolean creative, Action action, Plan executed) {
        var edits = new HashMap<>(timelines);
        edits.put(player, timeline(player).advance(action, new Entry(creative,executed)));
        var changed = new HashSet<Point>();
        var result = new ArrayList<Member>();
        for (var c : executed.changes()) {
            changed.add(c.point());
            if (c.after().piece() != null) result.add(new Member(c.point(), c.after()));
        }
        for (var m : members) if (!changed.contains(m.point())) result.add(m);
        return new Journal(schema, result, edits);
    }
}
