package net.j40climb.mallet.client;

import java.util.*;
import net.j40climb.mallet.MalletPreview;
import net.j40climb.mallet.PlacementCover;
import net.j40climb.mallet.WorkshopStates;
import net.j40climb.mallet.edit.Roof;
import net.minecraft.client.Minecraft;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
//? if >=26.1 {
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.geometry.BakedQuad;
//?} else {
/*import net.minecraft.client.renderer.block.model.BakedQuad;
*///?}
import net.j40climb.mallet.client.WorkshopTarget.Line;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/** Only the exposed faces and outer edges of each group are needed to render the preview. */
public record MalletGhost(List<Line> lines, List<Face> faces) {
    static final int BORDER = 0x80ffffff;
    private static final int MATERIAL_ALPHA = Math.round(255 * 0.80f) << 24;
    static final int CUT = 0xffff3030, BLOCKED = 0xffff4444;
    public record Face(BlockPos pos, BakedQuad quad, int color) {}

    static boolean roofHover(MalletPreview value, boolean anchored) {
        return !anchored && value != null && value.mode().equals("edit") && value.roof() != null
                && value.blocked().isEmpty() && value.placements().isEmpty() && value.removed().isEmpty();
    }

    static boolean leftRoof(MalletPreview value, BlockPos hit) {
        return roofHover(value,false) && (hit == null || !value.footprint().contains(hit));
    }

    static MalletGhost build(MalletPreview preview, Direction arrowDirection, Mesh mesh, boolean anchored) {
        var lines = new ArrayList<Line>();
        if (roofHover(preview,anchored)) {
            // RoofEdit supplies the live members, including paint and gaps, before any adjustment.
            mesh.clear();
            OutlineEdges.trace(lines,preview.footprint(),WorkshopOutline.PREVIEW);
            return new MalletGhost(List.copyOf(lines),List.of());
        }
        var placing = new HashSet<>(preview.footprint());
        var cutting = new HashSet<>(preview.removed());
        var blocked = new HashSet<>(preview.blocked());
        if (preview.mode().equals("break") || preview.mode().equals("opening")) cutting.addAll(placing);
        boolean movingBox = MalletControls.transforms(preview.mode());
        if (movingBox) cutting.clear(); // Sources are moved, not carved.
        placing.removeAll(cutting);
        placing.removeAll(blocked);
        cutting.removeAll(blocked);
        var selected = new HashSet<>(preview.selected());
        var candidate = new HashSet<>(preview.candidate());
        // Pins and the next point are guides. Keep the complete shape under them, including cuts.
        if (preview.chisel() != null) {
            OutlineEdges.trace(lines,preview.vertices(),WorkshopOutline.PREVIEW);
            OutlineEdges.trace(lines,candidate,WheelPalette.HONEY);
            candidate.clear();
        }
        candidate.removeAll(selected);
        boolean automatic = preview.mode().equals("extrude") && !preview.stop().manualDistance();
        if (automatic) preview.extension().forEach(selected::remove);
        selected.removeAll(cutting);
        if (!movingBox) selected.removeAll(blocked);
        candidate.removeAll(cutting);
        candidate.removeAll(blocked);
        placing.removeAll(selected);
        placing.removeAll(candidate);
        mesh.placement.trace(lines,placing,BORDER,preview.moveX(),preview.moveY(),preview.moveZ());
        if (movingBox) {
            var replacements = new HashSet<>(preview.moveReplacements());
            OutlineEdges.trace(lines, replacements, CUT);
            crosses(lines,replacements);
        } else if (!anchored || !net.j40climb.mallet.Tool.buildsBox(preview.mode()))
            OutlineEdges.trace(lines, preview.extension(), WheelPalette.HONEY);
        OutlineEdges.trace(lines, cutting, CUT);
        crosses(lines, cutting);
        OutlineEdges.trace(lines, blocked, BLOCKED);
        mesh.selection.trace(lines,selected,WorkshopOutline.PREVIEW);
        mesh.candidate.trace(lines,candidate, preview.selected().isEmpty() ? WorkshopOutline.PREVIEW : WheelPalette.HONEY);
        if (airGuide(preview)) {
            var level = Minecraft.getInstance().level;
            if (level != null) {
                var normal = preview.arrows().values().iterator().next();
                var air = airLayer(cutting,normal,preview.height(),p -> level.isInWorldBounds(p)
                        && level.hasChunkAt(p) && PlacementCover.open(level.getBlockState(p)));
                mesh.depth.trace(lines,air,WorkshopOutline.PREVIEW);
            }
        }
        var faces = mesh.update(preview, cutting);
        preview.arrows().forEach((source,normal) -> {
            if (movingBox) {
                if (!anchored || arrowDirection == null) return;
                var end = destination(preview,source);
                var axis = arrowDirection;
                extrusionArrow(lines,end,axis,0,placing);
                extrusionArrow(lines,end,axis.getOpposite(),0,placing);
            } else if (automatic) {
                BlockPos tip = source;
                while (placing.contains(tip.relative(normal))) tip = tip.relative(normal);
                extrusionArrow(lines,tip,normal,0,placing);
            } else extrusionArrow(lines,source,normal,preview.height(),placing);
        });
        if (!placing.isEmpty() && MalletControls.adjustable(preview.shape())) {
            var roof = preview.roof();
            if (roof == null) arrow(lines, preview.footprint(), preview.removed(), arrowDirection);
            else if (roof.style().rotates())
                arrow(lines, preview.footprint(), preview.removed(), preview.facing());
        }
        return new MalletGhost(List.copyOf(lines), faces);
    }

