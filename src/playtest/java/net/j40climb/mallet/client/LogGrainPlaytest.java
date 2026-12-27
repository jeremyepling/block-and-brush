package net.j40climb.mallet.client;

import static net.j40climb.mallet.client.BrushPlaytest.require;
import static net.j40climb.mallet.client.MalletWheelInput.screen;
import static net.minecraft.core.Direction.Axis.X;
import static net.minecraft.core.Direction.Axis.Y;
import static net.minecraft.core.Direction.Axis.Z;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS;

import com.mojang.logging.LogUtils;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;
import net.j40climb.mallet.BrushMemory;
import net.j40climb.mallet.BrushNetwork;
import net.j40climb.mallet.DimensionProbe;
import net.j40climb.mallet.ToolTarget;
import net.j40climb.mallet.WorkshopStates;
import net.j40climb.mallet.brush.BrushPreview;
import net.j40climb.mallet.brush.BrushSettings;
import net.j40climb.mallet.brush.Pigments;
import net.j40climb.mallet.edit.Plan.Point;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** A north-facing wall where the displayed side must agree with the server's plan and edits. */
final class LogGrainPlaytest {
    private static final String DRIFTWOOD = "florafauna:stripped_driftwood_log";
    private static final String VANILLA_LOG = "minecraft:stripped_birch_log";
    private static final BlockPos SAMPLE = new BlockPos(7, 102, 12);
    private static final BlockPos SAME_END = SAMPLE.east(), SAME_SIDE = SAMPLE.east(2);
    private static final BlockPos OTHER_END = SAMPLE.east(3), STONE = SAMPLE.east(4);
    // Check the depth-axis log first, including when the server omitted it from the edit map.
    private static final List<BlockPos> WALL = List.of(SAME_END, SAMPLE, SAME_SIDE, OTHER_END, STONE);

    private final BrushPlaytest test;
    private final String log;

    LogGrainPlaytest(BrushPlaytest test, boolean floraFauna) {
        this.test = test;
        // The client is running and mod registration is complete when Brush Studio creates the fixture.
        boolean hasDriftwood = BuiltInRegistries.BLOCK.getOptional(Identifier.parse(DRIFTWOOD)).isPresent();
        log = hasDriftwood ? DRIFTWOOD : VANILLA_LOG;
        if (floraFauna && !hasDriftwood)
            LogUtils.getLogger().warn("Log grain: FloraFauna jar supplied but {} is not registered. Running the full grain case with {}.",
                    DRIFTWOOD, VANILLA_LOG);
    }

    void steps() {
        manual("explicit side", SAMPLE, log + "[axis=y]", List.of(Y, Y, Y, Y, Y));
        freshTexture();
        manual("manual rings", STONE, log, List.of(Z, Z, Z, Z, Z));
        blend();
        test.client("Log grain complete", mc -> screen(mc) == null && BrushClient.selection() == null);
    }

