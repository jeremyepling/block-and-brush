package net.j40climb.mallet.brush;

import java.util.*;
import java.util.function.Predicate;
import static net.j40climb.mallet.edit.Noise.*;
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
        return paint(cells,normals,settings,solid,terrain,openSky,Pigments::replacement);
    }

    public static Map<Point,String> paint(Map<Point,Cell> cells, Map<Point,Point> normals,
                                          BrushSettings settings, Predicate<Point> solid,
                                          Predicate<Point> terrain, Predicate<Point> openSky,
                                          java.util.function.BiFunction<String,String,String> variant) {
        String pattern = switch (settings.mode()) {
            case "single", "paint" -> "flat";
            case "gradient" -> settings.pattern().equals("horizontal") ? "horizontal" : "vertical";
            case "weather" -> switch (settings.pattern()) {
                case "shadow", "runoff" -> settings.pattern();
                default -> "ground";
            };
            default -> settings.pattern();
        };
        boolean gradient = pattern.equals("vertical") || pattern.equals("horizontal");
        boolean tuned = settings.tuning().weight() >= 0;
        var mix = gradient ? Pigments.orderedGradient(settings) : settings.mix();
        double[] weights = gradient && settings.tuning().ordered() ? gradientWeights(mix) : null;
        // Patch tones follow lightness even when the user rearranges the variation slots.
        var shades = mix.stream().distinct().sorted(Comparator.comparingDouble(Pigments::lightness)
                .thenComparing(Comparator.naturalOrder())).toList();
        var variations = shades.stream().filter(id -> !id.equals(mix.getFirst())).toList();
        var spans = new HashMap<Point, IntSummaryStatistics>();
        var eaves = new HashMap<Piece, Integer>();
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
            String source = Pigments.swatch(original);
            var alternatives = source.equals(settings.preserveShape() ? variant.apply(original,mix.getFirst()) : mix.getFirst()) ? variations : shades;
            String color;
            if (gradient) {
                if (random(p, seed) >= amount) continue;
                Point axis = axis(face, horizontal);
                var span = spans.get(axis);
                double width = span.getMax() - (double) span.getMin();
                double t = width == 0 ? .5 : (coordinate(p, axis) - span.getMin()) / width;
                // Dither only the adjacent stops and keep the endpoint rows exact.
                if (weights != null) {
                    color = mix.get(gradientStop(weights, t, p, seed, settings.size()));
                } else if (tuned) {
                    double jitter = .65 * (field(p, seed + 1, settings.size()) - .5)
                            + .35 * (random(p, seed + 2) - .5);
                    int index = (int)Math.round(t * (mix.size() - 1) + jitter);
                    color = mix.get(index);
                } else {
                    t += t * (1 - t) * (field(p, seed + 1, settings.size()) - .5);
                    color = tone(mix, t);
                }
            } else if (tuned && pattern.equals("patches")) {
                if (random(p, seed + 2) >= amount) continue;
                color = patch(mix, settings.tuning().weight(), p, seed, settings.size());
            } else if (pattern.equals("flat") || pattern.equals("random")) {
                if (random(p, seed) >= amount) continue;
                color = pattern.equals("flat") ? mix.getFirst() : tone(mix, random(p, seed + 1));
            } else {
                double value = field(p, seed + 1, settings.size());
                if (pattern.equals("blend")) {
                    if (random(p, seed) >= amount) continue;
                    // Dither only near neighboring shade boundaries.
                    value += (random(p, seed + 2) - .5) * .42 / shades.size();
                    color = tone(shades, value);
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
                    color = tone(alternatives, value);
                }
            }
            String replacement = settings.preserveShape() ? variant.apply(original,color) : color;
            if (replacement != null) {
                if (!source.equals(replacement)) result.put(p, replacement);
            } else if (settings.similar() && Pigments.shape(color) == BrushSettings.Shape.FULL) {
                // A matching stair, slab or wall inherits its own geometry, never the cube's axis.
                result.put(p, Pigments.swatch(color));
            }
        }
        return result;
    }

    private static double[] gradientWeights(List<String> mix) {
        double[] weights = new double[mix.size()];
        Arrays.fill(weights, 1);
        // When bark or another highly detailed texture shares a shade with a quiet
        // neighbor, scatter it as an accent rather than giving it a whole stripe.
        for (int i = 1; i < mix.size(); i++) {
            String a = mix.get(i - 1), b = mix.get(i);
            if (Math.abs(Pigments.lightness(a) - Pigments.lightness(b)) <= .05
                    && Pigments.busy(a) != Pigments.busy(b))
                weights[Pigments.busy(a) ? i - 1 : i] = .35;
        }
        return weights;
    }

    private static int gradientStop(double[] weights, double t, Point p, long seed, int size) {
        int last = weights.length - 1;
        if (t == 0 || last == 0) return 0;
        if (t == 1) return last;
        // Each row blends the nearest stop with its two neighbors. Their influence
        // fades to zero at 1.5 stops, so the blend stays continuous across rows.
        double stop = t * last;
        int mid = (int) Math.round(stop);
        double offset = stop - mid;
        double lower = mid == 0 ? 0 : weights[mid - 1] * (.5 - offset);
        double center = weights[mid] * (1.5 - Math.abs(offset));
        double upper = mid == last ? 0 : weights[mid + 1] * (.5 + offset);
        double value = .6 * field(p, seed + 1, size) + .4 * random(p, seed + 2);
        // Flatten the central peak of the combined noise without losing its clusters.
        value += value * (1 - value) * (2 * value - 1);
        double sample = value * (lower + center + upper);
        if (sample < lower) return mid - 1;
        return upper > 0 && sample >= lower + center ? mid + 1 : mid;
    }

    private static String patch(List<String> mix, int weight, Point p, long seed, int size) {
        if (mix.size() == 1 || weight == 100) return mix.getFirst();
        double value = size == 1 ? random(p, seed) : field(p, seed, size);
        // Lattice interpolation concentrates samples in the middle. Flatten that peak without
        // normalizing to this selection, so adding another face cannot move an existing patch.
        if (size > 1) value += .5 * value * (1 - value) * (2 * value - 1);
        if (value * 100 < weight) return mix.getFirst();
        // Divide the remaining weight in descending shares, e.g. 2:1 for two accent colors.
        int count = mix.size() - 1;
        double accent = (value * 100 - weight) / (100 - weight) * count * (count + 1) / 2;
        for (int i = 1; i < count; i++) {
            accent -= mix.size() - i;
            if (accent < 0) return mix.get(i);
        }
        return mix.getLast();
    }

    private static String tone(List<String> tones, double t) {
        t = Math.clamp(t, 0, Math.nextDown(1.0));
        return tones.get((int) (t * tones.size()));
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
