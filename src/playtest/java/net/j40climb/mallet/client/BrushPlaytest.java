package net.j40climb.mallet.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import java.util.function.Predicate;
import net.j40climb.mallet.ToolItem;
import net.j40climb.mallet.ToolTarget;
import net.j40climb.mallet.WorkshopStates;
import net.j40climb.mallet.brush.BrushPreview;
import net.j40climb.mallet.brush.Pigments;
import net.j40climb.mallet.edit.Plan.Point;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.BlockHitResult;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;

/** 26.1.2 only. Runs in a fresh game directory, never included in the mod jar. */
public final class BrushPlaytest {
    private static final Logger LOG = LogUtils.getLogger();
    private static final Identifier BRUSH = Identifier.fromNamespaceAndPath(ToolItem.MOD_ID, "paintbrush");
    private static final String RED = "minecraft:red_wool", WHITE = "minecraft:white_wool", BLUE = "minecraft:blue_wool";
    static final BlockPos AIM = new BlockPos(7, 102, 4);
    private static final KeyEvent SPACE = new KeyEvent(InputConstants.KEY_SPACE, 0, 0);
    private static final KeyEvent COMPARE = new KeyEvent(InputConstants.KEY_V, 0, 0);
    private static final KeyEvent ESCAPE = new KeyEvent(InputConstants.KEY_ESCAPE, 0, 0);
    static final int FIRST_SHADE_Y = BrushLayout.ALL_TOP + 11;
    private static BrushPlaytest active;

    private enum Tab {
        PAINT(47), DEPTH(131);

        final int x;
        Tab(int x) { this.x = x; }
    }

    private record Step(String name, Function<Minecraft, CompletableFuture<Boolean>> action) {}
    private final ArrayDeque<Step> steps = new ArrayDeque<>();
    private final Path game;
    private CompletableFuture<Boolean> pending;
    private long deadline = System.nanoTime() + Duration.ofSeconds(90).toNanos();
    private boolean finished;
    private BrushPreview sampled, lockedPaint;
    private Component lastFeedback;
    private ItemStack firstBrush;

