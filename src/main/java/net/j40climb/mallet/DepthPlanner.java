package net.j40climb.mallet;

import java.util.*;
import net.j40climb.mallet.brush.BrushSettings;
import net.j40climb.mallet.brush.Pigments;
import net.j40climb.mallet.edit.Plan;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

import static net.j40climb.mallet.edit.Plan.*;

/** Independent relief pass. The only outputs are replacements at selected positions. */
public final class DepthPlanner {
    private DepthPlanner() {}

    private static final List<Point> HORIZONTAL = List.of(new Point(1,0,0), new Point(-1,0,0),
            new Point(0,0,1), new Point(0,0,-1));
    private static final List<Point> AXES = List.of(new Point(1,0,0), new Point(0,1,0), new Point(0,0,1));
    private static final int STAIRS = 1, WALLS = 2, SLABS = 4;
    private record Match(String base, int kind) {}
    private record Candidate(Point point, long rank) {}

    /** Return the full-block palette entry for a shape, without bootstrapping a game registry. */
    public static String full(String encoded) {
        String id = Plan.item(encoded);
        for (String suffix : List.of("_stairs", "_wall", "_slab")) {
            if (!id.endsWith(suffix)) continue;
            String family = id.substring(0, id.length() - suffix.length());
            for (String ending : List.of("", "s", "_planks", "_block")) {
                if (Pigments.supports(family + ending)) return family + ending;
            }
        }
        return id;
    }

    static String match(String base, List<String> choices, boolean similar) {
        String nearest = null;
        double best = .12;
        for (String id : choices) {
            String material = full(id);
            if (base.equals(material)) return id;
            if (!similar) continue;
            double distance = Pigments.distance(base, material);
            if (distance < best) {
                nearest = id;
                best = distance;
            }
        }
        return nearest;
    }

    private static String override(BrushSettings settings, int kind) {
        return switch (kind) {
            case STAIRS -> settings.stairs();
            case WALLS -> settings.walls();
            case SLABS -> settings.slabs();
            default -> throw new IllegalArgumentException("Unknown shape");
        };
    }

    private static Block resolve(String base, int kind, boolean useOverride, BrushSettings settings,
                                 Map<Match, Optional<Block>> matches) {
        String override = override(settings, kind);
        if (useOverride && !override.isEmpty()) return WorkshopStates.shape(override, kind);
        return matches.computeIfAbsent(new Match(base, kind), key -> {
            String id = match(base, WorkshopStates.shapes(kind), settings.similar());
            return id == null ? Optional.empty() : Optional.of(WorkshopStates.shape(id, kind));
        }).orElse(null);
    }

    public static Map<Point, String> apply(Map<Point, Cell> cells, Map<Point, Point> normals,
                                           Map<Point, String> colors, BrushSettings settings, ServerLevel level) {
        for (int kind : List.of(STAIRS, WALLS, SLABS)) {
            String id = override(settings, kind);
            if (!id.isEmpty() && WorkshopStates.shape(id, kind) == null)
                throw new IllegalStateException("Unsupported depth shape " + id);
        }
        var changes = new LinkedHashMap<Point, String>();
        var matches = new HashMap<Match, Optional<Block>>();
        // Color edits never flatten a stair roof or discard slab halves or wall connections.
        colors.forEach((point, color) -> {
            String before = cells.get(point).block();
            if (before.equals(color)) return;
            BlockState state = WorkshopStates.decode(before);
            int kind = WorkshopStates.kind(state.getBlock());
            if (kind != 0) {
                Block shape = resolve(full(color), kind, false, settings, matches);
                if (shape == null) return;
                color = WorkshopStates.encode(shape.withPropertiesOf(state));
            } else if (state.hasProperty(BlockStateProperties.AXIS)) {
                color = WorkshopStates.encode(WorkshopStates.decode(color).getBlock().withPropertiesOf(state));
            }
            if (!before.equals(color)) changes.put(point, color);
        });
        if (settings.depth() == 0 || settings.mask() == 0) return changes;

        var candidates = new ArrayList<Candidate>();
        for (Point p : cells.keySet()) {
            Point normal = normals.get(p);
            if (normal == null || cells.containsKey(step(p, normal, 1))) continue;
            int kind = WorkshopStates.kind(WorkshopStates.decode(cells.get(p).block()).getBlock());
            if (kind != 0 && ((settings.mask() & kind) == 0 || override(settings, kind).isEmpty())) continue;
            if (cells.size() > 1 && corner(cells.keySet(), p, normal)) continue;
            long seed = settings.seed() ^ ((long)p.x() * 0x9E3779B97F4A7C15L)
                    ^ ((long)p.y() * 0xC2B2AE3D27D4EB4FL) ^ ((long)p.z() * 0x165667B19E3779F9L);
            candidates.add(new Candidate(p, new SplittableRandom(seed).nextLong()));
        }
        candidates.sort(Comparator.comparingLong(Candidate::rank).thenComparingInt(c -> c.point.x())
                .thenComparingInt(c -> c.point.y()).thenComparingInt(c -> c.point.z()));
        int remaining = Math.max(1, Math.round(candidates.size() * settings.depth() / 100f));
        for (Candidate candidate : candidates) {
            Point p = candidate.point();
            BlockState current = WorkshopStates.decode(cells.get(p).block());
            int existing = WorkshopStates.kind(current.getBlock());
            BlockState next;
            if (existing != 0) {
                next = WorkshopStates.shape(override(settings, existing), existing).withPropertiesOf(current);
            } else {
                next = shape(cells, changes, p, normals.get(p), current, (int)candidate.rank(),
                        settings, matches, level);
            }
            if (next == null || next == current) continue;
            changes.put(p, WorkshopStates.encode(next));
            if (--remaining == 0) break;
        }
        return changes;
    }

