package net.j40climb.mallet.brush;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.j40climb.mallet.edit.Plan.Cell;
import net.j40climb.mallet.edit.Plan.Point;

/** Discoverable, read-only plans for solid masonry. Coordinates are relative to the design origin. */
public final class PaintIntentV1 {
    private PaintIntentV1() {}

    public record Material(String id, String appearance, List<String> candidates) {
        public Material { candidates = List.copyOf(candidates); }
    }
    public record Treatment(String id, String purpose, String avoid, String pattern) {}
    public record Option(String id, String purpose, String avoid) {}
    public record Catalog(int version, List<Material> materials, List<Treatment> treatments, int maxCells,
                          List<Option> patterns, Map<String,String> surfaces, Map<String,String> tints, List<String> blocks) {
        public Catalog { materials = List.copyOf(materials); treatments = List.copyOf(treatments);
            patterns = List.copyOf(patterns); surfaces = Map.copyOf(surfaces); tints = Map.copyOf(tints);
            blocks = java.util.stream.Stream.concat(materials.stream().flatMap(m -> m.candidates().stream()),
                    blocks.stream()).distinct().toList(); }
    }
    public record Layout(String material, String intent, String pattern, int size, int seed,
                         List<String> mix, String slots, String surface, String tint, List<String> endpoints) {
        public Layout { mix = List.copyOf(mix); endpoints = List.copyOf(endpoints); }
    }

    private static Material material(String id, String appearance, String... choices) {
        return new Material(id, appearance, java.util.Arrays.stream(choices).map(x -> "minecraft:" + x).toList());
    }

    private static final Catalog CATALOG = new Catalog(1, List.of(
            material("warm_limestone", "Cream, sand and warm honey masonry", "cut_sandstone",
                    "brown_terracotta", "dripstone_block", "sandstone", "smooth_sandstone"),
            material("cool_stone", "Cool gray quarried stone", "stone_bricks",
                    "deepslate_bricks", "polished_tuff", "tuff", "smooth_stone"),
            material("red_brick", "Rust, red clay and fired brick", "bricks",
                    "nether_bricks", "brown_terracotta", "terracotta", "granite")
    ), List.of(
            new Treatment("quiet", "Understated, low contrast. Mostly one surface with a few related patches.",
                    "Bold repairs or a strong value change", "patches"),
            new Treatment("balanced", "Soft, connected variation across the stone. Default for a painterly surface.",
                    "A requested directional fade", "blend"),
            new Treatment("expressive", "Distinct clusters and visible repairs with a deeper accent.",
                    "Calm supporting walls", "patches"),
            new Treatment("lighten_up", "Dark at the foot, fading into lighter stone at the top.",
                    "A flat surface or local stains only", "vertical"),
            new Treatment("darken_up", "Pale at the foot, deepening toward the top.",
                    "A flat surface or local stains only", "vertical")
    ), 16384, PaintChoices.PATTERNS, PaintChoices.SURFACES, PaintChoices.TINTS, PaintChoices.EXTRA);

    public static Catalog catalog() { return CATALOG; }

