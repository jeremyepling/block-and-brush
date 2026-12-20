package net.j40climb.mallet.client;

import static net.j40climb.mallet.client.BrushPlaytest.require;
import static net.j40climb.mallet.client.MalletWheelInput.screen;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.j40climb.mallet.ToolTarget;
import net.j40climb.mallet.WorkshopStates;
import net.j40climb.mallet.brush.BrushPreview;
import net.j40climb.mallet.brush.PaletteBuilder;
import net.j40climb.mallet.brush.Pigments;
import net.j40climb.mallet.edit.Plan.Point;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Select both endpoints in the real picker. Only the original blank wall is placed by the fixture. */
final class PalettePlaytest {
    private static final BlockPos CENTER = new BlockPos(7, 156, 14);
    private static final int HALF_WIDTH = 15, HALF_HEIGHT = 8, CELLS = 31 * 17;
    private static final BlockState BLANK = WorkshopStates.decode("minecraft:magenta_concrete");
    private final BrushPlaytest test;
    private BrushPreview preview;

    PalettePlaytest(BrushPlaytest test) {
        this.test = test;
    }

    void steps() {
        test.server("prepare the Creative palette studio in clear daylight", p -> {
            var level = PlaytestWorld.level(p);
            p.setGameMode(GameType.CREATIVE);
            p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            p.inventoryMenu.broadcastChanges();
            PlaytestWorld.freezeTimeAndWeather(p);
            // The backdrop is one block behind the selection so it won't join the exposed plane.
            var backdrop = WorkshopStates.decode("minecraft:black_concrete");
            for (var pos : BlockPos.betweenClosed(CENTER.offset(-19, -11, 1), CENTER.offset(19, 11, 1)))
                level.setBlock(pos, backdrop, Block.UPDATE_CLIENTS);
            level.setBlock(new BlockPos(7, 154, -5), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
            return PlaytestWorld.teleport(p, level, 7.5, 155, -4.5, 0);
        });
        test.client("frame the 31 by 17 wall at eye level", mc -> {
            if (mc.gameMode.getPlayerMode() != GameType.CREATIVE || !mc.player.getOffhandItem().isEmpty()) return false;
            mc.options.fov().set(54);
            return true;
        });
        wall("stone", "calcite", "tuff", true);
        wall("brown", "birch_planks", "dark_oak_wood", false);
        wall("red", "red_wool", "nether_bricks", false);
        wall("teal", "light_blue_concrete", "dark_prismarine", false);
        test.client("Palette Builder complete", mc -> screen(mc) == null && BrushTerrain.current() == null);
    }

    private static Iterable<BlockPos> wall() {
        return BlockPos.betweenClosed(CENTER.offset(-HALF_WIDTH, -HALF_HEIGHT, 0), CENTER.offset(HALF_WIDTH, HALF_HEIGHT, 0));
    }

    private void wall(String name, String start, String end, boolean captureTab) {
        test.server("reset the blank canvas for " + name, p -> {
            for (var pos : wall()) p.level().setBlock(pos, BLANK, Block.UPDATE_CLIENTS);
            return true;
        });
        test.select(0);
        test.client("aim at the blank wall for " + name, mc -> {
            var hit = ToolTarget.pick(mc.player);
            if (hit == null || !hit.getBlockPos().equals(CENTER) || !matches(mc.level, null)) return false;
            PlaytestFrame.hideGui(mc, false);
            return true;
        });
        test.openEditor();
        test.click("open Palette", 89, 32);
        endpoint("minecraft:" + start, 28);
        endpoint("minecraft:" + end, 112);
        test.click("generate seven Textured stops for " + name, 45, 151);
        test.client("receive the complete ordered " + name + " preview", mc -> {
            var next = ((BrushScreen) screen(mc)).preview();
            var settings = next.settings();
            if (!settings.tuning().ordered() || !settings.mix().getFirst().equals("minecraft:" + start)) return false;
            var expected = PaletteBuilder.generate("minecraft:" + start, "minecraft:" + end, 7,
                    PaletteBuilder.Style.TEXTURED, 0, Map.of(), Set.of(), true);
            require(next.creative() && next.message().isBlank() && next.blocked().isEmpty(),
                    "Invalid Creative preview: " + next.message());
            require(settings.pattern().equals("vertical") && settings.mix().equals(expected)
                    && expected.size() == 7 && expected.getLast().equals("minecraft:" + end),
                    "Wrong Textured settings: " + settings);
            var terrain = BrushTerrain.current();
            require(next.blocks().size() == CELLS && terrain != null && terrain.size() == CELLS,
                    "Expected a full preview of " + CELLS + " blocks");
            var used = new HashSet<String>();
            var centerRow = new HashSet<String>();
            for (var pos : wall()) {
                var state = proposed(next, pos);
                require(terrain.get(pos.asLong()) == state, "Wrong rendered block at " + pos);
                var id = Pigments.swatch(next.blocks().get(point(pos)));
                int row = CENTER.getY() + HALF_HEIGHT - pos.getY();
                int stop = expected.indexOf(id);
                // Interior rows can blend past an integer stop. The outer rows stay exact.
                double index = row * 6.0 / (2 * HALF_HEIGHT);
                double tolerance = row == 0 || row == 2 * HALF_HEIGHT ? 0 : 1.5;
                require(stop >= 0 && Math.abs(stop - index) <= tolerance, "Wrong gradient stop at " + pos + ": " + id);
                used.add(id);
                if (row == HALF_HEIGHT) centerRow.add(id);
            }
            require(used.size() == 7, "Missing gradient stops: " + used);
            if (name.equals("stone"))
                require(centerRow.size() > 1, "Unmixed center stripe: " + centerRow + " at seed " + settings.seed());
            LogUtils.getLogger().info("Palette Builder {} stops {} stroke seed {}", name, settings.mix(), settings.seed());
            preview = next;
            PlaytestInput.move(mc, 300, 150);
            return true;
        });
        test.server("Generate left the " + name + " wall unpainted", p -> {
            require(matches(p.level(), null), "Palette preview changed the server world before Apply");
            return true;
        });
        if (captureTab) {
            test.client("clear initial recipe toasts before capturing Palette", mc -> {
                //? if >=26.3 {
                /*mc.gui.toastManager().clear();
                *///?} else {
                mc.getToastManager().clear();
                //?}
                return true;
            });
            test.frame("palette-tab", image -> BrushPlaytest.tabIndicator(image, 69, 42, true)
                    && BrushPlaytest.tabIndicator(image, 109, 42, true) && painted(image, true));
        }
        test.click("apply the " + name + " palette", 120, -15);
        test.server("verify every applied " + name + " block against the preview", p -> matches(p.level(), preview));
        test.client("receive the applied " + name + " wall with no preview", mc -> screen(mc) == null
                && BrushClient.selection() == null && BrushTerrain.current() == null && matches(mc.level, preview));
        test.select(1);
        test.client("hide HUD and brush outlines for " + name, mc -> {
            PlaytestFrame.hideGui(mc, true);
            if (captureTab) PlaytestFrame.resize(mc, 1920, 1080);
            return true;
        });
        test.frame("palette-" + name + "-applied", image -> image.getWidth() == 1920 && image.getHeight() == 1080
                && painted(image, false));
    }

    private void endpoint(String id, int x) {
        test.click("open endpoint picker for " + id, x, 59);
        test.click("show all endpoint materials", 156, 75);
        int[] page = {0};
        test.client("choose " + id, mc -> {
            var editor = (BrushScreen) screen(mc);
            int choice = editor.choiceIndex(id);
            require(choice >= 0, "Missing Palette picker entry " + id);
            int capacity = 7 * BrushLayout.pickerRows(editor.panelHeight(), BrushLayout.ALL_TOP);
            if (page[0] < choice / capacity) {
                if (PlaytestInput.click(editor, 150, editor.panelHeight() - BrushLayout.PAGER + 8)) page[0]++;
                return false;
            }
            int slot = choice % capacity;
            return PlaytestInput.click(editor, 17 + slot % 7 * 24, BrushLayout.ALL_TOP + 11 + slot / 7 * 23);
        });
    }

    private static Point point(BlockPos pos) {
        return new Point(pos.getX(), pos.getY(), pos.getZ());
    }

    private static BlockState proposed(BrushPreview next, BlockPos pos) {
        var id = next.blocks().get(point(pos));
        require(id != null, "Preview omitted " + pos);
        return WorkshopStates.decode(id);
    }

    private static boolean matches(Level level, BrushPreview expected) {
        for (var pos : wall())
            if (level.getBlockState(pos) != (expected == null ? BLANK : proposed(expected, pos))) return false;
        return true;
    }

    // Wait for the render workers to replace the blank mesh across the full width.
    private static boolean painted(NativeImage image, boolean sidebar) {
        int w = image.getWidth(), h = image.getHeight();
        for (int column = sidebar ? 35 : 10; column <= 90; column += 5) {
            int top = 0, bottom = 0;
            for (int i = -10; i <= 10; i++) {
                int x = w * column / 100 + i;
                top += brightness(PlaytestFrame.pixel(image, x, h * 8 / 100));
                bottom += brightness(PlaytestFrame.pixel(image, x, h * 93 / 100));
            }
            if (top - bottom < 21 * 40) return false;
        }
        return true;
    }

    private static int brightness(int rgb) {
        return (rgb >> 16 & 255) + (rgb >> 8 & 255) + (rgb & 255);
    }
}
