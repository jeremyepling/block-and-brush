package net.j40climb.mallet.brush;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.j40climb.mallet.brush.PaletteBuilder.Style;
import net.j40climb.mallet.brush.Pigments.Faces;
import net.j40climb.mallet.edit.Plan.Cell;
import net.j40climb.mallet.edit.Plan.Point;

/** Read-only Creative palette studies. No registry, world, player or rendering required. */
public final class PaintInsightsV1 {
    private PaintInsightsV1() {}

    public record Shade(String id, String shape, int rgb, double lightness, double a, double b,
                        boolean textureKnown, boolean passesQuietFilter, double motif) {}

    /** Indices refer to the input row. Positive lightnessChange means the second face is lighter. */
    public record Pair(int first, int second, double lightnessChange, double tintDistance, double distance,
                       double textureDistance, boolean sameTexture, boolean sameShade, boolean sameShape,
                       boolean subtleNeighbor, boolean naturalSpan, boolean valueAccent) {}

    /** A native Paintbrush alternative with the first input face pinned. */
    public record Alternative(String style, List<String> row) {
        public Alternative { row = List.copyOf(row); }
    }

    public record Study(String pattern, boolean catalogOnly, List<Shade> shades, List<Pair> pairs,
                        List<List<Integer>> subtleGroups, List<Alternative> alternatives) {
        public Study {
            shades = List.copyOf(shades);
            pairs = List.copyOf(pairs);
            subtleGroups = subtleGroups.stream().map(List::copyOf).toList();
            alternatives = List.copyOf(alternatives);
        }
    }

    public static List<String> patterns() {
        return BrushSettings.PATTERNS.stream().sorted().toList();
    }

    private static void validateFace(String id, Faces faces) {
        // The offline catalog has no registry of arbitrary facing properties. Its only
        // alternate projection is bark on a log or stem. Do not silently use a base tone.
        String item = Pigments.swatch(id);
        boolean projected = id.contains("[") && !(Pigments.log(item) && id.contains("[axis="));
        boolean known = Pigments.paintable(id, true) || faces != Pigments.CATALOG_FACES
                && faces.materials(true, BrushSettings.Shape.ALL).contains(item);
        if (!known || !faces.included(id) || faces.tone(id) == null
                || (projected && !faces.variants(item, id).contains(id)
                    && !faces.automaticVariants(item, id).contains(id)))
            throw new IllegalArgumentException("Unknown paint face " + id);
    }

    public static Study analyze(List<String> row, String pattern, int seed) {
        return analyze(row, pattern, seed, Pigments.CATALOG_FACES);
    }

    /** Supply the client's measured faces to include texture and resource pack differences.
     * Catalog texture metrics are unknown. The rows are suggestions, never a placement authorization. */
    public static Study analyze(List<String> row, String pattern, int seed, Faces faces) {
        var ids = BrushSettings.checkedMix(row);
        if (!BrushSettings.PATTERNS.contains(pattern)) throw new IllegalArgumentException("Unknown paint pattern");
        var shades = new ArrayList<Shade>();
        var profiles = new ArrayList<PaletteAffinity>();
        for (String id : ids) {
            validateFace(id, faces);
            var color = Style.SUBTLE.matchingTone(id, faces);
            var texture = faces.texture(id);
            profiles.add(new PaletteAffinity(color, texture));
            shades.add(new Shade(id, Pigments.shape(id).name(), color.rgb(), color.l(), color.a(), color.b(),
                    texture != Pigments.Texture.NONE, texture.quiet(color), texture.motif()));
        }
        var pairs = new ArrayList<Pair>();
        for (int i = 0; i < ids.size(); i++) {
            for (int j = i + 1; j < ids.size(); j++) {
                var x = profiles.get(i);
                var y = profiles.get(j);
                var a = x.tone();
                var b = y.tone();
                double distance = ColorMatch.distance(a, b);
                boolean sameShape = shades.get(i).shape().equals(shades.get(j).shape());
                pairs.add(new Pair(i, j, b.l() - a.l(), ColorMatch.tint(a, b), distance,
                        Math.hypot(x.texture().distance(y.texture()), x.texture().structure(y.texture())),
                        faces.textureKey(ids.get(i)).equals(faces.textureKey(ids.get(j))),
                        distance < SurfacePalette.SAME_SHADE, sameShape,
                        sameShape && x.withinSpan(y, false) && x.adjacent(y)
                            && shades.get(i).passesQuietFilter() && shades.get(j).passesQuietFilter(),
                        x.withinSpan(y, true), x.accent(y)));
            }
        }
        var alternatives = new ArrayList<Alternative>();
        for (Style style : Style.options(pattern)) {
            var roll = PaletteBuilder.anchored(BrushSettings.DEFAULT_MIX_SIZE, Map.of(0, ids.getFirst()),
                    Set.of(), true, faces, style);
            alternatives.add(new Alternative(style.name(), roll.apply(seed)));
        }
        return new Study(pattern, faces == Pigments.CATALOG_FACES, shades, pairs,
                groups(shades, profiles), alternatives);
    }