    public static Material material(String id) {
        return CATALOG.materials().stream().filter(m -> m.id().equals(id)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown material"));
    }

    private static Treatment treatment(String id) {
        return CATALOG.treatments().stream().filter(t -> t.id().equals(id)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown treatment"));
    }

    // Keep the anchor prominent. A quiet surface uses only direct neighbors from the bounded group.
    private static List<String> choose(Material material, Treatment treatment, Pigments.Faces faces) {
        var study = PaintInsightsV1.analyze(material.candidates(), "blend", 42, faces);
        var shades = study.shades();
        if (treatment.pattern().equals("vertical")) {
            var order = Comparator.comparingDouble(PaintInsightsV1.Shade::lightness);
            if (treatment.id().equals("darken_up")) order = order.reversed();
            return shades.stream().sorted(order).map(PaintInsightsV1.Shade::id).toList();
        }
        var anchor = shades.getFirst();
        var group = study.subtleGroups().stream().filter(g -> g.contains(0)).findFirst().orElseThrow();
        var nearest = study.pairs().stream().filter(p -> p.first() == 0)
                .sorted(Comparator.comparingDouble(p -> p.distance() + .35 * p.textureDistance())).toList();
        var mix = new ArrayList<String>();
        mix.add(anchor.id());
        for (var pair : nearest) {
            if (pair.subtleNeighbor() && group.contains(pair.second())) mix.add(shades.get(pair.second()).id());
        }
        if (treatment.id().equals("expressive")) {
            nearest.stream().map(p -> shades.get(p.second())).filter(s -> s.lightness() < anchor.lightness()
                    && !mix.contains(s.id())).findFirst().ifPresent(s -> mix.add(s.id()));
        }
        return mix;
    }

    /** Offline reference colors. Use PaintAtlasV1.plan on a running client. */
    public static Layout plan(String materialId, String intent, int[] xyz, List<String> savedMix) {
        return plan(materialId, intent, xyz, savedMix, Pigments.CATALOG_FACES);
    }

    /** A saved mix pins earlier material choices when extending or resizing a design. */
    public static Layout plan(String materialId, String intent, int[] xyz, List<String> savedMix, Pigments.Faces faces) {
        return compose(materialId, intent, "", "all", "", List.of(), xyz, savedMix, faces);
    }

    /** Optional pattern, surface, tint and endpoint controls. An empty string means infer the pattern or no tint. */
    public static Layout compose(String materialId, String intent, String pattern, String surface, String tint,
                                 List<String> endpoints, int[] xyz, List<String> savedMix, Pigments.Faces faces) {
        var material = material(materialId);
        var treatment = treatment(intent);
        if (!CATALOG.surfaces().containsKey(surface) || !tint.isEmpty() && !CATALOG.tints().containsKey(tint))
            throw new IllegalArgumentException("Unknown surface or tint");
        if (!endpoints.isEmpty() && (endpoints.size()!=2 || endpoints.getFirst().equals(endpoints.getLast())
                || !CATALOG.blocks().containsAll(endpoints) || !tint.isEmpty()))
            throw new IllegalArgumentException("Choose two different supported blocks");
        if (pattern.isEmpty()) pattern = endpoints.isEmpty() ? treatment.pattern() : "vertical";
        boolean gradient = pattern.equals("vertical") || pattern.equals("horizontal");
        if (!BrushSettings.PATTERNS.contains(pattern) || !endpoints.isEmpty() && !gradient)
            throw new IllegalArgumentException("Invalid pattern");
        if (xyz.length == 0 || xyz.length % 3 != 0 || xyz.length > CATALOG.maxCells() * 3)
            throw new IllegalArgumentException("Expected bounded triples of masonry coordinates");
        var cells = new LinkedHashMap<Point,Cell>();
        var points = new ArrayList<Point>();
        for (int i = 0; i < xyz.length; i += 3) {
            for (int j = i; j < i + 3; j++) if (xyz[j] < -128 || xyz[j] > 128)
                throw new IllegalArgumentException("Use local coordinates");
            var p = new Point(xyz[i], xyz[i + 1], xyz[i + 2]);
            if (cells.put(p, new Cell(material.candidates().getFirst(), null)) != null)
                throw new IllegalArgumentException("Repeated masonry coordinate");
            points.add(p);
        }
        var normals = PaintChoices.select(cells.keySet(), surface);
        if (!surface.equals("all")) cells.keySet().retainAll(normals.keySet());
        var ys = cells.keySet().stream().mapToInt(Point::y).summaryStatistics();
        int minY = ys.getMin(), maxY = ys.getMax();
        boolean alongZ = surface.equals("west") || surface.equals("east");
        if (gradient) {
            boolean horizontal = pattern.equals("horizontal");
            if (horizontal && cells.keySet().stream().mapToInt(p -> alongZ ? p.z() : p.x()).distinct().count()<2
                    || !horizontal && minY == maxY) throw new IllegalArgumentException("A fade needs a span");
            // One common positive axis across all faces of a connected design.
            normals.clear();
            var normal = alongZ ? new Point(-1,0,0) : new Point(0,0,1);
            for (Point p : cells.keySet()) normals.put(p, normal);
        }
        var mix = List.copyOf(savedMix);
        if (mix.isEmpty()) {
            var style = gradient ? treatment(intent.equals("darken_up") ? "darken_up" : "lighten_up") : treatment;
            mix = endpoints.isEmpty() ? choose(material, style, faces) :
                    PaintChoices.ramp(endpoints, faces, CATALOG.blocks());
            if (!tint.isEmpty()) mix = PaintChoices.tint(mix,tint,faces);
        }
        if (mix.isEmpty() || mix.size()>5 || !CATALOG.blocks().containsAll(mix)
                || mix.stream().distinct().count()!=mix.size()
                || !endpoints.isEmpty() && (!mix.getFirst().equals(endpoints.getFirst()) || !mix.getLast().equals(endpoints.getLast()))
                || endpoints.isEmpty() && tint.isEmpty() && (!material.candidates().containsAll(mix)
                || !mix.contains(material.candidates().getFirst()) || gradient && mix.size()!=material.candidates().size()
                || !gradient && !treatment.pattern().equals("vertical") && !mix.getFirst().equals(material.candidates().getFirst())))
            throw new IllegalArgumentException("Saved paint row does not match material");
        int size = Math.clamp(3 + (maxY - minY) / 6, 3, 9);
        int weight = switch (intent) {
            case "quiet" -> 78;
            case "expressive" -> 48;
            default -> 70;
        };
        int seed = 42;
        boolean weather = List.of("ground","shadow","runoff").contains(pattern);
        var settings = new BrushSettings(gradient ? "gradient" : weather ? "weather" : "texture", pattern, mix,
                false, 100, size, BrushSettings.DEFAULT_REACH, seed, new BrushSettings.Tuning(weight, 1, 1, false, gradient));
        // Restrict writes to the envelope but keep obscured ledges in the exposure probe.
        var solid = java.util.Set.copyOf(points);
        var painted = weather ? Patterns.changes(cells, normals, settings, solid::contains, solid::contains, java.util.Set.of())
                : Patterns.paint(cells, normals, settings, cells::containsKey);
        var slots = new StringBuilder(points.size());
        for (var p : points) {
            if (!painted.containsKey(p)) { slots.append('-'); continue; }
            int slot = mix.indexOf(painted.get(p));
            if (slot < 0) throw new IllegalStateException("Unexpected paint material");
            slots.append(slot);
        }
        return new Layout(materialId, intent, pattern, size, seed, mix, slots.toString(), surface, tint, endpoints);
    }
}