    private BrushPlaytest(Path game) {
        this.game = game;
        client("create a disposable Survival world", mc -> {
            if (!(mc.screen instanceof TitleScreen title) || mc.getOverlay() != null) return false;
            require(game.equals(mc.gameDirectory.toPath().toAbsolutePath().normalize()), "Unexpected game directory");
            var settings = new LevelSettings("Brush Studio", GameType.SURVIVAL,
                    LevelSettings.DifficultySettings.DEFAULT, false, WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel("studio", settings, new WorldOptions(81, false, false),
                    registries -> registries.lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.FLAT)
                            .value().createWorldDimensions(), title);
            return true;
        });
        server("build a five by four white wool test wall", BrushPlaytest::prepare);
        if (Files.exists(game.resolve("material-preview-only"))) {
            new ReachPlaytest(this).materialPreviewOnly(Files.exists(game.resolve("config/iris.properties")),
                    Files.exists(game.resolve("material-preview-4k")) ? 3 : 1);
            return;
        }
        if (Boolean.getBoolean("builders_workshop.travelOnly")) {
            new DimensionPlaytest(this).steps();
            return;
        }
        server("resolve every Creative shade against Minecraft's block registry", p -> {
            for (String id : Pigments.catalog(true)) {
                var block = WorkshopStates.decode(id).getBlock();
                require(BuiltInRegistries.BLOCK.getKey(block).toString().equals(id), "Wrong block for " + id);
            }
            return true;
        });
        if (Boolean.getBoolean("builders_workshop.ecosystem")) {
            new EcosystemPlaytest(this).steps();
            return;
        }
        client("face the original wall before the first J press", mc -> mc.hitResult instanceof BlockHitResult hit
                && hit.getBlockPos().equals(AIM) && wall(mc.level, Blocks.WHITE_WOOL));
        retryFirstEdit();
        client("a fresh brush starts at full intensity with 70% offhand weight", mc -> {
            if (!(mc.screen instanceof BrushScreen screen)) return false;
            var settings = screen.preview().settings();
            require(settings.mode().equals("texture") && settings.pattern().equals("patches")
                    && settings.intensity() == 100 && settings.tuning().weight() == 70 && settings.mix().size() == 3
                    && settings.mix().getFirst().equals(RED), "Wrong initial brush settings: " + settings);
            return true;
        });
        click("clear the initial Patches preview", 36, -15);
        client("release the initial selection", mc -> mc.screen == null && BrushTerrain.current() == null);
        new ControlsPlaytest(this).steps();
        if (Files.exists(game.resolve("controls-only"))) return;
        server("stock a second payable wool color for the picker", p -> {
            require(p.getInventory().getItem(9).isEmpty(), "Expected a free slot for blue wool");
            p.getInventory().setItem(9, new ItemStack(Blocks.BLUE_WOOL, 20));
            p.inventoryMenu.broadcastChanges();
            return true;
        });
        client("left-click the whole wall in Paint mode", mc -> {
            if (mc.screen != null || !(mc.hitResult instanceof BlockHitResult hit) || !hit.getBlockPos().equals(AIM))
                return false;
            KeyMapping.click(mc.options.keyAttack.getDefaultKey());
            return true;
        });
        client("render all 20 red blocks before opening the sidebar", mc -> mc.screen == null
                && BrushClient.selection() != null && BrushClient.selection().label().endsWith("20 blocks")
                && terrain(Blocks.RED_WOOL) && BrushClient.ready());
        openPreview();
        frame("01-preview", image -> image.getWidth() == 1280 && image.getHeight() == 720
                && sidebar(image, Tab.PAINT) && wallRendered(image, true, 40, 60));
        click("decrease intensity", 15, 105);
        client("receive 95% from the server", mc -> editor(mc).preview().settings().intensity() == 95);
        click("increase intensity", 161, 105);
        client("restore the full preview", BrushPlaytest::preview);
        client("Space leaves the sidebar preview visible", mc -> {
            editor(mc).keyPressed(SPACE);
            require(preview(mc), "Space hid the sidebar preview");
            return true;
        });
        client("hold V to compare in the sidebar", mc -> editor(mc).keyPressed(COMPARE)
                && BrushTerrain.current() == null);
        frame("02-compare", false);
        client("release V in the sidebar", mc -> editor(mc).keyReleased(COMPARE));
        client("restore the same wall", BrushPlaytest::preview);
        minimize();
        client("Space reaches vanilla Jump during a locked preview", mc -> {
            ControlsPlaytest.key(mc, GLFW.GLFW_KEY_SPACE, 0, GLFW.GLFW_PRESS);
            require(mc.options.keyJump.isDown() && terrain(Blocks.RED_WOOL), "Space did not remain a jump input");
            ControlsPlaytest.key(mc, GLFW.GLFW_KEY_SPACE, 0, GLFW.GLFW_RELEASE);
            return true;
        });
        worldCompare(GLFW.GLFW_KEY_V);
        client("rebind compare to G", mc -> {
            var binding = BrushClient.compareKey();
            require(binding.isDefault(), "Expected the default binding in the disposable game");
            binding.setKey(InputConstants.getKey("key.keyboard.g"));
            KeyMapping.resetMapping();
            require(BrushClient.compareHint().getString().equals("Hold [G] to compare"), "Stale compare hint");
            return true;
        });
        worldCompare(GLFW.GLFW_KEY_G);
        client("press the default J binding", mc -> {
            KeyMapping.click(InputConstants.Type.KEYSYM.getOrCreate(InputConstants.KEY_J));
            return true;
        });
        client("reopen the locked surface without applying it", BrushPlaytest::preview);
        client("use the rebound key in the sidebar and restore the default", mc -> {
            var screen = editor(mc);
            var rebound = new KeyEvent(GLFW.GLFW_KEY_G, 0, 0);
            require(screen.keyPressed(rebound) && BrushTerrain.current() == null, "Sidebar ignored the rebound key");
            require(screen.keyReleased(rebound) && preview(mc), "Sidebar did not restore the preview");
            BrushClient.compareKey().setKey(BrushClient.compareKey().getDefaultKey());
            KeyMapping.resetMapping();
            return true;
        });
        click("open Depth", Tab.DEPTH.x, 32);
        click("increase depth", 161, 76);
        client("receive 5% depth", mc -> editor(mc).preview().settings().depth() == 5);
        frame("02-depth", image -> sidebar(image, Tab.DEPTH)
                && mint(image, 10, 97) && mint(image, 66, 97) && mint(image, 122, 97));
        click("restore flat depth", 15, 76);
        client("restore the flat preview", mc -> editor(mc).preview().settings().depth() == 0 && preview(mc));
        click("inspect the material list", 35, -65);
        frame("03-materials", image -> details(image, Tab.DEPTH) && wallRendered(image, true, 40, 60));
        server("preview left the world and inventory untouched", p -> {
            require(state(p, false), "World changed or materials spent before Apply");
            return true;
        });
        hoverSwatch();
        // No draft updates or reopening the editor between the rejected hover and Apply.
        applyAndUndo();
        server("hover spent no blue wool and Undo returned all the red wool", p -> {
            var stock = p.getInventory();
            require(state(p, false) && stock.countItem(Blocks.BLUE_WOOL.asItem()) == 20
                    && stock.getItem(9).is(Blocks.BLUE_WOOL.asItem()) && stock.getItem(9).getCount() == 20,
                    "Hover or Apply changed the temporary stock");
            stock.setItem(9, ItemStack.EMPTY);
            p.inventoryMenu.broadcastChanges();
            return true;
        });
        mixedPreview();
        new ReachPlaytest(this).steps();
        new DimensionPlaytest(this).steps();
    }

