package net.j40climb.mallet.brush;

import java.util.*;
import java.util.function.Predicate;
import static net.j40climb.mallet.edit.Plan.*;

/** Pure stroke planner. Both the mask and tone are anchored to world coordinates and the stroke seed. */
public final class Patterns {
    private Patterns() {}

    public static Map<Point,String> paint(Map<Point,Cell> cells, Map<Point,Point> normals,
                                          BrushSettings settings, Predicate<Point> solid) {
        return paint(cells, normals, settings, solid, solid, p -> true);
    }

    public static Map<Point,String> paint(Map<Point,Cell> cells, Map<Point,Point> normals,
                                          BrushSettings settings, Predicate<Point> solid,
                                          Predicate<Point> terrain, Predicate<Point> openSky) {
        String pattern = switch (settings.mode()) {
            case "single", "paint" -> "flat";
            case "gradient" -> settings.pattern().equals("horizontal") ? "horizontal" : "vertical";
            case "weather" -> switch (settings.pattern()) {
                case "shadow", "runoff" -> settings.pattern();
                default -> "ground";
            };
            default -> settings.pattern();
        };
        var mix = settings.mix();
        // Patch tones follow lightness even when the user rearranges the variation slots.
        var shades = mix.stream().distinct().sorted(Comparator.comparingDouble(Pigments::lightness)
                .thenComparing(Comparator.naturalOrder())).toList();
        var variations = shades.stream().filter(id -> !id.equals(mix.getFirst())).toList();
        var spans = new HashMap<Point, IntSummaryStatistics>();
        var eaves = new HashMap<Piece, Integer>();
        boolean gradient = pattern.equals("vertical") || pattern.equals("horizontal");
        boolean horizontal = pattern.equals("horizontal");
        for (var entry : cells.entrySet()) {
            Point p = entry.getKey();
            if (gradient) {
                Point axis = axis(normal(normals, p), horizontal);
                spans.computeIfAbsent(axis, ignored -> new IntSummaryStatistics()).accept(coordinate(p, axis));
            }
            Piece piece = entry.getValue().piece();
            if (piece != null && piece.role() == Role.ROOF) eaves.merge(piece, p.y(), Math::min);
        }
        var exposure = new Exposure(cells, solid, terrain, openSky, eaves, settings.reach(), settings.seed());
        var result = new LinkedHashMap<Point,String>();
        for (var entry : cells.entrySet()) {
            Point p = entry.getKey();
            Cell cell = entry.getValue();
            String original = cell.block();
            result.put(p, original);
            if (settings.intensity() == 0 || settings.mode().equals("depth")) continue;
            Point face = normal(normals, p);
            long seed = settings.seed();
            double amount = settings.intensity() / 100.0;
            String base = Pigments.base(original);
            var alternatives = base.equals(mix.getFirst()) ? variations : shades;
            String color;
            if (gradient) {
                if (random(p, seed) >= amount) continue;
                Point axis = axis(face, horizontal);
                var span = spans.get(axis);
                double width = span.getMax() - (double) span.getMin();
                double t = width == 0 ? .5 : (coordinate(p, axis) - span.getMin()) / width;
                // Break up the bands, keeping the first and last rows exact.
                t += t * (1 - t) * (field(p, seed + 1, settings.size()) - .5);
                color = tone(mix, t, false);
            } else if (pattern.equals("flat") || pattern.equals("random")) {
                if (random(p, seed) >= amount) continue;
                color = pattern.equals("flat") ? mix.getFirst() : tone(mix, random(p, seed + 1), false);
            } else {
                double value = field(p, seed + 1, settings.size());
                if (pattern.equals("blend")) {
                    if (random(p, seed) >= amount) continue;
                    // Dither only near neighboring shade boundaries.
                    value += (random(p, seed + 2) - .5) * .42 / shades.size();
                    color = tone(shades, value, settings.darker());
                } else {
                    if (alternatives.isEmpty()) continue;
                    double mask = field(p, seed, settings.size());
                    if (pattern.equals("patches")) {
                        if (mask >= amount) continue;
                    } else {
                        double influence = exposure.influence(p, face, cell.piece(), pattern);
                        if (influence <= 0 || .7 * (1 - influence) + .3 * mask >= amount) continue;
                        value = .55 * value + .45 * (1 - influence);
                    }
                    color = tone(alternatives, value, settings.darker());
                }
            }
            // A matching shaped material keeps its exact facing, half and other state properties.
            if (!color.equals(base)) result.put(p, color);
        }
        return result;
    }

    private static String tone(List<String> tones, double t, boolean darker) {
        t = Math.clamp(t, 0, Math.nextDown(1.0));
        return tones.get((int) ((darker ? t * t : t) * tones.size()));
    }

