package net.j40climb.mallet.client;

import static net.j40climb.mallet.client.BrushPlaytest.require;
import static net.j40climb.mallet.client.MalletWheelInput.screen;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.logging.LogUtils;
import java.util.List;
import java.util.TreeMap;
import net.j40climb.mallet.BrushMemory;
import net.j40climb.mallet.BrushNetwork;
import net.j40climb.mallet.DimensionProbe;
import net.j40climb.mallet.ToolTarget;
import net.j40climb.mallet.WorkshopStates;
import net.j40climb.mallet.brush.BrushPreview;
import net.j40climb.mallet.brush.BrushSettings;
import net.j40climb.mallet.brush.PaletteBuilder;
import net.j40climb.mallet.edit.Plan.Point;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
//? if >=26.1 {
import net.minecraft.world.level.gamerules.GameRules;
//?} else {
/*import net.minecraft.world.level.GameRules;
*///?}

/** Matched captures of the actual fresh Texture brush across supported source walls. */
final class SurfaceWallsPlaytest {
    private static final List<String> SOURCES = List.of("mud_bricks", "stone", "end_stone", "warped_wart_block",
            "polished_tuff", "brown_wool", "oxidized_copper", "smooth_quartz", "cut_copper", "tuff", "gravel", "polished_deepslate");
    static final BlockPos CENTER = new BlockPos(7, 156, 14);
    static final int HALF_WIDTH = 15, HALF_HEIGHT = 8;
    private static final int CELLS = (2 * HALF_WIDTH + 1) * (2 * HALF_HEIGHT + 1);
    static final int WIDTH = 1920, HEIGHT = 1080;
    static final long LAYOUT_SEED = 54822;

    private final BrushPlaytest test;

    SurfaceWallsPlaytest(BrushPlaytest test) { this.test = test; }

    void steps() {
        prepareGallery(test);
        for (int i = 0; i < SOURCES.size(); i++) sample(i + 1, SOURCES.get(i));
        test.client("Surface walls complete", mc -> screen(mc) == null && BrushClient.selection() == null);
    }

