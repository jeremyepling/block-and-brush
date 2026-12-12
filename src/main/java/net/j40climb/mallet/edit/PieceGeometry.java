package net.j40climb.mallet.edit;

import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.function.Function;

import static net.j40climb.mallet.edit.Plan.*;

/** Changed cells are already checked exactly. The rest of each piece must match in either replay direction. */
final class PieceGeometry {
    private PieceGeometry() {}

    private static final Comparator<Point> ORDER = Comparator.comparingInt(Point::x)
            .thenComparingInt(Point::y).thenComparingInt(Point::z);

    static String capture(Plan plan, Function<Piece, Set<Point>> members) {
        var pieces = new LinkedHashSet<Piece>();
        var changed = new HashSet<Point>();
        for (Change change : plan.changes()) {
            changed.add(change.point());
            if (change.before().piece() != null) pieces.add(change.before().piece());
            if (change.after().piece() != null) pieces.add(change.after().piece());
        }
        if (pieces.isEmpty()) return null;

        // Always use the original plan's piece order. Journal order can change after a paint or undo.
        MessageDigest hash;
        try {
            hash = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError(e);
        }
        var buffer = ByteBuffer.allocate(12);
        for (Piece piece : pieces) {
            var rest = members.apply(piece).stream().filter(p -> !changed.contains(p)).sorted(ORDER).toList();
            hash.update(buffer.clear().putInt(rest.size()).flip());
            for (Point p : rest) {
                hash.update(buffer.clear().putInt(p.x()).putInt(p.y()).putInt(p.z()).flip());
            }
        }
        return HexFormat.of().formatHex(hash.digest());
    }

    static void verify(Journal.Entry entry, Journal.Timeline timeline, Function<Piece, Set<Point>> members) {
        Plan plan = entry.plan();
        String expected = entry.geometry();
        if (expected == null) {
            // Older schema 1 entries have no geometry. Paint and untagged cells cannot split a piece.
            if (plan.changes().stream().allMatch(c -> Objects.equals(c.before().piece(), c.after().piece()))) return;
            expected = capture(plan, piece -> legacyMembers(piece, entry, timeline));
        }
        if (!expected.equals(capture(plan, members))) {
            throw new IllegalStateException("A later edit changed this piece");
        }
    }

    /** Reconstruct pre-guard structural history only when its original build is still available. */
    private static Set<Point> legacyMembers(Piece piece, Journal.Entry target, Journal.Timeline timeline) {
        var points = new HashSet<Point>();
        boolean built = false;
        for (Journal.Entry entry : timeline.undo()) {
            if (entry == target) break;
            for (Change change : entry.plan().changes()) {
                if (piece.equals(change.before().piece())) points.remove(change.point());
                if (piece.equals(change.after().piece())) {
                    if (!entry.plan().operation().equals("edit") && change.before().piece() == null) built = true;
                    points.add(change.point());
                }
            }
        }
        if (!built && target.plan().changes().stream().anyMatch(c -> piece.equals(c.before().piece()))) {
            throw new IllegalStateException("Cannot verify the original shape of this older edit");
        }
        return points;
    }
}