    private void prepare(String name, BlockPos aim) {
        test.select(0);
        test.server("build the original mixed-axis wall for " + name, p -> {
            var level = PlaytestWorld.level(p);
            require(!log().isAir() && log().hasProperty(AXIS) && WorkshopStates.supported(log()),
                    "Expected a registered, paintable log: " + log);
            p.setGameMode(GameType.CREATIVE);
            p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            DimensionProbe.freshBlendBrush(p);
            for (var pos : WALL) level.setBlock(pos, original(pos), Block.UPDATE_CLIENTS);
            level.setBlock(new BlockPos(aim.getX(), 100, 8), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
            LogUtils.getLogger().info("Log grain {} uses {}", name, log);
            return PlaytestWorld.teleport(p, level, aim.getX() + .5, 101, 8.5, 0);
        });
        test.client("receive the original wall and aim for " + name, mc -> {
            var hit = ToolTarget.pick(mc.player);
            return mc.gameMode.getPlayerMode() == GameType.CREATIVE && mc.player.getOffhandItem().isEmpty()
                    && BrushMemory.entries(mc.player.getMainHandItem()).isEmpty()
                    && WALL.stream().allMatch(pos -> mc.level.getBlockState(pos) == original(pos))
                    && hit != null && hit.getBlockPos().equals(aim) && hit.getDirection() == Direction.NORTH;
        });
        test.openEditor();
    }

    private void manual(String name, BlockPos aim, String choice, List<Direction.Axis> axes) {
        prepare(name, aim);
        var setting = BrushSettings.defaults("paint", List.of(choice), 346);
        test.client("send the controlled " + name + " swatch", mc -> {
            var preview = ((BrushScreen) screen(mc)).preview();
            BrushNetwork.send("sidebar", preview.id(), setting, BrushClient.editorRequest(mc));
            return true;
        });
        test.client("check every planned axis for " + name, mc -> {
            var preview = ((BrushScreen) screen(mc)).preview();
            if (!preview.settings().equals(setting) || !preview.equals(BrushClient.selection())) return false;
            requireSelection(preview);
            require(WorkshopStates.decode(preview.source()) == original(aim), "Wrong source face for " + name + ": " + preview.source());
            var faces = new SwatchFace(preview, false);
            boolean displaysSide = faces.textureKey(choice).equals(faces.textureKey(log + "[axis=y]"));
            require(displaysSide == (aim.equals(SAMPLE)), "Wrong displayed face for " + name + ": " + choice);
            for (int i = 0; i < WALL.size(); i++) {
                var pos = WALL.get(i);
                var state = planned(preview, pos);
                require(state == log().setValue(AXIS, axes.get(i)), "Wrong " + name + " preview axis at " + pos + ": " + state);
            }
            return true;
        });
        apply(name, axes);
    }

    private void freshTexture() {
        prepare("fresh Texture", SAMPLE);
        var sampled = new BrushPreview[1];
        var axes = new Direction.Axis[WALL.size()];
        test.client("fresh J samples the visible side of the log", mc -> {
            var preview = ((BrushScreen) screen(mc)).preview();
            if (preview.requestPalette() || !preview.equals(BrushClient.selection())) return false;
            requireSelection(preview);
            require(preview.settings().pattern().equals("blend") && preview.settings().wheelMode().equals("texture")
                    && WorkshopStates.decode(preview.source()) == original(SAMPLE), "Wrong fresh Texture anchor: " + preview);
            var choice = preview.settings().mix().getFirst();
            var faces = new SwatchFace(preview, false);
            require(Pigments.swatch(choice).equals(log) && faces.textureKey(choice).equals(faces.textureKey(log + "[axis=y]")),
                    "The first sampled swatch must show the side of " + log + ": " + choice);
            sampled[0] = preview;
            return true;
        });
        // Solid uses the first sampled swatch at every cell so the Blend seed cannot hide an end face.
        test.pattern("flat");
        test.client("the sampled side stays a side at every planned wall cell", mc -> {
            var preview = ((BrushScreen) screen(mc)).preview();
            if (!preview.settings().mode().equals("paint") || preview.id() == sampled[0].id()
                    || !preview.equals(BrushClient.selection())) return false;
            requireSelection(preview);
            require(preview.settings().mix().getFirst().equals(sampled[0].settings().mix().getFirst()),
                    "Solid replaced the sampled swatch: " + preview.settings());
            var terrain = BrushTerrain.current();
            for (int i = 0; i < WALL.size(); i++) {
                var pos = WALL.get(i);
                var state = planned(preview, pos);
                require(state.is(log().getBlock()) && state.getValue(AXIS) != Z,
                        "The sampled side showed rings or left the wrong material at " + pos + ": " + state);
                if (preview.blocks().containsKey(point(pos)))
                    require(terrain != null && terrain.get(pos.asLong()) == state, "Wrong rendered preview state at " + pos);
                axes[i] = state.getValue(AXIS);
            }
            return true;
        });
        apply("fresh Texture sample", Arrays.asList(axes));
    }

    private void blend() {
        String name = "five-swatch Blend";
        String bone = "minecraft:bone_block";
        var colors = List.of(log, "minecraft:quartz_bricks", "minecraft:smooth_quartz", bone, "minecraft:calcite");
        // With this layout the two depth-axis cells receive the log and the bone, respectively.
        var setting = new BrushSettings("texture", "blend", colors, false, 100, 2,
                BrushSettings.DEFAULT_REACH, 1518L, BrushSettings.Tuning.DEFAULT).withColors(colors);
        Supplier<List<BlockState>> expected = () -> List.of(log().setValue(AXIS, Y), Blocks.SMOOTH_QUARTZ.defaultBlockState(),
                Blocks.QUARTZ_BRICKS.defaultBlockState(), Blocks.BONE_BLOCK.defaultBlockState().setValue(AXIS, Y),
                Blocks.CALCITE.defaultBlockState());
        prepare(name, SAMPLE);
        test.client("set the five-swatch Blend without rotating either bare swatch", mc -> {
            var preview = ((BrushScreen) screen(mc)).preview();
            require(preview.settings().mix().getFirst().equals(log), "Expected the bare sampled log: " + preview.settings());
            BrushNetwork.send("sidebar", preview.id(), setting, BrushClient.editorRequest(mc));
            return true;
        });
        test.client("the Blend plans the displayed log and bone sides at the two depth-axis cells", mc -> {
            var preview = ((BrushScreen) screen(mc)).preview();
            if (!preview.settings().equals(setting) || !preview.equals(BrushClient.selection())) return false;
            requireSelection(preview);
            require(WorkshopStates.decode(preview.source()) == original(SAMPLE), "Wrong reference face for the Blend: " + preview.source());
            var faces = new SwatchFace(preview, false);
            require(faces.textureKey(log).equals(faces.textureKey(log + "[axis=y]")), "The bare log swatch lost its side");
            require(faces.textureKey(bone).equals(faces.textureKey(bone + "[axis=y]"))
                    && !faces.textureKey(bone).equals(faces.textureKey(bone + "[axis=z]")), "The bare bone swatch lost its side");
            var states = expected.get();
            var terrain = BrushTerrain.current();
            for (int i = 0; i < WALL.size(); i++) {
                var pos = WALL.get(i);
                var state = planned(preview, pos);
                require(state == states.get(i), "Wrong Blend preview at " + pos + ": " + state + ", expected " + states.get(i));
                require(terrain != null && terrain.get(pos.asLong()) == state, "Wrong rendered Blend preview at " + pos);
            }
            return true;
        });
        apply(name, expected);
    }

    private static void requireSelection(BrushPreview preview) {
        require(preview.creative() && preview.face() == Direction.NORTH && WorkshopTarget.selectedCount() == WALL.size()
                && preview.blocked().isEmpty(), "Expected the five unblocked north-facing wall cells: " + preview);
        require(preview.blocks().keySet().stream().allMatch(point -> WALL.stream().anyMatch(pos -> point(pos).equals(point))),
                "Preview reached outside the wall: " + preview.blocks());
    }

    private void apply(String name, List<Direction.Axis> axes) {
        apply(name, () -> axes.stream().map(axis -> log().setValue(AXIS, axis)).toList());
    }

    private void apply(String name, Supplier<List<BlockState>> expectedStates) {
        test.server("the original wall remains untouched before " + name + " Apply", p -> {
            var level = PlaytestWorld.level(p);
            for (var pos : WALL) require(level.getBlockState(pos) == original(pos), "Preview changed the wall at " + pos);
            return true;
        });
        test.apply("Apply " + name);
        test.client("receive completion for " + name, mc -> screen(mc) == null
                && BrushClient.selection() == null && BrushTerrain.current() == null);
        test.server("verify every committed " + name + " axis", p -> {
            DimensionProbe.brushCleared(p);
            var level = PlaytestWorld.level(p);
            var states = expectedStates.get();
            for (int i = 0; i < WALL.size(); i++) {
                var pos = WALL.get(i);
                var expected = states.get(i);
                require(level.getBlockState(pos) == expected,
                        "Wrong committed " + name + " state at " + pos + ": " + level.getBlockState(pos) + ", expected " + expected);
            }
            return true;
        });
        test.client("receive the committed " + name + " wall", mc -> matches(mc.level, expectedStates.get()));
    }

    private static boolean matches(Level level, List<BlockState> states) {
        for (int i = 0; i < WALL.size(); i++)
            if (level.getBlockState(WALL.get(i)) != states.get(i)) return false;
        return true;
    }

    private BlockState original(BlockPos pos) {
        if (pos.equals(STONE)) return Blocks.STONE.defaultBlockState();
        if (pos.equals(OTHER_END)) return Blocks.STRIPPED_OAK_LOG.defaultBlockState().setValue(AXIS, Z);
        if (pos.equals(SAME_END)) return log().setValue(AXIS, Z);
        return log().setValue(AXIS, pos.equals(SAME_SIDE) ? X : Y);
    }

    private BlockState log() {
        return BuiltInRegistries.BLOCK.getOptional(Identifier.parse(log)).orElseThrow().defaultBlockState();
    }

    private BlockState planned(BrushPreview preview, BlockPos pos) {
        var edit = preview.blocks().get(point(pos));
        return edit == null ? original(pos) : WorkshopStates.decode(edit);
    }

    private static Point point(BlockPos pos) { return new Point(pos.getX(), pos.getY(), pos.getZ()); }
}