    private void worldCompare(int key) {
        client("press compare in the world", mc -> ControlsPlaytest.key(mc, key, 0, GLFW.GLFW_PRESS));
        client("show the original wall with compare held", mc -> BrushClient.comparing()
                && BrushTerrain.current() == null && wall(mc.level, Blocks.WHITE_WOOL));
        client("release compare in the world", mc -> ControlsPlaytest.key(mc, key, 0, GLFW.GLFW_RELEASE));
        client("restore the in-world preview", mc -> !BrushClient.comparing() && terrain(Blocks.RED_WOOL));
    }

    void chooseSolidPaint() {
        client("choose solid Paint", mc -> {
            if (!BRUSH.equals(BuiltInRegistries.ITEM.getKey(mc.player.getMainHandItem().getItem()))) return false;
            mc.getConnection().sendCommand("mallet mode paint");
            return true;
        });
        feedback("paintbrush · paint");
    }

    void openPreview() {
        openEditor();
        client("receive all 20 preview blocks and the Survival cost", BrushPlaytest::preview);
    }

    private void retryFirstEdit() {
        server("deny building before the first brush request", p -> {
            p.setGameMode(GameType.ADVENTURE);
            require(!p.getAbilities().mayBuild && state(p, false), "Expected Adventure and an intact wall");
            return true;
        });
        client("press J in Adventure with the fresh brush", mc -> {
            if (mc.gameMode.getPlayerMode() != GameType.ADVENTURE || mc.screen != null
                    || !BRUSH.equals(BuiltInRegistries.ITEM.getKey(mc.player.getMainHandItem().getItem()))) return false;
            firstBrush = mc.player.getMainHandItem();
            KeyMapping.click(InputConstants.Type.KEYSYM.getOrCreate(InputConstants.KEY_J));
            return true;
        });
        feedback("Building unavailable");
        client("refused J leaves no editor or selection", mc -> {
            require(mc.screen == null && BrushClient.selection() == null && BrushTerrain.current() == null,
                    "The refused request opened a brush draft");
            return true;
        });
        server("restore permission without replacing the brush", p -> {
            require(state(p, false), "The refused request changed the wall or stock");
            p.setGameMode(GameType.SURVIVAL);
            return true;
        });
        client("retry J with the same stack and aim", mc -> {
            if (mc.gameMode.getPlayerMode() != GameType.SURVIVAL) return false;
            var hit = ToolTarget.pick(mc.player);
            require(mc.player.getMainHandItem() == firstBrush && hit != null && hit.getBlockPos().equals(AIM),
                    "Changing stack or aim could mask a stuck first request");
            KeyMapping.click(InputConstants.Type.KEYSYM.getOrCreate(InputConstants.KEY_J));
            return true;
        });
        client("receive the original wall editor after retry", mc -> mc.screen instanceof BrushScreen);
    }

    void openEditor() {
        client("press J to edit the selection or aimed surface", mc -> {
            if (mc.screen != null || !BRUSH.equals(BuiltInRegistries.ITEM.getKey(mc.player.getMainHandItem().getItem()))
                    || BrushClient.selection() == null && ToolTarget.pick(mc.player) == null) return false;
            KeyMapping.click(InputConstants.Type.KEYSYM.getOrCreate(InputConstants.KEY_J));
            return true;
        });
        client("receive the brush editor", mc -> mc.screen instanceof BrushScreen);
    }

