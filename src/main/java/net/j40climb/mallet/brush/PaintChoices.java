package net.j40climb.mallet.brush;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.j40climb.mallet.brush.PaintIntentV1.Option;
import net.j40climb.mallet.edit.Plan.Point;

/** Interpret a bounded request in design coordinates. No world reads or writes. */
final class PaintChoices {
    private PaintChoices() {}


    static final List<Option> PATTERNS = List.of(
            new Option("patches", "Islands of repair or wear on a dominant material", "A smooth fade"),
            new Option("blend", "Flowing, connected variation", "Precise endpoints"),
            new Option("random", "Independent speckles or gravel", "A calm or flowing surface"),
            new Option("vertical", "Ordered bottom to top gradient. Default for two endpoints", "Flat rows"),
            new Option("horizontal", "Ordered west to east or north to south gradient", "A height change"),
            new Option("ground", "Darken where columns meet the ground", "An even all-over repaint"),
            new Option("runoff", "Localized streaks under gaps and windows", "A wall without openings"),
            new Option("shadow", "Sheltered stone under projecting parts", "Fully exposed surfaces"));
    static final Map<String,String> SURFACES = Map.of(
            "all", "Entire requested part", "outside", "Outer side envelope from four directions, excluding the core",
            "north", "First layer seen from -Z", "south", "First layer seen from +Z",
            "west", "First layer seen from -X", "east", "First layer seen from +X",
            "top", "Upper envelope from above", "bottom", "Underside from below");
    static final Map<String,String> TINTS = Map.of("green","Moss or patina, retaining the value order",
            "cool","Cooler gray and blue-green stone", "warm","Warmer earth and clay");
    // Stable solid blocks with no gravity, automatic aging, inventories, required orientation or other state.
    static final List<String> EXTRA = java.util.Arrays.stream((
            "stone andesite polished_andesite polished_diorite diorite blackstone " +
            "polished_blackstone cobbled_deepslate polished_deepslate deepslate_tiles " +
            "cobblestone mossy_stone_bricks mossy_cobblestone moss_block green_terracotta " +
            "green_concrete lime_terracotta lime_concrete dark_prismarine prismarine_bricks " +
            "warped_planks waxed_weathered_cut_copper waxed_oxidized_cut_copper " +
            "waxed_cut_copper waxed_exposed_cut_copper calcite quartz_block packed_mud " +
            "mud_bricks red_sandstone blue_concrete cyan_concrete black_concrete white_concrete " +
            "gray_concrete light_gray_concrete red_concrete yellow_concrete orange_concrete " +
            "brown_concrete white_terracotta black_terracotta cyan_terracotta " +
            "red_terracotta").split(" ")).map(s -> "minecraft:" + s).toList();

    static List<String> ramp(List<String> ends, Pigments.Faces faces, List<String> allowed) {
        var a = faces.averageTone(ends.getFirst());
        var b = faces.averageTone(ends.getLast());
        double span = distance(a,b.l(),b.a(),b.b());
        int steps = Math.clamp((int)Math.ceil(span / .1), 1, 4);
        var result = new ArrayList<String>();
        result.add(ends.getFirst());
        for (int i = 1; i < steps; i++) {
            double t = (double) i / steps;
            double l = a.l() + (b.l()-a.l())*t, u = a.a() + (b.a()-a.a())*t, v = a.b() + (b.b()-a.b())*t;
            // Keep the endpoints in the competition so a gap never forces an unrelated accent.
            String best = allowed.stream().min(Comparator.comparingDouble(id ->
                    distance(faces.averageTone(id),l,u,v) + .025 * faces.contrast(id))).orElseThrow();
            if (!ends.contains(best) && !result.contains(best)) result.add(best);
        }
        result.add(ends.getLast());
        return result;
    }

    private static double distance(Pigments.Tone tone, double l, double a, double b) {
        return Math.hypot(tone.l()-l, Math.hypot(tone.a()-a,tone.b()-b));
    }

    static List<String> tint(List<String> row, String hue, Pigments.Faces faces) {
        List<String> pool = switch (hue) {
            case "green" -> List.of("green_concrete","moss_block","mossy_stone_bricks","mossy_cobblestone",
                    "dark_prismarine","waxed_weathered_cut_copper","waxed_oxidized_cut_copper","lime_terracotta");
            case "cool" -> List.of("dark_prismarine","cyan_terracotta","prismarine_bricks","warped_planks","stone","tuff");
            case "warm" -> List.of("brown_terracotta","mud_bricks","terracotta","granite","sandstone","cut_sandstone");
            default -> throw new IllegalArgumentException("Unknown color shift");
        };
        var out = new ArrayList<String>();
        for (String id : row) {
            var old = faces.averageTone(id);
            var next = pool.stream().map(x -> "minecraft:" + x).filter(x -> !out.contains(x))
                    .min(Comparator.comparingDouble(x -> distance(faces.averageTone(x),old.l(),
                            hue.equals("green") ? -.085 : hue.equals("warm") ? .06 : -.035,
                            hue.equals("cool") ? -.025 : .055) + .02 * faces.contrast(x))).orElseThrow();
            out.add(next);
        }
        if (row.size() > 1 && faces.averageTone(row.getFirst()).l() != faces.averageTone(row.getLast()).l()) {
            var order = Comparator.comparingDouble((String id) -> faces.averageTone(id).l());
            if (faces.averageTone(row.getFirst()).l() > faces.averageTone(row.getLast()).l()) order = order.reversed();
            out.sort(order);
        }
        return out;
    }

    private static Point line(Point p, String face) {
        return switch (face) {
            case "west","east" -> new Point(0,p.y(),p.z());
            case "top","bottom" -> new Point(p.x(),0,p.z());
            default -> new Point(p.x(),p.y(),0);
        };
    }

    private static int depth(Point p, String face) {
        return switch (face) {
            case "west" -> -p.x();
            case "east" -> p.x();
            case "north" -> -p.z();
            case "south" -> p.z();
            case "top" -> p.y();
            case "bottom" -> -p.y();
            default -> throw new IllegalArgumentException("Unknown face");
        };
    }

    static Map<Point,Point> select(Set<Point> points, String surface) {
        var normals = new HashMap<Point,Point>();
        if (surface.equals("all")) return normals;
        for (String face : surface.equals("outside") ? List.of("north","south","west","east") : List.of(surface)) {
            var first = new HashMap<Point,Point>();
            for (Point p : points) first.merge(line(p,face),p,(a,b) -> depth(a,face) > depth(b,face) ? a : b);
            Point n = new Point(depth(new Point(1,0,0),face),depth(new Point(0,1,0),face),depth(new Point(0,0,1),face));
            for (Point p : first.values()) normals.putIfAbsent(p,n);
        }
        return normals;
    }
}