    private static BlockState shape(Map<Point, Cell> cells, Map<Point, String> changes, Point p, Point normal,
                                    BlockState current, int roll, BrushSettings settings,
                                    Map<Match, Optional<Block>> matches, ServerLevel level) {
        BlockPos pos = BuildService.World.pos(p);
        for (Direction d : Direction.values()) if (!level.hasChunkAt(pos.relative(d))) return null;
        Direction face = direction(normal);
        Point behind = step(p, normal, -1);
        BlockPos support = BuildService.World.pos(behind);
        boolean backed = !cells.containsKey(behind) && level.getBlockState(support).isCollisionShapeFullBlock(level, support);
        boolean horizontal = normal.y() != 0;
        boolean roof = cells.get(p).piece() != null && cells.get(p).piece().role() == Role.ROOF;
        Point pitch = roof ? uphill(cells.keySet(), p) : null;
        // A gable ridge has no unique uphill direction. Leave it and incomplete slopes intact.
        if (roof && pitch == null) return null;

        String base = full(changes.getOrDefault(p, cells.get(p).block()));
        for (int i = 0; i < 3; i++) {
            int kind = 1 << Math.floorMod((roll >>> 4) + i, 3);
            if ((settings.mask() & kind) == 0 || roof && kind != STAIRS
                    || kind == WALLS && (horizontal || !backed) || kind == SLABS && !horizontal && !backed) continue;
            Block block = resolve(base, kind, true, settings, matches);
            if (block == null) continue;
            BlockState shape = block.defaultBlockState();
            boolean top = !roof && (horizontal ? normal.y() < 0 : (roll & 1) == 0);
            if (kind == STAIRS) {
                Direction facing = face.getOpposite();
                if (roof) facing = direction(pitch);
                else if (horizontal) facing = direction(HORIZONTAL.get((roll >>> 1) & 3));
                else if (backed && (roll & 2) != 0)
                    facing = (roll & 4) == 0 ? face.getClockWise() : face.getCounterClockWise();
                shape = shape.setValue(StairBlock.FACING, facing).setValue(StairBlock.HALF, top ? Half.TOP : Half.BOTTOM);
            } else if (kind == SLABS) {
                shape = shape.setValue(SlabBlock.TYPE, top ? SlabType.TOP : SlabType.BOTTOM);
            } else {
                shape = Block.updateFromNeighbourShapes(shape, level, pos);
            }
            if (!backed && !roof && !shape.isFaceSturdy(level, pos, face.getOpposite())) continue;
            if (BuildService.World.stable(level, pos, current, shape)
                    && compatible(changes, p, current, shape)) return shape;
        }
        return null;
    }

    private static boolean compatible(Map<Point, String> changes, Point p, BlockState current, BlockState next) {
        for (Direction d : Direction.values()) {
            String name = changes.get(p.offset(d.getStepX(), d.getStepY(), d.getStepZ()));
            if (name == null) continue;
            var other = WorkshopStates.decode(name);
            if (WorkshopStates.kind(other.getBlock()) == 0) continue;
            if (!BuildService.World.compatible(current, next, other, d)
                    || !BuildService.World.compatible(current, other, next, d.getOpposite())) return false;
        }
        return true;
    }

    static Point uphill(Set<Point> cells, Point p) {
        Point pitch = null;
        for (Point d : HORIZONTAL) {
            if (!cells.contains(p.offset(d.x(), 1, d.z()))) continue;
            if (pitch != null) return null;
            pitch = d;
        }
        return pitch;
    }

    static boolean corner(Set<Point> cells, Point p, Point normal) {
        for (Point d : AXES) {
            if (d.x()*normal.x() + d.y()*normal.y() + d.z()*normal.z() != 0) continue;
            if (cells.contains(step(p, d, 1)) && cells.contains(step(p, d, -1))) return false;
        }
        return true;
    }

    private static Point step(Point p, Point d, int amount) {
        return p.offset(amount*d.x(), amount*d.y(), amount*d.z());
    }

    private static Direction direction(Point normal) {
        for (Direction d : Direction.values()) {
            if (normal.x() == d.getStepX() && normal.y() == d.getStepY() && normal.z() == d.getStepZ()) return d;
        }
        throw new IllegalStateException("Invalid surface normal");
    }
}