    void minimize() {
        client("close the sidebar without dropping the selection", mc -> {
            require(editor(mc).keyPressed(ESCAPE), "Ignored Escape");
            require(mc.screen == null && BrushTerrain.current() != null, "Escape lost the selection");
            return true;
        });
    }

    void applyAndUndo() {
        click("apply the preview", 120, -15);
        server("spend 20 red and return 20 white", p -> state(p, true));
        client("see the wall with no preview", mc -> mc.screen == null && BrushTerrain.current() == null
                && wall(mc.level, Blocks.RED_WOOL));
        frame("04-applied", true);
        client("send /mallet undo", mc -> {
            mc.getConnection().sendCommand("mallet undo");
            return true;
        });
        feedback("undo · OK");
        server("restore all blocks and materials", p -> state(p, false));
        client("receive the restored white wall", mc -> wall(mc.level, Blocks.WHITE_WOOL));
        frame("05-undo", false);
    }

    private void hoverSwatch() {
        click("return from Materials to Paint", Tab.PAINT.x, 32);
        hoverBlue();
        click("choose the hovered blue wool", 41, FIRST_SHADE_Y);
        client("click changes the draft and its cost without applying", mc -> {
            var chosen = editor(mc).preview();
            if (chosen.id() == lockedPaint.id()) return false;
            require(chosen.settings().mix().equals(java.util.List.of(BLUE))
                    && chosen.costs().equals(Map.of(BLUE, 20, WHITE, -20)) && terrain(Blocks.BLUE_WOOL),
                    "Wrong confirmed blue draft " + chosen);
            ControlsPlaytest.move(mc, 240, 130);
            return true;
        });
        click("open the chosen blue swatch", 20, 59);
        allStockedShades();
        click("choose red wool again", 17, FIRST_SHADE_Y);
        client("confirm the restored red draft", mc -> editor(mc).preview().settings().mix().getFirst().equals(RED)
                && preview(mc));
        hoverBlue();
        frame("03-hover-blue", image -> wallRendered(image, Blocks.BLUE_WOOL, 40, 60));
        client("leave the picker cells without clicking", mc -> {
            ControlsPlaytest.move(mc, 240, 130);
            return true;
        });
        client("leaving restores the same red revision", mc -> hoverWall(mc, Blocks.RED_WOOL));
        client("reject a delayed blue reply while the picker is still open", mc -> {
            var draft = new BrushDraft(lockedPaint.settings());
            draft.choose(0, BLUE);
            var blocks = new java.util.HashMap<Point,String>();
            for (var pos : positions()) blocks.put(new Point(pos.getX(), pos.getY(), pos.getZ()), BLUE);
            BrushClient.swatch(new BrushPreview(lockedPaint.id(), "", draft.settings(), blocks,
                    Map.of(), Map.of(), false, "", false));
            require(hoverWall(mc, Blocks.RED_WOOL), "Late reply restored a dismissed hover");
            return true;
        });
        frame("03-hover-left", true);
        client("return to the same blue shade", mc -> {
            ControlsPlaytest.move(mc, 41, FIRST_SHADE_Y);
            return true;
        });
        client("Escape while the temporary blue preview is active", mc -> {
            if (!hoverWall(mc, Blocks.BLUE_WOOL)) return false;
            require(editor(mc).keyPressed(ESCAPE), "Picker ignored Escape");
            return true;
        });
        client("Escape restores red without a new revision", mc -> {
            require(hoverWall(mc, Blocks.RED_WOOL), "Escape kept the temporary blue preview");
            ControlsPlaytest.move(mc, 240, 130);
            return true;
        });
        frame("03-hover-escape", image -> sidebar(image, Tab.PAINT) && wallRendered(image, Blocks.RED_WOOL, 40, 60));
        server("hover left the real wall and both payable colors intact", p -> {
            require(state(p, false) && p.getInventory().countItem(Blocks.BLUE_WOOL.asItem()) == 20,
                    "Hover changed the world or spent stock");
            return true;
        });
        client("Apply still targets the original red revision", mc -> hoverWall(mc, Blocks.RED_WOOL));
    }

    void allStockedShades() {
        click("show all stocked shades", 156, 75);
    }

