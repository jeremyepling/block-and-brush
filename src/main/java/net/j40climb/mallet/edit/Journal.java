package net.j40climb.mallet.edit;

import java.util.*;
import net.j40climb.mallet.brush.BrushSettings;
import net.j40climb.mallet.brush.SurfacePaint;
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
    public record Entry(boolean creative, Plan plan, List<Treatment> strokes, String geometry, SurfacePaint paint) {
        // Older schema 1 entries and non-brush edits have no surface recall data.
        public Entry(boolean creative, Plan plan, List<Treatment> strokes, String geometry) {
            this(creative, plan, strokes, geometry, null);
        }
        public Entry {
            Objects.requireNonNull(plan);
            strokes = strokes == null ? List.of() : List.copyOf(strokes);
        }
    }
    public record Timeline(List<Entry> undo, List<Entry> redo) {
        public Timeline { undo = List.copyOf(undo); redo = List.copyOf(redo); }
        public Timeline() { this(List.of(), List.of()); }
        int size() { return undo.size() + redo.size(); }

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
                    PieceGeometry geometry, SurfacePaint paint) {
        var edits = new HashMap<>(timelines);
        var memory = new HashMap<>(treatments);
        Timeline previous = timeline(player);
        Entry entry;
        if (action == Action.APPLY) {
            var strokes = new ArrayList<Treatment>();
            updates.forEach((id,treatment) -> strokes.add(new Treatment(id,memory.get(id),treatment)));
            entry = new Entry(creative, executed, strokes, geometry.capture(executed), paint);
        } else {
            entry = previous.top(action == Action.REDO);
            geometry.verify(entry, previous);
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
        Timeline current = previous.advance(action, entry);
        edits.put(player, current);
        boolean discarded = current.size() < previous.size() + (action == Action.APPLY ? 1 : 0);
        var changed = HashMap.<Point,Cell>newHashMap(executed.changes().size());
        var stale = geometry.stale();
        var result = new ArrayList<Member>(members.size());
        for (var c : executed.changes()) {
            changed.put(c.point(),c.before());
            if (c.after().piece() != null) result.add(new Member(c.point(), c.after()));
        }
        for (var m : members) {
            Cell before = changed.get(m.point());
            if (before == null) {
                if (!stale.contains(m.point())) result.add(m);
            } else if (before.piece() == null) {
                // An external replacement lost its tag before the plan was captured. Other
                // affected pieces are still referenced by this transaction's history entry.
                discarded = true;
            }
        }
        var next = new Journal(schema, result, edits, memory);
        return discarded ? next.pruneTreatments() : next;
    }

    /** Also clean up orphans from older saves on open. Only a later successful edit persists cleanup. */
    Journal pruneTreatments() {
        if (treatments.isEmpty()) return this;
        var orphans = new HashSet<>(treatments.keySet());
        for (Member member : members) {
            orphans.remove(member.cell().piece().id());
            if (orphans.isEmpty()) return this;
        }
        // An offline player's undo or redo may still restore a removed roof or compare its settings.
        for (Timeline timeline : timelines.values()) {
            for (var stack : List.of(timeline.undo(),timeline.redo())) {
                for (Entry entry : stack) {
                    for (Treatment stroke : entry.strokes()) orphans.remove(stroke.id());
                    for (Change change : entry.plan().changes()) {
                        if (change.before().piece() != null) orphans.remove(change.before().piece().id());
                        if (change.after().piece() != null) orphans.remove(change.after().piece().id());
                    }
                    if (orphans.isEmpty()) return this;
                }
            }
        }
        var retained = new HashMap<>(treatments);
        retained.keySet().removeAll(orphans);
        return new Journal(schema,members,timelines,retained);
    }
}