    /** A rotated corner or a sparse paste can leave the original handle in midair. */
    static BlockPos destination(MalletPreview preview, BlockPos source) {
        var origin = source.offset(preview.moveX(),preview.moveY(),preview.moveZ());
        if (preview.mode().equals("move") && preview.turns() == 0 && preview.flip() == 0) return origin;
        return preview.footprint().stream().min(Comparator.comparingDouble(origin::distSqr)).orElse(origin);
    }

    static boolean airGuide(MalletPreview preview) {
        return preview.mode().equals("extrude") && preview.stop().manualDistance() && preview.height() < -1
                && !preview.removed().isEmpty() && !preview.arrows().isEmpty();
    }

    /** -1 is the clicked layer. Project only the last slice, keeping work independent of depth. */
    static Set<BlockPos> airLayer(Set<BlockPos> cutting, Direction normal, int height,
                                  java.util.function.Predicate<BlockPos> loadedAir) {
        if (height >= -1) return Set.of();
        var layer = new HashSet<BlockPos>();
        for (var start : cutting) {
            if (cutting.contains(start.relative(normal))) continue;
            var end = start.relative(normal,height + 1);
            if (!cutting.contains(end) && loadedAir.test(end)) layer.add(end);
        }
        return layer;
    }

    /** Keep the first face's normal visible beyond the ghost, even when viewed edge-on. */
    static void extrusionArrow(List<Line> lines, BlockPos source, Direction normal, int distance, Set<BlockPos> placing) {
        BlockPos outer = distance > 0 ? source.relative(normal,distance) : source;
        BlockPos face = placing.contains(outer) ? outer : source;
        int color = distance < 0 ? WheelPalette.HONEY : 0xff38f5ff;
        int dx = normal.getStepX(), dy = normal.getStepY(), dz = normal.getStepZ();
        double x = face.getX() + .5 + .51 * dx;
        double y = face.getY() + .5 + .51 * dy;
        double z = face.getZ() + .5 + .51 * dz;
        double tx = x + dx, ty = y + dy, tz = z + dz;
        lines.add(new Line(x,y,z,tx,ty,tz,color));
        for (var side : DIRECTIONS) {
            if (side.getAxis() == normal.getAxis()) continue;
            lines.add(new Line(tx,ty,tz,tx - .4 * dx + .25 * side.getStepX(),
                    ty - .4 * dy + .25 * side.getStepY(),tz - .4 * dz + .25 * side.getStepZ(),color));
        }
    }