    private void hoverBlue() {
        click("open the red wool picker", 20, 59);
        allStockedShades();
        client("hover the second stocked shade, blue wool", mc -> {
            lockedPaint = editor(mc).preview();
            require(lockedPaint.stock().getOrDefault(BLUE, 0) == 20 && terrain(Blocks.RED_WOOL),
                    "Missing blue stock or red preview");
            ControlsPlaytest.move(mc, 41, FIRST_SHADE_Y);
            return true;
        });
        client("hover paints all twenty preview cells blue without changing the draft", mc -> hoverWall(mc, Blocks.BLUE_WOOL));
    }

    private boolean hoverWall(Minecraft mc, Block material) {
        require(editor(mc).preview().equals(lockedPaint), "Hover replaced the confirmed draft or revision");
        return terrain(material);
    }

    private static boolean terrain(Block material) {
        var shown = BrushTerrain.current();
        if (shown == null || shown.size() != 20) return false;
        for (var pos : positions()) {
            var block = shown.get(pos.asLong());
            if (block == null || !block.is(material)) return false;
        }
        return true;
    }

    private void mixedPreview() {
        new ControlsPlaytest(this).sample("minecraft:white_wool");
        openEditor();
        client("sample white wool and two related shades", mc -> {
            if (!(mc.screen instanceof BrushScreen screen)) return false;
            sampled = screen.preview();
            var settings = sampled.settings();
            require(settings.mode().equals("texture") && settings.pattern().equals("patches")
                    && settings.intensity() == 100 && settings.tuning().weight() == 70 && settings.mix().size() == 3
                    && settings.mix().getFirst().equals(WHITE), "Wrong sample: " + settings);
            return true;
        });
        click("edit the third shade", 82, 59);
        allStockedShades();
        click("choose the only stocked shade, red wool", 17, FIRST_SHADE_Y);
        client("receive red in slot three", mc -> editor(mc).preview().settings().mix().get(2).equals(RED));
        click("edit the first shade", 20, 59);
        allStockedShades();
        click("swap red and white", 17, FIRST_SHADE_Y);
        client("preserve the middle shade and both endpoints", mc -> editor(mc).preview().settings().mix()
                .equals(java.util.List.of(RED, sampled.settings().mix().get(1), WHITE)));
        click("edit the generated middle shade", 51, 59);
        click("remove it for a two-color gradient", 145, 54);
        client("keep just red and white", mc -> editor(mc).preview().settings().mix().equals(List.of(RED, WHITE)));
        click("open the pattern picker", 45, 84);
        frame("05-patterns", image -> details(image, Tab.PAINT));
        click("select a vertical gradient", 47, 114);
        client("receive vertical gradient", mc -> editor(mc).preview().settings().pattern().equals("vertical"));
        click("shuffle the gradient", 145, 84);
        client("keep the gradient and refresh the seed", mc -> {
            var result = editor(mc).preview();
            var settings = result.settings();
            if (settings.seed() != sampled.settings().seed() + 1) return false;
            require(settings.mode().equals("gradient") && settings.pattern().equals("vertical")
                    && settings.intensity() == 100 && settings.mix().equals(List.of(RED, WHITE)), "Shuffle changed the style");
            for (int x = 5; x <= 9; x++) {
                require(RED.equals(result.blocks().get(new Point(x, 101, 4))), "Missing red base");
                require(!result.blocks().containsKey(new Point(x, 104, 4)), "White top should not be replaced");
            }
            return true;
        });
        frame("06-gradient", image -> wallRendered(image, false, 8, 16) && wallRendered(image, true, 68, 75));
        click("reverse the gradient", 88, 141);
        client("flip both endpoints while preserving the stored swatches", mc -> {
            var result = editor(mc).preview();
            if (!result.settings().tuning().reversed()) return false;
            require(result.settings().mix().equals(List.of(RED, WHITE)), "Reverse changed the stored mix");
            for (int x = 5; x <= 9; x++) {
                require(!result.blocks().containsKey(new Point(x, 101, 4)), "White base should not be replaced");
                require(RED.equals(result.blocks().get(new Point(x, 104, 4))), "Missing red top");
            }
            return true;
        });
        narrowSidebar();
        click("clear the gradient without spending", 36, -15);
        client("close the sidebar and remove the preview", mc -> mc.screen == null && BrushTerrain.current() == null);
        server("clear preserved all materials", p -> {
            require(state(p, false), "Clear spent materials or changed blocks");
            return true;
        });
        client("ignore a delayed sample after switching away from the brush", mc -> {
            mc.player.getInventory().setSelectedSlot(8);
            require(!BrushClient.receive(sampled), "Accepted a late sample with no brush");
            require(mc.screen == null && BrushTerrain.current() == null, "Late sample resurrected the selection");
            return true;
        });
    }