    static void prepareGallery(BrushPlaytest test) {
        test.server("prepare the supported surface gallery in daylight", p -> {
            var level = PlaytestWorld.level(p);
            p.setGameMode(GameType.CREATIVE);
            p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            p.inventoryMenu.broadcastChanges();
            PlaytestWorld.freezeTimeAndWeather(p);
            // Preserve the exact applied palette while the camera settles, including unwaxed copper.
            //? if >=26.1 {
            level.getGameRules().set(GameRules.RANDOM_TICK_SPEED, 0, level.getServer());
            //?} else {
            /*level.getGameRules().getRule(GameRules.RULE_RANDOMTICKING).set(0, level.getServer());
            *///?}
            var background = WorkshopStates.decode("minecraft:gray_concrete");
            for (var pos : BlockPos.betweenClosed(CENTER.offset(-19, -11, 1), CENTER.offset(19, 11, 1)))
                level.setBlock(pos, background, Block.UPDATE_CLIENTS);
            for (var pos : BlockPos.betweenClosed(CENTER.offset(-HALF_WIDTH, -HALF_HEIGHT - 1, -1),
                    CENTER.offset(HALF_WIDTH, -HALF_HEIGHT - 1, 0)))
                level.setBlock(pos, background, Block.UPDATE_CLIENTS);
            level.setBlock(new BlockPos(7, 154, -5), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
            return PlaytestWorld.teleport(p, level, 7.5, 155, -4.5, 0);
        });
        test.client("set the matching 1920 by 1080 first-person wall camera", mc -> {
            if (mc.gameMode.getPlayerMode() != GameType.CREATIVE || !mc.player.getOffhandItem().isEmpty()) return false;
            require(mc.options.getCameraType().isFirstPerson(), "Surface comparison expects the default first-person camera");
            mc.options.fov().set(54);
            PlaytestFrame.resize(mc, WIDTH, HEIGHT);
            return true;
        });
    }

    private void sample(int index, String name) {
        String source = "minecraft:" + name;
        String capture = "surface-%02d-%s".formatted(index, name);
        var opening = new BrushPreview[1];
        var fixed = new BrushPreview[1];
        var style = new PaletteBuilder.Style[1];
        int[] paletteSeed = {0};
        test.select(0);
        test.server("build the " + name + " wall and equip a fresh Texture brush", p -> {
            for (var pos : wall()) p.level().setBlock(pos, WorkshopStates.decode(source), Block.UPDATE_CLIENTS);
            DimensionProbe.freshBlendBrush(p);
            return true;
        });
        test.client("receive the supported " + name + " wall and fresh brush", mc -> {
            if (!matches(mc.level, source, null) || !BrushMemory.entries(mc.player.getMainHandItem()).isEmpty()) return false;
            var hit = ToolTarget.pick(mc.player);
            if (hit == null || !hit.getBlockPos().equals(CENTER) || hit.getDirection() != Direction.NORTH) return false;
            PlaytestFrame.hideGui(mc, false);
            return true;
        });
        test.openEditor();
        test.client("read the actual fresh Blend opening for " + name, mc -> {
            var editor = (BrushScreen) screen(mc);
            var preview = editor.preview();
            if (preview.requestPalette() || !preview.equals(BrushClient.selection()) || WorkshopTarget.selectedCount() != CELLS) return false;
            require(preview.creative() && preview.support().supportsFalling() && source.equals(preview.source())
                    && preview.settings().pattern().equals("blend") && preview.settings().wheelMode().equals("texture"),
                    "Wrong fresh Texture selection: " + preview);
            opening[0] = preview;
            style[0] = editor.paletteStyle();
            paletteSeed[0] = editor.paletteSeed();
            var settings = preview.settings();
            if (name.equals("stone")) {
                var faces = new SwatchFace(preview, false);
                long textures = settings.paletteStrip().stream().map(faces::textureKey).distinct().count();
                require(textures > 1, "The sampled Stone wall needs several visible textures");
            }
            var seeded = new BrushSettings(settings.mode(), settings.pattern(), settings.mix(), settings.darker(),
                    settings.intensity(), settings.size(), settings.reach(), LAYOUT_SEED, settings.tuning());
            // Update only placement randomness through the normal client request. No palette reroll is issued.
            BrushNetwork.send("update", preview.id(), seeded, BrushClient.editorRequest(mc));
            return true;
        });
        test.client("verify the fixed seed uses the unchanged opening palette for " + name, mc -> {
            var editor = (BrushScreen) screen(mc);
            var preview = editor.preview();
            if (preview.id() == opening[0].id()) return false;
            var initial = opening[0].settings();
            var settings = preview.settings();
            require(preview.face() == Direction.NORTH && preview.source().equals(source) && WorkshopTarget.selectedCount() == CELLS
                    && editor.paletteStyle() == style[0] && editor.paletteSeed() == paletteSeed[0]
                    && settings.equals(new BrushSettings(initial.mode(), initial.pattern(), initial.mix(), initial.darker(),
                    initial.intensity(), initial.size(), initial.reach(), LAYOUT_SEED, initial.tuning()))
                    && preview.blocked().isEmpty() && preview.message().isBlank(), "The fixed seed changed the opening treatment");
            if (name.equals("stone")) require(!preview.blocks().isEmpty(), "The Stone positive control must plan actual edits");
            fixed[0] = preview;
            return true;
        });
        test.client("apply the unchanged opening Blend to " + name, mc -> {
            var editor = (BrushScreen) screen(mc);
            if (fixed[0].blocks().isEmpty()) {
                // A one-swatch opening can already match the source exactly.
                if (!PlaytestInput.press(editor, InputConstants.KEY_ESCAPE)) return false;
                return BrushClient.cancel(mc);
            }
            return PlaytestInput.click(editor, 123 * editor.scale(), (editor.panelHeight() - 13) * editor.scale());
        });
        test.client("receive the completed Apply for " + name, mc -> screen(mc) == null
                && BrushClient.selection() == null && BrushTerrain.current() == null);
        test.server("verify the committed " + name + " wall against its preview", p -> {
            DimensionProbe.brushCleared(p);
            requireAppliedWall(PlaytestWorld.level(p), source, fixed[0]);
            return true;
        });
        int[] settled = {0};
        int[] mismatched = {0};
        test.client("wait for the committed " + name + " wall to render", mc -> {
            String mismatch = firstMismatch(mc.level, source, fixed[0]);
            if (mismatch != null) {
                if (++mismatched[0] == 20) LogUtils.getLogger().warn("Surface {} is still waiting for {}", source, mismatch);
                return false;
            }
            PlaytestFrame.hideGui(mc, true);
            return ++settled[0] >= 20;
        });
        test.server("verify and count all " + name + " wall cells", p -> {
            requireAppliedWall(PlaytestWorld.level(p), source, fixed[0]);
            DimensionProbe.brushCleared(p);
            var counts = new TreeMap<String, Integer>();
            for (var pos : wall()) counts.merge(choice(source, fixed[0], pos), 1, Integer::sum);
            if (name.equals("stone")) require(counts.size() > 1 && counts.getOrDefault(source, 0) < CELLS,
                    "The committed Stone wall needs an applied companion and must not remain all stone");
            var countFields = counts.entrySet().stream().map(entry -> entry.getKey() + "=" + entry.getValue()).toList();
            var settings = fixed[0].settings();
            LogUtils.getLogger().info("SurfaceWall\t{}\t{}\t{}\t{}\t{}\t{}\t{}\t{}", capture, source, style[0],
                    settings.pattern(), settings.seed(), paletteSeed[0], String.join(",", settings.paletteStrip()),
                    String.join(",", countFields));
            return true;
        });
        test.select(8);
        test.client("verify both hands are empty before capturing " + name, mc ->
                mc.player.getMainHandItem().isEmpty() && mc.player.getOffhandItem().isEmpty());
        test.frame(capture, image -> image.getWidth() == WIDTH && image.getHeight() == HEIGHT);
    }

    static Iterable<BlockPos> wall() {
        return BlockPos.betweenClosed(CENTER.offset(-HALF_WIDTH, -HALF_HEIGHT, 0),
                CENTER.offset(HALF_WIDTH, HALF_HEIGHT, 0));
    }

    private static String choice(String source, BrushPreview preview, BlockPos pos) {
        return preview == null ? source : preview.blocks().getOrDefault(new Point(pos.getX(), pos.getY(), pos.getZ()), source);
    }

    private static boolean matches(Level level, String source, BrushPreview preview) {
        return firstMismatch(level, source, preview) == null;
    }

    private static void requireAppliedWall(Level level, String source, BrushPreview preview) {
        String mismatch = firstMismatch(level, source, preview);
        require(mismatch == null, "The authoritative " + source + " wall differs from its applied plan: " + mismatch);
    }

    private static String firstMismatch(Level level, String source, BrushPreview preview) {
        for (var pos : wall()) {
            var actual = level.getBlockState(pos);
            var expected = WorkshopStates.decode(choice(source, preview, pos));
            if (actual != expected) return pos.toShortString() + " expected " + expected + ", got " + actual;
        }
        return null;
    }
}