    // Offset the X beyond both the block and the red tint to prevent depth flicker.
    static void crosses(List<Line> lines, Set<BlockPos> cutting) {
        for (var pos : cutting) for (var side : DIRECTIONS) {
            if (cutting.contains(pos.relative(side))) continue;
            double x = pos.getX() + .5 + .504 * side.getStepX();
            double y = pos.getY() + .5 + .504 * side.getStepY();
            double z = pos.getZ() + .5 + .504 * side.getStepZ();
            for (int sign = -1; sign <= 1; sign += 2) {
                double dx = side.getStepX() == 0 ? .44 : 0;
                double dy = side.getStepY() == 0 ? .44 * sign : 0;
                double dz = side.getStepZ() != 0 ? 0 : side.getStepX() != 0 ? .44 : .44 * sign;
                lines.add(new Line(x-dx,y-dy,z-dz,x+dx,y+dy,z+dz,CUT));
            }
        }
    }

    /** One live preview only. A model depends on its state and which neighbors hide its faces. */
    static final class Mesh {
        private final OutlineEdges.Cache depth = new OutlineEdges.Cache();
        private final OutlineEdges.Cache placement = new OutlineEdges.Cache();
        private final OutlineEdges.Cache selection = new OutlineEdges.Cache();
        private final OutlineEdges.Cache candidate = new OutlineEdges.Cache();
        private record Tile(BlockState state, int hidden, boolean removal, List<Face> faces) {}
        private final Map<BlockPos,Tile> tiles = new HashMap<>();
        private MalletPreview source;
        private Set<BlockPos> removals = Set.of();
        private GhostFaceOrder material = GhostFaceOrder.EMPTY;

        List<Face> nearestFirst(Vec3 camera) {
            return material.nearestFirst(camera);
        }

        void clear() {
            depth.clear();
            placement.clear();
            selection.clear();
            candidate.clear();
            clearTiles();
        }

        private void clearTiles() {
            tiles.clear();
            source = null;
            removals = Set.of();
            material = GhostFaceOrder.EMPTY;
        }

        /** Geometry changes affect the changed voxel and only its six face neighbors. */
        static Set<BlockPos> dirty(Set<BlockPos> before, Set<BlockPos> after, Set<BlockPos> changed) {
            var dirty = new HashSet<BlockPos>();
            for (BlockPos pos : before) if (!after.contains(pos)) touch(dirty,after,pos);
            for (BlockPos pos : after) if (!before.contains(pos) || changed.contains(pos)) touch(dirty,after,pos);
            return dirty;
        }

        private static void touch(Set<BlockPos> dirty, Set<BlockPos> after, BlockPos pos) {
            if (after.contains(pos)) dirty.add(pos);
            for (var side : DIRECTIONS) {
                BlockPos adjacent = pos.relative(side);
                if (after.contains(adjacent)) dirty.add(adjacent);
            }
        }

        List<Face> update(MalletPreview preview, Set<BlockPos> cutting) {
            if (source != null && removals.equals(cutting) && source.placements().equals(preview.placements())
                    && source.blocked().equals(preview.blocked())
                    && source.selected().equals(preview.selected())) return material.faces;
            if (preview.placements().isEmpty() && cutting.isEmpty()) {
                clearTiles();
                return material.faces;
            }
            var mc = Minecraft.getInstance();
            if (mc.level == null) {
                clearTiles();
                return material.faces;
            }
            var blocks = new LinkedHashMap<BlockPos,BlockState>();
            preview.placements().forEach((point,id) -> blocks.put(
                    new BlockPos(point.x(),point.y(),point.z()), WorkshopStates.decode(id)));
            preview.blocked().forEach(blocks::remove);
            if (!MalletControls.transforms(preview.mode())) preview.selected().forEach(blocks::remove);
            // A light neutral model keeps the warning visible even over very dark blocks.
            for (var pos : cutting)
                blocks.put(pos,WorkshopStates.decode("minecraft:white_wool"));
            var changed = new HashSet<BlockPos>();
            blocks.forEach((pos,state) -> {
                var tile = tiles.get(pos);
                if (tile != null && (tile.state() != state || tile.removal() != cutting.contains(pos))) changed.add(pos);
            });
            var dirty = tiles.isEmpty() ? blocks.keySet() : dirty(tiles.keySet(),blocks.keySet(),changed);
            tiles.keySet().retainAll(blocks.keySet());
            var result = new ArrayList<Face>();
            for (var pos : dirty) {
                var state = blocks.get(pos);
                int hidden = 0;
                for (var side : DIRECTIONS) {
                    var neighbor = pos.relative(side);
                    var adjacent = blocks.get(neighbor);
                    if (adjacent != null && adjacent.isCollisionShapeFullBlock(mc.level,neighbor))
                        hidden |= 1 << side.ordinal();
                }
                var tile = tiles.get(pos);
                boolean removal = cutting.contains(pos);
                if (tile == null || tile.removal() != removal || tile.state() != state || tile.hidden() != hidden) {
                    tile = new Tile(state,hidden,removal,bake(mc,pos,state,hidden,removal));
                    tiles.put(pos,tile);
                }
            }
            for (var pos : blocks.keySet()) result.addAll(tiles.get(pos).faces());
            source = preview;
            removals = OutlineEdges.snapshot(cutting);
            material = new GhostFaceOrder(result);
            return material.faces;
        }
    }