    private static Point normal(Map<Point,Point> normals, Point p) {
        return normals.getOrDefault(p, new Point(0, 0, -1));
    }

    private static Point axis(Point face, boolean horizontal) {
        if (face.y() != 0) return horizontal ? new Point(1, 0, 0) : new Point(0, 0, 1);
        return horizontal ? new Point(face.z(), 0, -face.x()) : new Point(0, 1, 0);
    }

    private static int coordinate(Point p, Point axis) {
        return p.x() * axis.x() + p.y() * axis.y() + p.z() * axis.z();
    }

    private static double random(Point p, long seed) {
        long n = seed ^ p.x() * 0x9e3779b97f4a7c15L ^ p.y() * 0xd1b54a32d192ed03L ^ p.z() * 0x94d049bb133111ebL;
        n = (n ^ n >>> 30) * 0xbf58476d1ce4e5b9L;
        n = (n ^ n >>> 27) * 0x94d049bb133111ebL;
        return ((n ^ n >>> 31) >>> 11) * 0x1.0p-53;
    }

    private static double field(Point p, long seed, int size) {
        // Interpolate neighboring lattice values so patches cross zero and wrap around corners.
        double broad = noise(p, seed, size);
        double fine = noise(p, seed + 3, Math.max(1, size / 2));
        return Math.clamp(.5 + 1.25 * (broad - .5) + .35 * (fine - .5), 0, Math.nextDown(1.0));
    }

    private static double noise(Point p, long seed, int step) {
        var corner = new Point(Math.floorDiv(p.x(), step), Math.floorDiv(p.y(), step), Math.floorDiv(p.z(), step));
        double x = smooth(p.x(), step), y = smooth(p.y(), step), z = smooth(p.z(), step);
        double value = 0;
        for (int i = 0; i < 8; i++) {
            int dx = i & 1, dy = i >> 1 & 1, dz = i >> 2;
            value += random(corner.offset(dx, dy, dz), seed)
                    * (dx == 0 ? 1 - x : x) * (dy == 0 ? 1 - y : y) * (dz == 0 ? 1 - z : z);
        }
        return value;
    }

    private static double smooth(int coordinate, int step) {
        double t = Math.floorMod(coordinate, step) / (double) step;
        return t * t * (3 - 2 * t);
    }

    private record Exposure(Map<Point,Cell> cells, Predicate<Point> solid, Predicate<Point> terrain,
                            Predicate<Point> openSky, Map<Piece,Integer> eaves, int reach, long seed) {
        double influence(Point p, Point face, Piece piece, String pattern) {
            if (piece != null && piece.role() == Role.ROOF && pattern.equals("ground")) {
                return 1 - (p.y() - eaves.get(piece)) / (double) reach;
            }
            if (face.y() != 0 || piece != null && piece.role() == Role.FLOOR) return 0;
            Point outside = p.offset(face.x(), 0, face.z());
            if (solid.test(outside)) return 0;
            if (pattern.equals("ground")) return ground(outside, face);
            for (int d = 1; d <= reach; d++) {
                Point lip = outside.offset(0, d, 0);
                if (solid.test(lip)) {
                    double influence = 1 - (d - 1.0) / reach;
                    if (pattern.equals("shadow")) return influence;
                    boolean edge = !solid.test(lip.offset(face.z(), 0, -face.x()))
                            || !solid.test(lip.offset(-face.z(), 0, face.x()));
                    // Long unbroken projections occasionally drip between their edges.
                    return edge || random(lip, seed) < .16 ? influence : 0;
                }
                if (pattern.equals("runoff")) {
                    Cell above = cells.get(p.offset(0, d, 0));
                    if (above == null || !Objects.equals(piece, above.piece())) return 0;
                }
            }
            return 0;
        }

        private double ground(Point outside, Point face) {
            for (int d = 1; d <= reach; d++) {
                Point top = outside.offset(0, -d, 0);
                if (!solid.test(top)) continue;
                if (!supported(top)) return 0;
                // Follow a slope up or down one block per column. A shallow eave may cover the first.
                for (int i = 0; i < 2; i++) {
                    top = nearby(top.offset(face.x(), 0, face.z()));
                    if (top == null) return 0;
                    if (openSky.test(top.offset(0, 1, 0))) return 1 - (d - 1.0) / reach;
                }
                return 0;
            }
            return 0;
        }

        private Point nearby(Point p) {
            for (int y = 1; y >= -1; y--) {
                Point top = p.offset(0, y, 0);
                if (!solid.test(top.offset(0, 1, 0)) && supported(top)) return top;
            }
            return null;
        }

        private boolean supported(Point p) {
            return terrain.test(p) && terrain.test(p.offset(0, -1, 0));
        }
    }
}
