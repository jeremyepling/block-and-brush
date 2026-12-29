package net.j40climb.mallet;

import net.j40climb.mallet.brush.Pigments;
import net.j40climb.mallet.edit.ChiselPlanner;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.EmptyBlockGetter;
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
record ChiselMaterials(ChiselSettings settings, String base, String wall, String fence, String accent) {
    ChiselMaterials(ChiselSettings settings, String base, String wall, String fence) {
        this(settings, base, wall, fence, base);
    }

    ChiselMaterials(ChiselSettings settings, String base) {
        this(settings,base,base,base);
    }

    static ChiselMaterials of(ServerPlayer player, ChiselSettings settings) {
        var held = player.getOffhandItem();
        var mode = settings.mode();
        if (!settings.usesOffhand()) return new ChiselMaterials(settings, Plan.AIR);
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
        if (settings.mix() && mode.fixedVolume()) {
            String choice = companion(Plan.item(id), WorkshopStates.materials(), ToolItem.creativeBuilding(player), ChiselMaterials::tone);
            return new ChiselMaterials(settings, id, id, id, WorkshopStates.material(WorkshopStates.block(choice)));
        }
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

    // The server cannot see a resource pack. Use measured face colors when available,
    // and the registered map color for blocks outside the measured set.
    private static Pigments.Tone tone(String item) {
        if (Pigments.paintable(item, true)) return Pigments.Tone.of(Pigments.rgb(item));
        var state = WorkshopStates.block(item).defaultBlockState();
        return Pigments.Tone.of(state.getMapColor(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).col);
    }

    static String companion(String base, Iterable<String> choices, boolean creative,
                            java.util.function.Function<String, Pigments.Tone> tones) {
        var source = tones.apply(base);
        var shape = Pigments.paletteShape(base);
        double best = Double.POSITIVE_INFINITY;
        String result = base;
        for (String item : choices) {
            if (item.equals(base) || Pigments.paletteShape(item) != shape || !Pigments.suggestible(item, creative)) continue;
            var c = tones.apply(item);
            double tint = Math.hypot(c.a() - source.a(), c.b() - source.b());
            // Aim for a small but visible change of value, keeping the hue close.
            double cost = Math.hypot(Math.abs(source.l() - c.l()) - .045, 1.5 * tint);
            if (cost < best) {
                result = item;
                best = cost;
            }
        }
        return result;
    }

    String stableAccent(boolean creative) {
        var choices = WorkshopStates.materials().stream()
                .filter(item -> !(WorkshopStates.block(item) instanceof net.minecraft.world.level.block.FallingBlock))
                .toList();
        String choice = companion(Plan.item(base), choices, creative, ChiselMaterials::tone);
        return WorkshopStates.material(WorkshopStates.block(choice));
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
        if (settings.mix() && Noise.field(voxel.point(), settings.seed(), 2) > .65) return accent;
        return base;
    }
}