    private static List<Face> bake(Minecraft mc, BlockPos pos, BlockState state, int hidden, boolean removal) {
        var faces = new ArrayList<Face>();
        var random = RandomSource.create(0);
        //? if >=26.1 {
        var parts = new ArrayList<BlockStateModelPart>();
        //?}
        long seed = state.getSeed(pos);
        //? if >=26.1 {
        random.setSeed(seed);
        mc.getModelManager().getBlockStateModelSet().get(state).collectParts(random, parts);
        //?} else {
        /*var model = mc.getBlockRenderer().getBlockModel(state);
        *///?}
        // A null cull direction includes inset slab and stair surfaces.
        for (var side : SIDES) {
            if (side != null && (hidden & (1 << side.ordinal())) != 0) continue;
            //? if >=26.1 {
            for (var part : parts) for (var quad : part.getQuads(side)) {
                int color = 0xffffff;
                if (quad.materialInfo().isTinted()) {
                    var tint = mc.getBlockColors().getTintSource(state,quad.materialInfo().tintIndex());
                    if (tint != null) color = tint.colorInWorld(state,mc.level,pos);
                }
                Direction direction = quad.direction();
            //?} else {
            /*random.setSeed(seed);
            for (var quad : model.getQuads(state,side,random)) {
                int color = quad.isTinted() ? mc.getBlockColors().getColor(state,mc.level,pos,quad.getTintIndex()) : 0xffffff;
                Direction direction = quad.getDirection();
            *///?}
                int shade = switch (direction) {
                    case UP -> 100;
                    case DOWN -> 58;
                    case NORTH, SOUTH -> 88;
                    case EAST, WEST -> 74;
                };
                int r = (color >> 16 & 255) * shade / 100;
                int g = (color >> 8 & 255) * shade / 100;
                int b = (color & 255) * shade / 100;
                faces.add(new Face(pos,quad,removal ? 0x73ff1717 : MATERIAL_ALPHA | r << 16 | g << 8 | b));
            }
        }
        return List.copyOf(faces);
    }

    private static final Direction[] DIRECTIONS = Direction.values();
    private static final Direction[] SIDES = Arrays.copyOf(DIRECTIONS, 7);

    private static void arrow(List<Line> lines, List<BlockPos> cells, List<BlockPos> removed, Direction direction) {
        var x = cells.stream().mapToInt(BlockPos::getX).summaryStatistics();
        var z = cells.stream().mapToInt(BlockPos::getZ).summaryStatistics();
        double cx = (x.getMin() + x.getMax() + 1) / 2.0;
        double cz = (z.getMin() + z.getMax() + 1) / 2.0;
        // A shrinking wall still occupies its original height until the player confirms.
        double y = java.util.stream.Stream.concat(cells.stream(), removed.stream())
                .mapToInt(BlockPos::getY).max().orElseThrow() + 1.45;
        int dx = direction.getStepX(), dz = direction.getStepZ();
        double tx = cx + .8 * dx, tz = cz + .8 * dz;
        lines.add(new Line(cx - .8 * dx, y, cz - .8 * dz, tx, y, tz, WheelPalette.HONEY));
        for (int sign = -1; sign <= 1; sign += 2) {
            lines.add(new Line(tx, y, tz, cx + .3 * dx + sign * .35 * dz, y,
                    cz + .3 * dz - sign * .35 * dx, WheelPalette.HONEY));
        }
    }
}