    /** A fixed comparison scene with a window and a projecting eave. Slots are top first,
     * left to right, with -1 in the opening. This compares native placement independently
     * of the automatic rows in the study. It neither reads nor writes a Minecraft world. */
    public record Panel(int width, int height, List<Integer> slots) {
        public Panel { slots = List.copyOf(slots); }
    }

    public static Panel sample(List<String> row, String pattern, int seed, int size) {
        return sample(row, pattern, seed, size, Pigments.CATALOG_FACES);
    }

    public static Panel sample(List<String> row, String pattern, int seed, int size, Faces faces) {
        var ids = BrushSettings.checkedMix(row);
        for (String id : ids) validateFace(id, faces);
        return sampleValidated(ids, pattern, seed, size);
    }

    private static Panel sampleValidated(List<String> ids, String pattern, int seed, int size) {
        var settings = new BrushSettings("texture", pattern, ids, false, 100, size,
                BrushSettings.DEFAULT_REACH, seed, BrushSettings.Tuning.DEFAULT);
        int width = 24, height = 12;
        var cells = new LinkedHashMap<Point, Cell>();
        var normals = new LinkedHashMap<Point, Point>();
        var front = new Point(0, 0, -1);
        for (int y = height - 1; y >= 0; y--) {
            for (int x = 0; x < width; x++) {
                if (x >= 10 && x < 14 && y >= 6 && y < 10) continue;
                var point = new Point(x, y, 0);
                cells.put(point, new Cell(ids.getFirst(), null));
                normals.put(point, front);
            }
        }
        var colors = Patterns.paint(cells, normals, settings, point -> cells.containsKey(point)
                || point.y() == height && point.x() >= 0 && point.x() < width && point.z() >= -3 && point.z() <= 0);
        var slots = new ArrayList<Integer>(width * height);
        for (int y = height - 1; y >= 0; y--) {
            for (int x = 0; x < width; x++) {
                String color = colors.get(new Point(x, y, 0));
                slots.add(color == null ? -1 : ids.indexOf(color));
            }
        }
        return new Panel(width, height, slots);
    }

    public record Gap(String darker, String lighter, double lightnessChange) {}
    public record PatternScore(String pattern, int cells, int isolated, int sharedEdges, int changedEdges,
                               double largestLightnessJump, List<Integer> counts) {
        public PatternScore { counts = List.copyOf(counts); }
    }
    /** Material choices for an existing four-tone field, ordered from dark to light. */
    public record Finish(String shadow, String midtone, String base, String light) {}
    public record Report(Study study, List<Pigments.Texture> textures, List<List<String>> groups,
                         Gap largestStep, Finish subtle, List<PatternScore> patterns, int seed, int size) {
        public Report {
            textures = List.copyOf(textures);
            groups = groups.stream().map(List::copyOf).toList();
            patterns = List.copyOf(patterns);
        }
    }

    public static Report describe(List<String> row, int seed, int size) {
        return describe(row, seed, size, Pigments.CATALOG_FACES);
    }

