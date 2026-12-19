package net.j40climb.mallet;

import net.j40climb.mallet.edit.ChiselPlanner;
import net.j40climb.mallet.edit.ChiselSettings;
import net.j40climb.mallet.edit.Noise;
import net.j40climb.mallet.edit.Plan;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;

import static net.j40climb.mallet.edit.ChiselSettings.*;

/** Resolve the offhand once. Both the preview and payment use the resulting plan. */
record ChiselMaterials(ChiselSettings settings, String base, String wall, String fence) {
    ChiselMaterials(ChiselSettings settings, String base) {
        this(settings,base,base,base);
    }

    static ChiselMaterials of(ServerPlayer player, ChiselSettings settings) {
        var held = player.getOffhandItem();
        var mode = settings.mode();
        if (settings.subtract() || mode == Mode.TRAIL && (settings.trail() == Trail.CARVE
                || settings.style() != Style.CUSTOM && settings.interior() != Border.CUSTOM
                && settings.edge() != Border.CUSTOM)) return new ChiselMaterials(settings, Plan.AIR);
        String id;
        if (held.isEmpty()) {
            id = switch (mode) {
                case BRANCH -> "minecraft:oak_log";
                case FORM -> "minecraft:stone";
                case FOLIAGE -> "minecraft:oak_leaves";
                case TRAIL -> throw new IllegalStateException("Hold a path material in your offhand");
            };
        } else if (held.getItem() instanceof BlockItem item) {
            id = BuildService.material(item.getBlock());
        } else throw new IllegalStateException("Hold a block in your offhand");
        if (settings.profile() == Profile.SOLID) return new ChiselMaterials(settings, id);
        // The offhand can override one component of a tapered branch. Use real catalog states
        // so connections, the material quote and undo all refer to the same blocks.
        var block = WorkshopStates.block(Plan.item(id));
        String wall = block instanceof WallBlock ? id : WorkshopStates.encode(Blocks.MUD_BRICK_WALL.defaultBlockState());
        var fence = block instanceof FenceBlock ? block : WorkshopStates.block(fenceItem(id));
        if (!(fence instanceof FenceBlock)) fence = Blocks.OAK_FENCE;
        return new ChiselMaterials(settings,block instanceof WallBlock || block instanceof FenceBlock
                ? "minecraft:oak_log" : id,wall,
                WorkshopStates.encode(fence.defaultBlockState()));
    }

    static String fenceItem(String state) {
        String id = Plan.item(state);
        if (id.endsWith("_fence")) return id;
        if (!wood(id)) return "minecraft:oak_fence";
        return id.substring(0,id.lastIndexOf('_')).replace("minecraft:stripped_","minecraft:") + "_fence";
    }

    static boolean wood(String state) {
        String id = Plan.item(state);
        return id.endsWith("_log") || id.endsWith("_wood") || id.endsWith("_stem") || id.endsWith("_hyphae");
    }

    static boolean terrain(BlockState state) {
        return WorkshopStates.supported(state) && WorkshopStates.buildingMaterial(state)
                && WorkshopStates.kind(state.getBlock()) == 0
                && !BlockConnections.connector(state);
    }

    String block(ChiselPlanner.Voxel voxel) {
        if (settings.mode() == Mode.BRANCH) {
            if (voxel.section() == Profile.WALL) return wall;
            if (voxel.section() == Profile.FENCE) return fence;
            return wood(base) && !"y".equals(voxel.axis()) ? base + "[axis=" + voxel.axis() + "]" : base;
        }
        if (settings.mode() == Mode.TRAIL) {
            var border = switch (voxel.band()) {
                case CENTER -> Border.MATCH;
                case INTERIOR -> settings.interior();
                case EDGE -> settings.edge();
            };
            if (border == Border.MOSS) return "minecraft:moss_block";
            if (border == Border.KEEP) return Plan.AIR; // Skip this column, even in Above.
            var style = border == Border.MATCH ? settings.style() : Style.valueOf(border.name());
            if (style == Style.CUSTOM) return base;
            int wear = switch (voxel.band()) {
                case CENTER -> settings.wear() + 30;
                case INTERIOR -> settings.wear();
                case EDGE -> settings.wear() - 30;
            };
            double sample = Noise.random(voxel.point(), settings.seed()) * 100;
            if (style == Style.STONE)
                return sample < wear ? "minecraft:stone" : sample < wear + 35
                        ? "minecraft:andesite" : "minecraft:cobblestone";
            return sample < wear ? "minecraft:dirt_path" : sample < wear + 35
                    ? "minecraft:coarse_dirt" : "minecraft:dirt";
        }
        if (settings.mix() && (settings.mode() == Mode.FORM || settings.mode() == Mode.FOLIAGE)
                && Noise.field(voxel.point(), settings.seed(), 2) > .65) {
            if (settings.mode() == Mode.FOLIAGE && base.endsWith("_leaves"))
                return base.equals("minecraft:oak_leaves") ? "minecraft:birch_leaves" : "minecraft:oak_leaves";
            return base.equals("minecraft:andesite") ? "minecraft:stone" : "minecraft:andesite";
        }
        return base;
    }
}
