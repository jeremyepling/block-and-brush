package net.j40climb.mallet.edit;

import net.j40climb.mallet.storage.Materials;

import java.util.*;
import net.j40climb.mallet.brush.BrushSettings;
import net.j40climb.mallet.brush.SurfacePaint;

import static net.j40climb.mallet.edit.Plan.*;
import static net.j40climb.mallet.edit.Journal.*;

/** One server-thread coordinator per dimension. All tools and replay directions use execute. */
public final class Engine {
    public interface World {
        String block(Point point);
        /** Compare the saved state without requiring an unrelated replacement to be editable. */
        default boolean matchesMember(Point point, String expected) { return block(point).equals(expected); }
        void validate(Plan plan);
        default void validateReplay(Plan plan) { validate(plan); }
        void set(Point point, String block);
        default SideEffects stage(Plan plan) { return SideEffects.NONE; }
        default void committed(Plan plan) {}
    }

    /** Live contents exist only for this transaction and are never part of the journal. */
    public interface SideEffects {
        SideEffects NONE = new SideEffects() {};
        default void beforeWrite() {}
        default void beforeSave() {}
        default void rollback() {}
    }

    public interface Store {
        Journal load();

        /** Atomically replace the journal. On failure, leave the previous snapshot intact. */
        void save(Journal next);
    }

    private final Store store;
    private Journal state;
    private final Map<Point, Cell> tags = new HashMap<>();
    private final Map<Piece, LinkedHashSet<Point>> byPiece = new HashMap<>();
    private boolean busy;
    private boolean faulted;

    public Engine(Store store) {
        this.store = store;
        state = store.load().pruneTreatments();
        for (Member member : state.members()) {
            if (tags.put(member.point(), member.cell()) != null) {
                throw new IllegalStateException("Conflicting structure records at " + member.point());
            }
            byPiece.computeIfAbsent(member.cell().piece(), ignored -> new LinkedHashSet<>()).add(member.point());
        }
    }

    public Cell read(World world, Point p) {
        return withMembership(p,world.block(p));
    }

    /** Attach saved metadata only when it matches the exact state just observed at this position. */
    public Cell withMembership(Point p, String block) {
        Cell tag = tags.get(p);
        return tag != null && tag.block().equals(block) ? tag : new Cell(block, null);
    }

    /** Untagged supports need not be materials that Block & Brush can encode or edit. */
    public Piece roofAt(World world, Point hit) {
        Cell tag = tags.get(hit);
        if (tag == null || tag.piece() == null || tag.piece().roof() == null) return null;
        return world.matchesMember(hit,tag.block()) ? tag.piece() : null;
    }

    public List<Point> members(World world, Point origin) {
        Piece piece = read(world, origin).piece();
        if (piece == null) return List.of(origin);
        return members(world, piece);
    }

    public List<Point> members(World world, Piece piece) {
        // A vanilla edit can punch a hole in the piece or replace a member with an unrelated block.
        return indexedMembers(piece).stream()
                .filter(p -> world.matchesMember(p,tags.get(p).block()))
                .toList();
    }

    /** Collect the current states once for structural planning and stale-draft checks. */
    public Map<Point,Cell> memberCells(World world, Piece piece) {
        var live = new LinkedHashMap<Point,Cell>();
        for (var p : indexedMembers(piece)) {
            Cell cell = tags.get(p);
            if (world.matchesMember(p,cell.block())) live.put(p,cell);
        }
        return Collections.unmodifiableMap(live);
    }

    Set<Point> indexedMembers(Piece piece) {
        var points = byPiece.get(piece);
        return points == null ? Set.of() : Collections.unmodifiableSet(points);
    }

    public void apply(UUID player, boolean creative, World world, Materials stock, Plan plan) {
        apply(player,creative,world,stock,plan,Map.of());
    }

    /** Extrusions and overlapping moves may read selected blocks they never write. */
    public void applySelected(UUID player, boolean creative, World world, Materials stock, Plan plan,
                              Map<Point,Cell> selected) {
        for (var entry : selected.entrySet()) {
            if (!read(world,entry.getKey()).equals(entry.getValue()))
                throw new IllegalStateException("Surface changed. Select again");
        }
        apply(player,creative,world,stock,plan);
    }

    public BrushSettings treatment(UUID id) { return state.treatments().get(id); }

    public void apply(UUID player, boolean creative, World world, Materials stock, Plan plan,
                      Map<UUID,BrushSettings> treatments) {
        apply(player, creative, world, stock, plan, treatments, null);
    }

