package net.j40climb.mallet.client;

import java.util.*;
import net.j40climb.mallet.MalletPreview;
import net.j40climb.mallet.WorkshopStates;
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

/** Only the exposed faces and outer edges of each group are needed to render the preview. */
public record MalletGhost(List<Line> lines, List<Face> faces) {
    static final int BORDER = 0x80ffffff;
    private static final int MATERIAL_ALPHA = Math.round(255 * 0.70f) << 24;
    static final int CUT = 0xffff9245, BLOCKED = 0xffff4444;
    public record Face(BlockPos pos, BakedQuad quad, int color) {}

    static MalletGhost build(MalletPreview preview, Direction arrowDirection) {
        var lines = new ArrayList<Line>();
        var faces = new ArrayList<Face>();
        var placing = new HashSet<>(preview.footprint());
        var cutting = new HashSet<>(preview.removed());
        var blocked = new HashSet<>(preview.blocked());
        if (preview.mode().equals("break") || preview.mode().equals("opening")) cutting.addAll(placing);
        placing.removeAll(cutting);
        placing.removeAll(blocked);
        cutting.removeAll(blocked);
        WorkshopTarget.trace(lines, placing, BORDER);
        WorkshopTarget.trace(lines, preview.extension(), WheelPalette.HONEY);
        WorkshopTarget.trace(lines, cutting, CUT);
        WorkshopTarget.trace(lines, blocked, BLOCKED);
        var blocks = new HashMap<BlockPos,BlockState>();
        preview.placements().forEach((point, id) -> {
            var pos = new BlockPos(point.x(), point.y(), point.z());
            if (placing.contains(pos)) blocks.put(pos, WorkshopStates.decode(id));
        });
        collect(faces, blocks);
        if (!placing.isEmpty() && MalletControls.adjustable(preview.shape()))
            arrow(lines, preview.footprint(), preview.removed(), arrowDirection);
        return new MalletGhost(List.copyOf(lines), List.copyOf(faces));
    }

    // Resolve models once per changed preview. Keep the render callback independent
    // of the live level, offhand and player rotation.
    private static void collect(List<Face> faces, Map<BlockPos, BlockState> blocks) {
        var mc = Minecraft.getInstance();
        if (blocks.isEmpty() || mc.level == null) return;
        var random = RandomSource.create(0);
        //? if >=26.1 {
        var parts = new ArrayList<BlockStateModelPart>();
        //?}
        blocks.forEach((pos, state) -> {
            long seed = state.getSeed(pos);
            //? if >=26.1 {
            parts.clear();
            random.setSeed(seed);
            mc.getModelManager().getBlockStateModelSet().get(state).collectParts(random, parts);
            //?} else {
            /*var model = mc.getBlockRenderer().getBlockModel(state);
            *///?}
            // A null cull direction includes inset slab and stair surfaces.
            for (var side : SIDES) {
                if (side != null) {
                    var neighbor = pos.relative(side);
                    var adjacent = blocks.get(neighbor);
                    if (adjacent != null && adjacent.isCollisionShapeFullBlock(mc.level, neighbor)) continue;
                }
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
                    faces.add(new Face(pos,quad,MATERIAL_ALPHA | r << 16 | g << 8 | b));
                }
            }
        });
    }

    private static final Direction[] SIDES = Arrays.copyOf(Direction.values(), 7);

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