    /** Keep all comparison and material selection policy here. The caller interprets the evidence. */
    public static Report describe(List<String> row, int seed, int size, Faces faces) {
        var study = analyze(row, "blend", seed, faces);
        var ids = study.shades().stream().map(Shade::id).toList();
        var groups = study.subtleGroups().stream().map(g -> g.stream().map(ids::get).toList()).toList();
        var ordered = study.shades().stream().sorted(Comparator.comparingDouble(Shade::lightness)).toList();
        Gap gap = null;
        for (int i = 1; i < ordered.size(); i++) {
            Shade a = ordered.get(i - 1), b = ordered.get(i);
            double step = b.lightness() - a.lightness();
            if (gap == null || gap.lightnessChange() < step) gap = new Gap(a.id(), b.id(), step);
        }
        var scores = patterns().stream().map(pattern -> score(pattern, sampleValidated(ids, pattern, seed, size),
                study.shades())).toList();
        return new Report(study, ids.stream().map(faces::texture).toList(), groups, gap, subtle(study), scores, seed, size);
    }

    // A chain of similar neighbors need not be similar to the pinned anchor. Keep only direct matches.
    static Finish subtle(Study study) {
        var neighbors = new java.util.HashSet<Integer>();
        neighbors.add(0);
        for (var pair : study.pairs()) if (pair.first() == 0 && pair.subtleNeighbor()) neighbors.add(pair.second());
        var stops = study.subtleGroups().stream().filter(g -> g.contains(0)).findFirst().orElseThrow()
                .stream().filter(neighbors::contains).map(i -> study.shades().get(i).id()).distinct().toList();
        var base = study.shades().getFirst().id();
        int anchor = stops.indexOf(base);
        return new Finish(stops.get(Math.max(0, anchor - 2)), stops.get(Math.max(0, anchor - 1)),
                base, stops.get(Math.min(stops.size() - 1, anchor + 1)));
    }

    private static PatternScore score(String pattern, Panel panel, List<Shade> shades) {
        var slots = panel.slots();
        int cells = 0, isolated = 0, edges = 0, changes = 0;
        double jump = 0;
        var counts = new int[shades.size()];
        for (int i = 0; i < slots.size(); i++) {
            int a = slots.get(i);
            if (a < 0) continue;
            cells++;
            counts[a]++;
            int connected = 0, neighbors = 0;
            for (int j : new int[]{i - 1, i + 1, i - panel.width(), i + panel.width()}) {
                if (j < 0 || j >= slots.size() || (Math.abs(i - j) == 1 && i / panel.width() != j / panel.width())) continue;
                int b = slots.get(j);
                if (b < 0) continue;
                neighbors++;
                if (a == b) connected++;
                if (j > i) {
                    edges++;
                    if (a != b) changes++;
                    jump = Math.max(jump, Math.abs(shades.get(a).lightness() - shades.get(b).lightness()));
                }
            }
            if (neighbors > 1 && connected == 0) isolated++;
        }
        return new PatternScore(pattern, cells, isolated, edges, changes, jump,
                java.util.Arrays.stream(counts).boxed().toList());
    }

    // A chain of individually close neighbors cannot drag the whole row outside its subtle span.
    // Prefer the nearest eligible group, breaking ties by lightness order then original slot.
    private static List<List<Integer>> groups(List<Shade> shades, List<PaletteAffinity> profiles) {
        var groups = new ArrayList<List<Integer>>();
        var order = new ArrayList<Integer>();
        for (int i = 0; i < shades.size(); i++) order.add(i);
        order.sort(Comparator.comparingDouble(i -> shades.get(i).lightness()));
        for (int i : order) {
            var candidate = profiles.get(i);
            List<Integer> best = null;
            double cost = Double.POSITIVE_INFINITY;
            for (var group : groups) {
                if (!shades.get(i).passesQuietFilter() || !shades.get(group.getFirst()).passesQuietFilter()
                        || !shades.get(i).shape().equals(shades.get(group.getFirst()).shape())
                        || !group.stream().allMatch(j -> candidate.withinSpan(profiles.get(j), false))) continue;
                for (int j : group) {
                    var other = profiles.get(j);
                    double distance = candidate.distance(other, false);
                    if (distance < cost && candidate.adjacent(other)) {
                        best = group;
                        cost = distance;
                    }
                }
            }
            if (best == null) {
                best = new ArrayList<>();
                groups.add(best);
            }
            best.add(i);
        }
        return groups;
    }
}