    private void narrowSidebar() {
        client("resize the hidden client at GUI scale two", mc -> {
            mc.options.guiScale().set(2);
            GLFW.glfwSetWindowSize(mc.getWindow().handle(), 680, 480);
            mc.resizeGui();
            return true;
        });
        client("lay out the sidebar at 340 by 240", mc -> editor(mc).width == 340 && editor(mc).height == 240);
        frame("07-narrow-paint", image -> image.getWidth() == 680 && image.getHeight() == 480
                && sidebar(image, Tab.PAINT));
        click("inspect patterns at narrow width", 45, 84);
        frame("08-narrow-patterns", image -> details(image, Tab.PAINT));
        click("go back to Paint", 25, 53);
        click("decrease the gradient intensity after Back", 15, 105);
        client("receive 95% on the same gradient", mc -> {
            var settings = editor(mc).preview().settings();
            return settings.pattern().equals("vertical") && settings.intensity() == 95;
        });
        click("open Depth at narrow width", Tab.DEPTH.x, 32);
        frame("09-narrow-depth", image -> sidebar(image, Tab.DEPTH));
        click("inspect Materials from Depth", 35, -65);
        frame("11-narrow-materials", image -> details(image, Tab.DEPTH));
        client("press Escape in Materials", mc -> editor(mc).keyPressed(ESCAPE));
        frame("12-narrow-depth-restored", image -> sidebar(image, Tab.DEPTH) && buttonFace(image, 168, 154));
    }

    static Iterable<BlockPos> positions() {
        return BlockPos.betweenClosed(AIM.offset(-2, -1, 0), AIM.offset(2, 2, 0));
    }

