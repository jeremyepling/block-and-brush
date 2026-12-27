package net.j40climb.mallet.brush;

import java.util.*;
import static net.j40climb.mallet.edit.Plan.*;

/** Bounded evidence for reopening a recent stroke. Never a selection or a source of world edits. */
public record SurfacePaint(BrushPreset preset, boolean box, List<Footprint> surfaces) {
    private static final int MAX_SURFACES = 8;
    private static final int SAMPLES = 24;

    public SurfacePaint {
        Objects.requireNonNull(preset);
        surfaces = List.copyOf(surfaces);
    }

    /** Only the reopened group is already painted. Explicitly added walls still receive the draft. */
    public record Recalled(BrushSettings settings, Point group) {
        public Optional<BrushSelection> targets(BrushSelection selection, BrushSettings draft) {
            if (!settings.equals(draft)) return Optional.of(selection);
            if (selection.groups().values().stream().allMatch(group::equals)) return Optional.empty();
            return selection.deselect(group);
        }
    }

    public record Mark(Point point, String block) {}

    public record Footprint(Point face, int size, List<Point> positions, List<Mark> painted) {
        public Footprint {
            positions = List.copyOf(positions);
            painted = List.copyOf(painted);
        }

        boolean matches(BrushSelection live) {
            int count = live.cells().size();
            if (count * 3 < size * 2 || size * 3 < count * 2) return false;
            int shared = 0;
            for (Point point : positions) if (face.equals(live.normals().get(point))) shared++;
            if (shared * 3 < positions.size() * 2) return false;
            // Sparse weathering can leave almost the whole wall untouched. Check the
            // actual paint separately so a bare replacement wall doesn't look familiar.
            int surviving = 0;
            for (Mark mark : painted) {
                Cell current = live.cells().get(mark.point());
                if (current != null && face.equals(live.normals().get(mark.point()))
                        && current.block().equals(mark.block())) surviving++;
            }
            return surviving > 0 && surviving * 2 >= painted.size();
        }
    }

    public boolean matches(BrushSelection selection, boolean boxes) {
        return boxes == box && surfaces.stream().anyMatch(surface -> surface.matches(selection));
    }

    /** Record each added surface separately, even when just the sill or base was painted. */
    public static SurfacePaint capture(BrushPreset preset, BrushSelection selection, boolean box, List<Change> changes) {
        var painted = new LinkedHashMap<Point,List<Mark>>();
        for (Change change : changes) {
            Point group = selection.groups().get(change.point());
            if (group == null || painted.size() >= MAX_SURFACES && !painted.containsKey(group)) continue;
            painted.computeIfAbsent(group, key -> new ArrayList<>()).add(new Mark(change.point(), change.after().block()));
        }
        var positions = new HashMap<Point,List<Point>>();
        selection.groups().forEach((point, group) -> {
            if (painted.containsKey(group)) positions.computeIfAbsent(group, key -> new ArrayList<>()).add(point);
        });
        var surfaces = new ArrayList<Footprint>();
        painted.forEach((group, marks) -> {
            var points = positions.get(group);
            surfaces.add(new Footprint(selection.normals().get(points.getFirst()), points.size(), sample(points), sample(marks)));
        });
        return new SurfacePaint(preset, box, surfaces);
    }

    private static <T> List<T> sample(List<T> values) {
        if (values.size() <= SAMPLES) return List.copyOf(values);
        var result = new ArrayList<T>(SAMPLES);
        for (int i = 0; i < SAMPLES; i++) result.add(values.get(i * (values.size() - 1) / (SAMPLES - 1)));
        return List.copyOf(result);
    }
}