    public void apply(UUID player, boolean creative, World world, Materials stock, Plan plan,
                      Map<UUID,BrushSettings> treatments, SurfacePaint paint) {
        execute(player, creative, world, stock, Action.APPLY, plan, treatments, paint);
    }

    /** Undo, redo and eviction decide which committed strokes are still eligible. */
    public SurfacePaint latestPaint(UUID player, java.util.function.Predicate<SurfacePaint> matches) {
        for (Entry entry : state.timeline(player).undo().reversed()) {
            if (entry.paint() != null && matches.test(entry.paint())) return entry.paint();
        }
        return null;
    }

    public void replay(UUID player, boolean creative, World world, Materials stock, boolean forward) {
        Entry entry = state.timeline(player).top(forward);
        if (creative != entry.creative()) throw new IllegalStateException(entry.creative()
                ? "Use a Creative tool or Creative mode for this edit"
                : "Use a regular tool in Survival for this edit");
        execute(player, creative, world, stock, forward ? Action.REDO : Action.UNDO,
                forward ? entry.plan() : entry.plan().inverse(), Map.of(), null);
    }

    private void execute(UUID player, boolean creative, World world, Materials stock, Action action, Plan plan,
                         Map<UUID,BrushSettings> treatments, SurfacePaint paint) {
        if (faulted || busy) throw new IllegalStateException("World edit unavailable");
        busy = true;
        try {
            for (Change change : plan.changes()) check(world, change);
            if (action == Action.APPLY) world.validate(plan);
            else world.validateReplay(plan);
            var geometry = new PieceGeometry(this::indexedMembers, p -> world.matchesMember(p,tags.get(p).block()));
            Journal next = state.advance(player, creative, action, plan, treatments, geometry, paint);
            Set<Point> stale = geometry.stale();
            // Only the engine decides whether to charge. A creative replay can never mint items.
            if (creative) {
                commit(world, plan, next, stale);
            } else {
                stock.exchange(plan.costs(), () -> commit(world, plan, next, stale));
            }
            world.committed(plan);
        } catch (Materials.RollbackFailure failure) {
            faulted = true;
            throw new IllegalStateException("Material recovery failed. Edits disabled for this dimension", failure);
        } finally {
            busy = false;
        }
    }

    private void commit(World world, Plan plan, Journal next, Set<Point> stale) {
        List<Change> attempted = new ArrayList<>();
        var effects = world.stage(plan);
        try {
            effects.beforeWrite();
            for (Change change : plan.changes()) {
                check(world, change);
                // Record before set: a provider can throw after changing a block.
                attempted.add(change);
                // A reshaped roof can retain blocks with new footprint metadata.
                if (!change.before().block().equals(change.after().block()))
                    world.set(change.point(), change.after().block());
            }
            for (Change change : attempted) {
                if (!world.matchesMember(change.point(), change.after().block())) {
                    throw new IllegalStateException("World rejected the change at " + change.point());
                }
            }
            effects.beforeSave();
            store.save(next);
        } catch (RuntimeException | Error failure) {
            // Restore the world while the material sources are still isolated. Then unwind the exchange.
            for (Change change : attempted.reversed()) {
                try {
                    if (!world.matchesMember(change.point(), change.before().block())) {
                        world.set(change.point(), change.before().block());
                    }
                    check(world, change);
                } catch (RuntimeException | Error rollback) {
                    faulted = true;
                    if (failure != rollback) failure.addSuppressed(rollback);
                }
            }
            try {
                effects.rollback();
            } catch (RuntimeException | Error rollback) {
                faulted = true;
                if (failure != rollback) failure.addSuppressed(rollback);
            }
            if (faulted) throw new IllegalStateException("World recovery failed. Edits disabled for this dimension", failure);
            throw failure;
        }
        state = next;
        stale.forEach(this::removeTag);
        // Journal.advance prepends changed cells in plan order. Preserve that order across reloads.
        for (Change change : attempted.reversed()) {
            Point point = change.point();
            removeTag(point);
            Cell after = change.after();
            if (after.piece() != null) {
                tags.put(point, after);
                byPiece.computeIfAbsent(after.piece(), ignored -> new LinkedHashSet<>()).addFirst(point);
            }
        }
    }

    private void removeTag(Point point) {
        Cell old = tags.remove(point);
        if (old == null) return;
        var points = byPiece.get(old.piece());
        points.remove(point);
        if (points.isEmpty()) byPiece.remove(old.piece());
    }

    private void check(World world, Change change) {
        String expected = change.before().block();
        if (!world.matchesMember(change.point(), expected)
                || !withMembership(change.point(),expected).equals(change.before())) {
            throw new IllegalStateException("Block or structure changed at " + change.point());
        }
    }
}