    private static boolean prepare(ServerPlayer player) {
        if (!player.connection.hasClientLoaded()) return false;
        var level = player.level();
        for (var pos : BlockPos.betweenClosed(4, 100, 0, 10, 100, 5))
            level.setBlock(pos, Blocks.OAK_PLANKS.defaultBlockState(), Block.UPDATE_CLIENTS);
        for (var pos : positions()) level.setBlock(pos, Blocks.WHITE_WOOL.defaultBlockState(), Block.UPDATE_CLIENTS);
        player.getInventory().clearContent();
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(BuiltInRegistries.ITEM.getOptional(BRUSH).orElseThrow()));
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Blocks.RED_WOOL, 20));
        player.teleportTo(level, 7.5, 101, .5, Set.of(), 0, 0, true);
        player.inventoryMenu.broadcastChanges();
        return true;
    }

    private static boolean wall(Level level, Block block) {
        for (var pos : positions()) if (!level.getBlockState(pos).is(block)) return false;
        return true;
    }

    static boolean state(ServerPlayer player, boolean applied) {
        var inventory = player.getInventory();
        return !player.isCreative() && wall(player.level(), applied ? Blocks.RED_WOOL : Blocks.WHITE_WOOL)
                && inventory.countItem(Blocks.RED_WOOL.asItem()) == (applied ? 0 : 20)
                && inventory.countItem(Blocks.WHITE_WOOL.asItem()) == (applied ? 20 : 0);
    }

    static boolean preview(Minecraft mc) {
        if (!(mc.screen instanceof BrushScreen screen) || screen.preview().settings().intensity() != 100) return false;
        var preview = screen.preview();
        require(preview.settings().mode().equals("paint"), "Expected solid Paint: " + preview.settings());
        require(!preview.creative() && preview.message().isBlank(), "Unexpected preview: " + preview);
        require(preview.costs().equals(Map.of(RED, 20, WHITE, -20)) && preview.stock().getOrDefault(RED, 0) == 20,
                "Unexpected cost or stock: " + preview);
        require(preview.blocks().size() == 20 && wall(mc.level, Blocks.WHITE_WOOL), "Expected an unchanged wall");
        for (var pos : positions()) {
            var point = new Point(pos.getX(), pos.getY(), pos.getZ());
            require(RED.equals(preview.blocks().get(point)), "Wrong preview at " + point);
        }
        return BrushTerrain.current() != null && BrushTerrain.current().size() == 20;
    }

    private static BrushScreen editor(Minecraft mc) {
        require(mc.screen instanceof BrushScreen, "Expected the sidebar, found " + mc.screen);
        return (BrushScreen) mc.screen;
    }

    void select(int slot) {
        client("select slot " + slot, mc -> {
            mc.player.getInventory().setSelectedSlot(slot);
            return true;
        });
        server("confirm slot " + slot, p -> p.getInventory().getSelectedSlot() == slot);
    }

    void click(String name, int x, int y) {
        client(name, mc -> {
            var screen = editor(mc);
            var click = new MouseButtonEvent(x * screen.scale(), (y < 0 ? screen.panelHeight() + y : y) * screen.scale(),
                    new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0));
            if (!screen.mouseClicked(click, false)) return false; // Hit regions are refreshed on the next frame.
            screen.mouseReleased(click);
            return true;
        });
    }

    void feedback(String expected) {
        client("show only in the action bar: " + expected, mc -> {
            try {
                var history = ChatComponent.class.getDeclaredField("allMessages");
                history.setAccessible(true);
                @SuppressWarnings("unchecked")
                var lines = (List<GuiMessage>) history.get(mc.gui.getChat());
                require(lines.stream().noneMatch(line -> expected.equals(line.content().getString())),
                        "Workshop posted to chat: " + expected);

                var text = Gui.class.getDeclaredField("overlayMessageString");
                var time = Gui.class.getDeclaredField("overlayMessageTime");
                text.setAccessible(true);
                time.setAccessible(true);
                var message = (Component) text.get(mc.gui);
                // Consecutive Undo requests must each produce a new, still visible confirmation.
                if (message == null || message == lastFeedback || time.getInt(mc.gui) <= 0
                        || !expected.equals(message.getString())) return false;
                lastFeedback = message;
                return true;
            } catch (ReflectiveOperationException e) {
                throw new AssertionError("Cannot inspect the action bar and chat", e);
            }
        });
    }

    void client(String name, Predicate<Minecraft> test) {
        steps.add(new Step(name, mc -> CompletableFuture.completedFuture(test.test(mc))));
    }

    static String brushState(Minecraft mc) {
        var selection = BrushClient.selection();
        var terrain = BrushTerrain.current();
        var hit = mc.player == null ? null : ToolTarget.pick(mc.player);
        String overlay;
        try {
            var field = Gui.class.getDeclaredField("overlayMessageString");
            field.setAccessible(true);
            var message = (Component) field.get(mc.gui);
            overlay = message == null ? "" : message.getString();
        } catch (ReflectiveOperationException e) {
            overlay = "unavailable";
        }
        return "screen=" + mc.screen + " hit=" + (hit == null ? "none" : hit.getBlockPos() + "/" + hit.getDirection())
                + " overlay=" + overlay + " ready=" + BrushClient.ready() + " comparing=" + BrushClient.comparing()
                + " terrain=" + (terrain == null ? 0 : terrain.size()) + " outline=" + WorkshopTarget.lines().size()
                + " selection=" + (selection == null ? "none" : selection.id() + " " + selection.label()
                + " " + selection.settings().mode() + " " + selection.settings().mix() + " costs=" + selection.costs()
                + " proposed=" + selection.blocks().size() + " blocked=" + selection.blocked().size()
                + " warning=" + selection.message());
    }

    void server(String name, Predicate<ServerPlayer> test) {
        steps.add(new Step(name, mc -> {
            var server = mc.getSingleplayerServer();
            if (server == null || mc.player == null) return CompletableFuture.completedFuture(false);
            var id = mc.player.getUUID();
            return server.submit(() -> {
                var player = server.getPlayerList().getPlayer(id);
                return player != null && test.test(player);
            });
        }));
    }

    private void frame(String name, boolean red) {
        frame(name, image -> wallRendered(image, red, 40, 60));
    }

    void frame(String name, Predicate<NativeImage> rendered) {
        steps.add(new Step("capture " + name, mc -> {
            var ready = new CompletableFuture<Boolean>();
            Screenshot.takeScreenshot(mc.getMainRenderTarget(), image -> {
                try (image) {
                    var dir = Files.createDirectories(game.resolve("screenshots"));
                    image.writeToFile(dir.resolve(name + ".png"));
                    ready.complete(rendered.test(image));
                } catch (IOException | RuntimeException e) {
                    ready.completeExceptionally(e);
                }
            });
            return ready;
        }));
    }

    // Both ends of each underline must reach across its half of the sidebar.
    private static boolean sidebar(NativeImage image, Tab selected) {
        for (int y = 24; y < 230; y += 30)
            if (!gray(image, 3, y, 0x20)) return false;
        for (var tab : Tab.values()) {
            boolean active = tab == selected;
            if (!tabIndicator(image, tab.x - 32, 42, active) || !tabIndicator(image, tab.x + 32, 42, active)) return false;
        }
        return true;
    }

    private static boolean details(NativeImage image, Tab origin) {
        // Both subpages replace the first row with Back. Patterns also has a two-column grid.
        return sidebar(image, origin) && buttonFace(image, 10, 51) && gray(image, 168, 51, 0x20)
                && (origin != Tab.PAINT || buttonFace(image, 168, 94));
    }

    private static boolean buttonFace(NativeImage image, int x, int y) {
        return gray(image, x, y, 0x39) || gray(image, x, y, 0x52);
    }

    private static boolean gray(NativeImage image, int x, int y, int shade) {
        return color(image, x, y, shade, shade, shade);
    }

    static boolean tabIndicator(NativeImage image, int x, int y, boolean active) {
        return active ? mint(image, x, y) : gray(image, x, y, 0x47);
    }

    private static boolean mint(NativeImage image, int x, int y) {
        return color(image, x, y, 0x8d, 0xe3, 0xcc);
    }

    private static boolean color(NativeImage image, int x, int y, int red, int green, int blue) {
        // GUI scale two. The 178-unit panel must stop eight GUI units before the crosshair.
        double scale = Math.min(2.0, (image.getWidth() / 2.0 - 16) / 178);
        int pixel = image.getPixel((int) (x * scale), (int) (y * scale));
        return Math.abs((pixel >> 16 & 255) - red) <= 4 && Math.abs((pixel >> 8 & 255) - green) <= 4
                && Math.abs((pixel & 255) - blue) <= 4;
    }

    // Wait for the actual chunk mesh. The server reply and the render worker finish on different frames.
    private static boolean wallRendered(NativeImage image, boolean red, int top, int bottom) {
        return wallRendered(image, red ? Blocks.RED_WOOL : Blocks.WHITE_WOOL, top, bottom);
    }

    private static boolean wallRendered(NativeImage image, Block wool, int top, int bottom) {
        int matching = 0, total = 0;
        for (int x = image.getWidth() * 43 / 100; x < image.getWidth() * 57 / 100; x += 3) {
            for (int y = image.getHeight() * top / 100; y < image.getHeight() * bottom / 100; y += 3) {
                int pixel = image.getPixel(x, y);
                int r = pixel >> 16 & 255, g = pixel >> 8 & 255, b = pixel & 255;
                if (wool == Blocks.RED_WOOL ? r > 2 * g && r > 2 * b
                        : wool == Blocks.BLUE_WOOL ? b > 2 * r && b > 2 * g
                        : r > 80 && Math.abs(r - g) < 25 && Math.abs(r - b) < 35)
                    matching++;
                total++;
            }
        }
        return matching * 5 > total * 4;
    }

    static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    static void tick(Minecraft mc) {
        String directory = System.getProperty("builders_workshop.playtest");
        if (directory == null) return;
        if (active == null) active = new BrushPlaytest(Path.of(directory).toAbsolutePath().normalize());
        if (!active.finished) active.advance(mc);
    }

    private void advance(Minecraft mc) {
        var step = steps.peek();
        if (step == null) {
            finish(mc, "PASS");
            return;
        }
        try {
            if (System.nanoTime() >= deadline) throw new AssertionError("Timeout " + brushState(mc));
            if (pending == null) pending = step.action.apply(mc);
            if (!pending.isDone()) return;
            if (pending.join()) {
                LOG.info("Brush Studio OK: {}", step.name);
                steps.remove();
                deadline = System.nanoTime() + Duration.ofSeconds(45).toNanos();
            }
            pending = null;
        } catch (AssertionError | RuntimeException e) {
            LOG.error("Brush Studio failed at {}", step.name, e);
            finish(mc, "FAIL " + step.name + ": " + e);
        }
    }

    private void finish(Minecraft mc, String result) {
        finished = true;
        LOG.info("Brush Studio: {}", result);
        try {
            Files.writeString(game.resolve("brush-studio.result"), result);
        } catch (IOException e) {
            LOG.error("Cannot write result", e);
        } finally {
            mc.stop();
        }
    }
}
