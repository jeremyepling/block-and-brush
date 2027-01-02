package net.j40climb.mallet.edit;

import java.util.*;
import java.util.function.Predicate;
import static net.j40climb.mallet.edit.Plan.*;
import net.j40climb.mallet.edit.MalletPlanner.Preview;
import net.j40climb.mallet.edit.MalletPlanner.Settings;

/** Match roof materials by depth from the top of each column, including deliberate holes. */
public final class RoofEdit {
    private RoofEdit() {}

    private record Column(int x, int z) {
        Column(Point p) { this(p.x(),p.z()); }
    }

    private static Map<Column,Integer> tops(Collection<Point> cells) {
        var tops = new HashMap<Column,Integer>();
        for (Point p : cells) tops.merge(new Column(p),p.y(),Math::max);
        return tops;
    }

    public static Preview preview(Piece piece, Map<Point,Cell> original, Roof next, Predicate<Point> occupied) {
        var old = piece.roof();
        var first = old.first();
        var second = old.second();
        var shell = next.cells(first,second);
        if (shell.isEmpty()) return MalletPlanner.invalid("roof",Settings.DEFAULT,List.of(first,second),
                "Widen the roof or reduce its size");
        var x = shell.stream().mapToInt(Point::x).summaryStatistics();
        var z = shell.stream().mapToInt(Point::z).summaryStatistics();
        int w = x.getMax()-x.getMin()+1, l = z.getMax()-z.getMin()+1;
        var size = new Settings(next.rotation()%2 == 0 ? w : l,1,next.rotation()%2 == 0 ? l : w,
                next.rise(),0,next.elevation(),0);
        if (old.roof().equals(next))
            return new Preview("roof",size,original.keySet(),Set.of(),Set.of(),Map.of(),Map.of(),null,"Nothing to change");

        var previous = old.roof().cells(first,second);
        var oldTop = tops(previous);
        var newTop = tops(shell);
        var updated = new Piece(piece.id(),Role.ROOF,new Roof.Footprint(first,second,next));
        String fill = MalletPlanner.dominant(original.values());
        var target = new LinkedHashMap<Point,Cell>();
        var blocked = new LinkedHashSet<Point>();
        var placements = new LinkedHashMap<Point,String>();
        for (var p : shell) {
            var col = new Column(p);
            Integer top = oldTop.get(col);
            Point source = top == null ? null : p.offset(0,top-newTop.get(col),0);
            Cell retained = source == null ? null : original.get(source);
            if (retained == null && source != null && previous.contains(source)) continue;
            String material = retained == null ? fill : retained.block();
            if (material == null) return MalletPlanner.invalid("roof",size,List.of(p),"No full block to extend");
            if (!original.containsKey(p) && occupied.test(p)) {
                blocked.add(p);
                continue;
            }
            target.put(p,new Cell(material,updated));
        }
        var footprint = new LinkedHashSet<>(target.keySet());
        footprint.addAll(blocked);
        if (footprint.isEmpty()) return MalletPlanner.invalid("roof",size,original.keySet(),"Roof would be empty");
        var removed = new LinkedHashSet<>(original.keySet());
        removed.removeAll(target.keySet());
        if (target.size()+removed.size() > MAX_CELLS)
            return MalletPlanner.invalid("roof",size,List.of(first,second),"Edit exceeds the preview bounds");
        var changes = new ArrayList<Change>();
        for (Point p : removed) changes.add(new Change(p,original.get(p),EMPTY));
        target.forEach((p,cell) -> {
            var before = original.getOrDefault(p,EMPTY);
            changes.add(new Change(p,before,cell));
            if (!before.block().equals(cell.block())) placements.put(p,cell.block());
        });
        // If every new destination is occupied, don't tear off the old roof or retag its survivors.
        if (!blocked.isEmpty() && placements.isEmpty())
            return new Preview("roof",size,footprint,Set.of(),blocked,Map.of(),Map.of(),null,"All destinations occupied");
        var plan = new Plan("edit",changes);
        return new Preview("roof",size,footprint,removed,blocked,placements,plan.costs(),plan,"");
    }
}
