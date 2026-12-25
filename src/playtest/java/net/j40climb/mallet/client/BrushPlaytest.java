package net.j40climb.mallet.client;

import static net.j40climb.mallet.client.MalletWheelInput.screen;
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
//? if >=26.3 {
/*import net.minecraft.client.gui.Hud;
*///?} else {
import net.minecraft.client.gui.Gui;
//?}
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.TitleScreen;
//? if >=26.1 {
import net.minecraft.client.multiplayer.chat.GuiMessage;
//?} else {
/*import net.minecraft.client.GuiMessage;
*///?}
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import org.slf4j.Logger;

/** Runs in a fresh game directory, never included in the mod jar. */
public final class BrushPlaytest {
    private static final Logger LOG = LogUtils.getLogger();
    private static final Identifier BRUSH = Identifier.fromNamespaceAndPath(ToolItem.MOD_ID, "paintbrush");
    private static final String RED = "minecraft:red_wool", WHITE = "minecraft:white_wool", BLUE = "minecraft:blue_wool";
    static final BlockPos AIM = new BlockPos(7, 102, 4);
    static final int SHUFFLE_X = 164, SHUFFLE_ROWS_Y = 77, SHUFFLE_LAYOUT_Y = 33;
    static final int FIRST_SHADE_Y = BrushLayout.ALL_TOP + 11;
    private static BrushPlaytest active;

    private record Step(String name, Function<Minecraft, CompletableFuture<Boolean>> action) {}
    private final ArrayDeque<Step> steps = new ArrayDeque<>();
    private final Path game;
    private CompletableFuture<Boolean> pending;
    private long deadline = System.nanoTime() + Duration.ofSeconds(90).toNanos();
    private boolean finished;
    private BrushPreview sampled, lockedPaint, initialPatches;
    private Component lastFeedback;
    private ItemStack firstBrush;

    private BrushPlaytest(Path game) {
        this.game = game;
        client("create a disposable Survival world", mc -> {
            if (!(screen(mc) instanceof TitleScreen title) || PlaytestWorld.loading(mc)) return false;
            require(game.equals(mc.gameDirectory.toPath().toAbsolutePath().normalize()), "Unexpected game directory");
            PlaytestWorld.create(mc, title);
            return true;
        });
        server("build a five by four white wool test wall", BrushPlaytest::prepare);
        if (Files.exists(game.resolve("palette-only"))) {
            new PalettePlaytest(this).steps();
            return;
        }
        if (Files.exists(game.resolve("camera-only"))) {
            new CameraPlaytest(this).steps();
            return;
        }
        if (Files.exists(game.resolve("box-only"))) {
            new BoxPlaytest(this).steps();
            return;
        }
        if (Files.exists(game.resolve("sketchbook-only"))) {
            new SketchbookPlaytest(this).steps();
            return;
        }
        if (Files.exists(game.resolve("material-preview-only"))) {
            new ReachPlaytest(this).materialPreviewOnly(Files.exists(game.resolve("config/iris.properties")),
                    Files.exists(game.resolve("material-preview-4k")) ? 3 : 1);
            return;
        }
        if (Boolean.getBoolean("block_and_brush.travelOnly")) {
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
        if (Boolean.getBoolean("block_and_brush.ecosystem")) {
            new EcosystemPlaytest(this, Files.exists(game.resolve("ecosystem-wands"))).steps();
            return;
        }
        client("face the original wall before the first J press", mc -> mc.hitResult instanceof BlockHitResult hit
                && hit.getBlockPos().equals(AIM) && wall(mc.level, PlaytestWorld.WHITE_WOOL));
        retryFirstEdit();
        client("a fresh brush starts with Blend and 70% offhand weight", mc -> {
            if (!(screen(mc) instanceof BrushScreen screen)) return false;
            var settings = screen.preview().settings();
            require(settings.mode().equals("texture") && settings.pattern().equals("blend")
                    && settings.intensity() == 100 && settings.tuning().weight() == 70
                    && screen.paletteSize() == 5 && settings.mix().size() == 5 && settings.mix().stream().distinct().count() == 5
                    && settings.mix().getFirst().equals(RED), "Wrong initial brush settings: " + settings);
            return true;
        });
        pattern("patches");
        client("scroll at the former Patches size and weight rows", mc -> {
            var editor = editor(mc);
            if (!editor.preview().settings().pattern().equals("patches")) return false;
            initialPatches = editor.preview();
            editor.mouseScrolled(163 * editor.scale(), 207 * editor.scale(), 0, 1);
            editor.mouseScrolled(14 * editor.scale(), 227 * editor.scale(), 0, 1);
            return true;
        });
        int[] ticks = {0};
        client("home scrolling leaves the Patches draft and revision intact", mc -> {
            require(editor(mc).preview().equals(initialPatches), "Scrolling changed Patches from the home page");
            return ++ticks[0] >= 4;
        });
        openPatternAdvanced();
        click("increase Patches size in Advanced", 163, 72);
        client("receive size four without changing the weight", mc -> {
            var settings = editor(mc).preview().settings();
            return settings.size() == 4 && settings.tuning().weight() == 70;
        });
        click("decrease Patches weight in Advanced", 14, 92);
        client("receive 65% weight independently of size", mc -> {
            var settings = editor(mc).preview().settings();
            return settings.tuning().weight() == 65 && settings.size() == 4;
        });
        previous("undo just the Patches weight");
        client("restore 70% while keeping size four", mc -> {
            var settings = editor(mc).preview().settings();
            return settings.tuning().weight() == 70 && settings.size() == 4;
        });
        previous("undo the Patches size");
        client("restore the initial settings and layout", mc -> {
            var restored = editor(mc).preview();
            return restored.settings().equals(initialPatches.settings()) && restored.blocks().equals(initialPatches.blocks());
        });
        back("return from Advanced before closing the sidebar");
        cancelPreview("cancel the initial Patches preview");
        client("release the initial selection", mc -> screen(mc) == null && BrushTerrain.current() == null);
        var controls = new ControlsPlaytest(this);
        controls.steps();
        if (Files.exists(game.resolve("controls-only"))) return;
        server("stock a second payable wool color for the picker", p -> {
            require(p.getInventory().getItem(9).isEmpty(), "Expected a free slot for blue wool");
            p.getInventory().setItem(9, new ItemStack(PlaytestWorld.BLUE_WOOL, 20));
            p.inventoryMenu.broadcastChanges();
            return true;
        });
        client("left-click the whole wall in Paint mode", mc -> {
            if (screen(mc) != null || !(mc.hitResult instanceof BlockHitResult hit) || !hit.getBlockPos().equals(AIM))
                return false;
            KeyMapping.click(mc.options.keyAttack.getDefaultKey());
            return true;
        });
        controls.paintSampleRed(20);
        client("render all 20 red blocks before reopening the sidebar", mc -> screen(mc) == null
                && BrushClient.selection() != null && BrushClient.selection().label().endsWith("20 blocks")
                && terrain(PlaytestWorld.RED_WOOL) && BrushClient.ready());
        openPreview();
        frame("01-preview", image -> image.getWidth() == 1280 && image.getHeight() == 720
                && home(image) && wallRendered(image, true, 40, 60));
        client("scroll over Solid without thinning the full preview", mc -> {
            var screen = editor(mc);
            lockedPaint = screen.preview();
            screen.mouseScrolled(50 * screen.scale(), 207 * screen.scale(), 0, -1);
            return true;
        });
        client("Solid retained its full draft after scrolling", mc -> {
            require(editor(mc).preview().equals(lockedPaint) && preview(mc), "Scroll changed Solid");
            return true;
        });
        client("Space leaves the sidebar preview visible", mc -> {
            PlaytestInput.press(editor(mc), InputConstants.KEY_SPACE);
            require(preview(mc), "Space hid the sidebar preview");
            PlaytestInput.release(editor(mc), InputConstants.KEY_SPACE);
            return true;
        });
        client("hold V to compare in the sidebar", mc -> PlaytestInput.press(editor(mc), InputConstants.KEY_V)
                && BrushTerrain.current() == null);
        frame("02-compare", false);
        client("release V in the sidebar", mc -> PlaytestInput.release(editor(mc), InputConstants.KEY_V));
        client("restore the same wall", BrushPlaytest::preview);
        minimize();
        client("Space reaches vanilla Jump during a locked preview", mc -> {
            ControlsPlaytest.key(mc, InputConstants.KEY_SPACE, 0, InputConstants.PRESS);
            require(mc.options.keyJump.isDown() && terrain(PlaytestWorld.RED_WOOL), "Space did not remain a jump input");
            ControlsPlaytest.key(mc, InputConstants.KEY_SPACE, 0, InputConstants.RELEASE);
            return true;
        });
        worldCompare(InputConstants.KEY_V);
        client("rebind compare to G", mc -> {
            var binding = BrushClient.compareKey();
            require(binding.isDefault(), "Expected the default binding in the disposable game");
            binding.setKey(InputConstants.getKey("key.keyboard.g"));
            KeyMapping.resetMapping();
            require(BrushClient.compareHint().getString().equals("Hold [G] to compare"), "Stale compare hint");
            return true;
        });
        worldCompare(InputConstants.KEY_G);
        client("press the default J binding", mc -> {
            KeyMapping.click(PlaytestInput.binding(InputConstants.KEY_J));
            return true;
        });
        client("reopen the locked surface without applying it", BrushPlaytest::preview);
        client("use the rebound key in the sidebar and restore the default", mc -> {
            var screen = editor(mc);
            int rebound = InputConstants.KEY_G;
            require(PlaytestInput.press(screen, rebound) && BrushTerrain.current() == null, "Sidebar ignored the rebound key");
            require(PlaytestInput.release(screen, rebound) && preview(mc), "Sidebar did not restore the preview");
            BrushClient.compareKey().setKey(BrushClient.compareKey().getDefaultKey());
            KeyMapping.resetMapping();
            return true;
        });
        openDepth();
        click("increase depth", 161, 87);
        client("receive 5% depth", mc -> editor(mc).preview().settings().depth() == 5);
        frame("02-depth", image -> depthPage(image)
                && mint(image, 10, 109) && mint(image, 66, 109) && mint(image, 122, 109));
        click("restore flat depth", 15, 87);
        client("restore the flat preview", mc -> editor(mc).preview().settings().depth() == 0 && preview(mc));
        click("inspect the material list", 35, -65);
        frame("03-materials", image -> materials(image) && wallRendered(image, true, 40, 60));
        server("preview left the world and inventory untouched", p -> {
            require(state(p, false), "World changed or materials spent before Apply");
            return true;
        });
        back("return from Materials to Depth");
        back("return from Depth to Advanced");
        back("return to the palette and pattern");
        hoverSwatch();
        // No draft updates or reopening the editor between the rejected hover and Apply.
        applyAndUndo();
        server("hover spent no blue wool and Undo returned all the red wool", p -> {
            var stock = p.getInventory();
            require(state(p, false) && stock.countItem(PlaytestWorld.BLUE_WOOL.asItem()) == 20
                    && stock.getItem(9).is(PlaytestWorld.BLUE_WOOL.asItem()) && stock.getItem(9).getCount() == 20,
                    "Hover or Apply changed the temporary stock");
            stock.setItem(9, ItemStack.EMPTY);
            p.inventoryMenu.broadcastChanges();
            return true;
        });
        mixedPreview();
        new ReachPlaytest(this).steps();
        new DimensionPlaytest(this).steps();
        new BoxPlaytest(this).steps();
        new CameraPlaytest(this).steps();
    }

    private void worldCompare(int key) {
        client("press compare in the world", mc -> ControlsPlaytest.key(mc, key, 0, InputConstants.PRESS));
        client("show the original wall with compare held", mc -> BrushClient.comparing()
                && BrushTerrain.current() == null && wall(mc.level, PlaytestWorld.WHITE_WOOL));
        client("release compare in the world", mc -> ControlsPlaytest.key(mc, key, 0, InputConstants.RELEASE));
        client("restore the in-world preview", mc -> !BrushClient.comparing() && terrain(PlaytestWorld.RED_WOOL));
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
            if (mc.gameMode.getPlayerMode() != GameType.ADVENTURE || screen(mc) != null
                    || !BRUSH.equals(BuiltInRegistries.ITEM.getKey(mc.player.getMainHandItem().getItem()))) return false;
            firstBrush = mc.player.getMainHandItem();
            KeyMapping.click(PlaytestInput.binding(InputConstants.KEY_J));
            return true;
        });
        feedback("Building unavailable");
        client("refused J leaves no editor or selection", mc -> {
            require(screen(mc) == null && BrushClient.selection() == null && BrushTerrain.current() == null,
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
            KeyMapping.click(PlaytestInput.binding(InputConstants.KEY_J));
            return true;
        });
        client("receive the original wall editor after retry", mc -> screen(mc) instanceof BrushScreen);
    }

    void openEditor() {
        client("press J to edit the selection or aimed surface", mc -> {
            if (screen(mc) != null || !BRUSH.equals(BuiltInRegistries.ITEM.getKey(mc.player.getMainHandItem().getItem()))
                    || BrushClient.selection() == null && ToolTarget.pick(mc.player) == null) return false;
            KeyMapping.click(PlaytestInput.binding(InputConstants.KEY_J));
            return true;
        });
        client("receive the brush editor", mc -> screen(mc) instanceof BrushScreen);
    }

    void minimize() {
        client("close the sidebar without dropping the selection", mc -> {
            require(PlaytestInput.press(editor(mc), InputConstants.KEY_ESCAPE), "Ignored Escape");
            require(screen(mc) == null && BrushTerrain.current() != null, "Escape lost the selection");
            return true;
        });
    }

    void applyAndUndo() {
        apply("apply the preview");
        server("spend 20 red and return 20 white", p -> state(p, true));
        client("see the wall with no preview", mc -> screen(mc) == null && BrushTerrain.current() == null
                && wall(mc.level, PlaytestWorld.RED_WOOL));
        frame("04-applied", true);
        client("send /mallet undo", mc -> {
            mc.getConnection().sendCommand("mallet undo");
            return true;
        });
        feedback("undo · OK");
        server("restore all blocks and materials", p -> state(p, false));
        client("receive the restored white wall", mc -> wall(mc.level, PlaytestWorld.WHITE_WOOL));
        frame("05-undo", false);
    }

    private void hoverSwatch() {
        hoverBlue();
        click("choose the hovered blue wool", 41, FIRST_SHADE_Y);
        client("click changes the draft and its cost without applying", mc -> {
            var chosen = editor(mc).preview();
            if (chosen.id() == lockedPaint.id()) return false;
            require(chosen.settings().mix().equals(java.util.List.of(BLUE))
                    && chosen.costs().equals(Map.of(BLUE, 20, WHITE, -20)) && terrain(PlaytestWorld.BLUE_WOOL),
                    "Wrong confirmed blue draft " + chosen);
            ControlsPlaytest.move(mc, 240, 130);
            return true;
        });
        swatch("open the chosen blue swatch", 0);
        allStockedShades();
        click("choose red wool again", 17, FIRST_SHADE_Y);
        client("confirm the restored red draft", mc -> editor(mc).preview().settings().mix().getFirst().equals(RED)
                && preview(mc));
        hoverBlue();
        frame("03-hover-blue", image -> wallRendered(image, PlaytestWorld.BLUE_WOOL, 40, 60));
        client("leave the picker cells without clicking", mc -> {
            ControlsPlaytest.move(mc, 240, 130);
            return true;
        });
        client("leaving restores the same red revision", mc -> hoverWall(mc, PlaytestWorld.RED_WOOL));
        client("reject a delayed blue reply while the picker is still open", mc -> {
            var draft = new BrushDraft(lockedPaint.settings());
            draft.choose(0, BLUE);
            var blocks = new java.util.HashMap<Point,String>();
            for (var pos : positions()) blocks.put(new Point(pos.getX(), pos.getY(), pos.getZ()), BLUE);
            BrushClient.swatch(new BrushPreview(lockedPaint.id(), "", draft.settings(), blocks,
                    Map.of(), Map.of(), false, "", false));
            require(hoverWall(mc, PlaytestWorld.RED_WOOL), "Late reply restored a dismissed hover");
            return true;
        });
        frame("03-hover-left", true);
        client("return to the same blue shade", mc -> {
            ControlsPlaytest.move(mc, 41, FIRST_SHADE_Y);
            return true;
        });
        client("Escape while the temporary blue preview is active", mc -> {
            if (!hoverWall(mc, PlaytestWorld.BLUE_WOOL)) return false;
            require(PlaytestInput.press(editor(mc), InputConstants.KEY_ESCAPE), "Picker ignored Escape");
            return true;
        });
        client("Escape restores red without a new revision", mc -> {
            require(hoverWall(mc, PlaytestWorld.RED_WOOL), "Escape kept the temporary blue preview");
            ControlsPlaytest.move(mc, 240, 130);
            return true;
        });
        frame("03-hover-escape", image -> home(image) && wallRendered(image, PlaytestWorld.RED_WOOL, 40, 60));
        server("hover left the real wall and both payable colors intact", p -> {
            require(state(p, false) && p.getInventory().countItem(PlaytestWorld.BLUE_WOOL.asItem()) == 20,
                    "Hover changed the world or spent stock");
            return true;
        });
        client("Apply still targets the original red revision", mc -> hoverWall(mc, PlaytestWorld.RED_WOOL));
    }

    void allStockedShades() {
        click("show all stocked shades", 156, 75);
    }

    private void hoverBlue() {
        swatch("open the red wool picker", 0);
        allStockedShades();
        client("hover the second stocked shade, blue wool", mc -> {
            lockedPaint = editor(mc).preview();
            require(lockedPaint.stock().getOrDefault(BLUE, 0) == 20 && terrain(PlaytestWorld.RED_WOOL),
                    "Missing blue stock or red preview");
            ControlsPlaytest.move(mc, 41, FIRST_SHADE_Y);
            return true;
        });
        client("hover paints all twenty preview cells blue without changing the draft", mc -> hoverWall(mc, PlaytestWorld.BLUE_WOOL));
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
        client("sample white wool and four related shades", mc -> {
            if (!(screen(mc) instanceof BrushScreen screen)) return false;
            sampled = screen.preview();
            var settings = sampled.settings();
            require(settings.mode().equals("texture") && settings.pattern().equals("blend")
                    && settings.intensity() == 100 && settings.tuning().weight() == 70
                    && screen.paletteSize() == 5 && settings.mix().size() == 5 && settings.mix().stream().distinct().count() == 5
                    && settings.mix().getFirst().equals(WHITE), "Wrong sample: " + settings);
            return true;
        });
        for (int slot : List.of(4, 3)) {
            swatch("edit the last generated shade", slot);
            click("remove the last generated shade", 145, 54);
            client("retain the first " + slot + " sampled shades", mc -> editor(mc).preview().settings().mix()
                    .equals(sampled.settings().mix().subList(0, slot)));
        }
        swatch("edit the third shade", 2);
        allStockedShades();
        click("choose the only stocked shade, red wool", 17, FIRST_SHADE_Y);
        client("receive red in slot three", mc -> editor(mc).preview().settings().mix().get(2).equals(RED));
        swatch("edit the first shade", 0);
        allStockedShades();
        click("swap red and white", 17, FIRST_SHADE_Y);
        client("preserve the middle shade and both endpoints", mc -> editor(mc).preview().settings().mix()
                .equals(java.util.List.of(RED, sampled.settings().mix().get(1), WHITE)));
        swatch("edit the generated middle shade", 1);
        click("remove it for a two-color gradient", 145, 54);
        client("keep just red and white", mc -> editor(mc).preview().settings().mix().equals(List.of(RED, WHITE)));
        frame("05-patterns", BrushPlaytest::home);
        pattern("vertical");
        client("receive vertical gradient", mc -> editor(mc).preview().settings().pattern().equals("vertical"));
        shuffleLayout();
        client("keep the gradient and refresh the seed", mc -> {
            var result = editor(mc).preview();
            var settings = result.settings();
            if (settings.seed() != sampled.settings().seed() + 1) return false;
            require(settings.mode().equals("gradient") && settings.pattern().equals("vertical")
                    && settings.intensity() == 100 && settings.mix().equals(List.of(RED, WHITE)), "Shuffle changed the style");
            for (int x = 5; x <= 9; x++) {
                require(RED.equals(result.blocks().get(new Point(x, 104, 4))), "Missing red top");
                require(!result.blocks().containsKey(new Point(x, 101, 4)), "White base should not be replaced");
            }
            return true;
        });
        frame("06-gradient", image -> wallRendered(image, true, 8, 16) && wallRendered(image, false, 68, 75));
        openPatternAdvanced();
        click("reverse the gradient", 88, 92);
        client("flip both endpoints while preserving the stored swatches", mc -> {
            var result = editor(mc).preview();
            if (result.settings().tuning().reversed()) return false;
            require(result.settings().mix().equals(List.of(RED, WHITE)), "Reverse changed the stored mix");
            for (int x = 5; x <= 9; x++) {
                require(!result.blocks().containsKey(new Point(x, 104, 4)), "White top should not be replaced");
                require(RED.equals(result.blocks().get(new Point(x, 101, 4))), "Missing red base");
            }
            return true;
        });
        back("return from Gradient Advanced");
        groundReach();
        narrowSidebar();
        cancelPreview("cancel the gradient without spending");
        client("close the sidebar and remove the preview", mc -> screen(mc) == null && BrushTerrain.current() == null);
        server("cancelling preserved all materials", p -> {
            require(state(p, false), "Escape spent materials or changed blocks");
            return true;
        });
        client("ignore a delayed sample after switching away from the brush", mc -> {
            PlaytestInput.select(mc.player, 8);
            require(!BrushClient.receive(sampled), "Accepted a late sample with no brush");
            require(screen(mc) == null && BrushTerrain.current() == null, "Late sample resurrected the selection");
            return true;
        });
    }

    private void groundReach() {
        var drafts = new ArrayDeque<BrushPreview>();
        client("remember the reversed Gradient before checking Ground", mc -> {
            drafts.push(editor(mc).preview());
            return true;
        });
        pattern("ground");
        client("receive the Ground preview", mc -> {
            var ground = editor(mc).preview();
            if (!ground.settings().pattern().equals("ground")) return false;
            drafts.push(ground);
            return true;
        });
        openPatternAdvanced();
        frame("06-ground-reach", image -> subpage(image) && buttonFace(image, 158, 92));
        click("increase Ground Reach in Advanced", 163, 92);
        client("Ground Reach increases by one and preserves the other settings", mc -> {
            var current = editor(mc).preview().settings();
            var expected = new BrushDraft(drafts.peek().settings());
            if (current.reach() == expected.reach) return false;
            expected.reach++;
            require(current.equals(expected.settings()), "Ground Reach changed other settings: " + current);
            return true;
        });
        for (String edit : List.of("Ground Reach", "Ground pattern")) {
            previous("undo " + edit);
            client("restore the draft before " + edit, mc -> {
                var current = editor(mc).preview();
                var expected = drafts.peek();
                if (!current.settings().equals(expected.settings())) return false;
                require(current.blocks().equals(expected.blocks()), "Previous changed the layout before " + edit);
                drafts.pop();
                return true;
            });
        }
    }

    private void narrowSidebar() {
        client("resize the hidden client at GUI scale two", mc -> {
            mc.options.guiScale().set(2);
            PlaytestFrame.resize(mc, 680, 480);
            return true;
        });
        client("lay out the sidebar at 340 by 240", mc -> editor(mc).width == 340 && editor(mc).height == 240);
        frame("07-narrow-paint", image -> image.getWidth() == 680 && image.getHeight() == 480
                && home(image));
        openPatternAdvanced();
        frame("08-narrow-patterns", image -> subpage(image) && buttonFace(image, 158, 72));
        click("increase Gradient size in Advanced at narrow width", 163, 72);
        client("receive the new size on the same Gradient", mc -> {
            var settings = editor(mc).preview().settings();
            return settings.pattern().equals("vertical") && settings.size() == sampled.settings().size() + 1;
        });
        back("return from Advanced at narrow width");
        openDepth();
        frame("09-narrow-depth", BrushPlaytest::depthPage);
        click("inspect Materials from Depth", 35, -65);
        frame("11-narrow-materials", BrushPlaytest::materials);
        client("press Escape in Materials", mc -> PlaytestInput.press(editor(mc), InputConstants.KEY_ESCAPE));
        frame("12-narrow-depth-restored", BrushPlaytest::depthPage);
        back("return to Advanced from Depth at narrow width");
        back("return home at narrow width");
    }

    static Iterable<BlockPos> positions() {
        return BlockPos.betweenClosed(AIM.offset(-2, -1, 0), AIM.offset(2, 2, 0));
    }

    private static boolean prepare(ServerPlayer player) {
        if (!PlaytestWorld.loaded(player)) return false;
        var level = PlaytestWorld.level(player);
        for (var pos : BlockPos.betweenClosed(4, 100, 0, 10, 100, 5))
            level.setBlock(pos, Blocks.OAK_PLANKS.defaultBlockState(), Block.UPDATE_CLIENTS);
        for (var pos : positions()) level.setBlock(pos, PlaytestWorld.WHITE_WOOL.defaultBlockState(), Block.UPDATE_CLIENTS);
        player.getInventory().clearContent();
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(BuiltInRegistries.ITEM.getOptional(BRUSH).orElseThrow()));
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(PlaytestWorld.RED_WOOL, 20));
        PlaytestWorld.teleport(player, level, 7.5, 101, .5, 0);
        player.inventoryMenu.broadcastChanges();
        return true;
    }

    private static boolean wall(Level level, Block block) {
        for (var pos : positions()) if (!level.getBlockState(pos).is(block)) return false;
        return true;
    }

    static boolean state(ServerPlayer player, boolean applied) {
        var inventory = player.getInventory();
        return !player.isCreative() && wall(player.level(), applied ? PlaytestWorld.RED_WOOL : PlaytestWorld.WHITE_WOOL)
                && inventory.countItem(PlaytestWorld.RED_WOOL.asItem()) == (applied ? 0 : 20)
                && inventory.countItem(PlaytestWorld.WHITE_WOOL.asItem()) == (applied ? 20 : 0);
    }

    static boolean preview(Minecraft mc) {
        if (!(screen(mc) instanceof BrushScreen screen) || screen.preview().settings().intensity() != 100) return false;
        var preview = screen.preview();
        require(preview.settings().mode().equals("paint"), "Expected solid Paint: " + preview.settings());
        require(!preview.creative() && preview.message().isBlank(), "Unexpected preview: " + preview);
        require(preview.costs().equals(Map.of(RED, 20, WHITE, -20)) && preview.stock().getOrDefault(RED, 0) == 20,
                "Unexpected cost or stock: " + preview);
        require(preview.blocks().size() == 20 && wall(mc.level, PlaytestWorld.WHITE_WOOL), "Expected an unchanged wall");
        for (var pos : positions()) {
            var point = new Point(pos.getX(), pos.getY(), pos.getZ());
            require(RED.equals(preview.blocks().get(point)), "Wrong preview at " + point);
        }
        return BrushTerrain.current() != null && BrushTerrain.current().size() == 20;
    }

    private static BrushScreen editor(Minecraft mc) {
        require(screen(mc) instanceof BrushScreen, "Expected the sidebar, found " + screen(mc));
        return (BrushScreen) screen(mc);
    }

    void select(int slot) {
        client("select slot " + slot, mc -> {
            PlaytestInput.select(mc.player, slot);
            return true;
        });
        server("confirm slot " + slot, p -> PlaytestInput.slot(p) == slot);
    }

    void swatch(String name, int slot) {
        client(name, mc -> {
            var editor = editor(mc);
            return PlaytestInput.click(editor, (17 + 17 * slot) * editor.scale(),
                    (99 + 20 * editor.selectedRow()) * editor.scale());
        });
    }

    static final List<String> PATTERNS = List.of("blend", "patches", "vertical", "shadow", "ground", "runoff", "flat", "random");

    void pattern(String name) {
        int index = PATTERNS.indexOf(name);
        require(index >= 0, "Unknown pattern icon " + name);
        click("choose " + name, 16 + 21 * index, 51);
    }

    void openDepth() {
        openPatternAdvanced();
        click("open Depth", 90, 150);
    }

    void openPatternAdvanced() { click("open Advanced pattern settings", 90, 263); }
    void editPalette() {
        client("open Edit with the selected row's pencil", mc -> {
            var editor = editor(mc);
            return PlaytestInput.click(editor, 164 * editor.scale(), (99 + 20 * editor.selectedRow()) * editor.scale());
        });
    }

    void shuffleLayout() {
        openPatternAdvanced();
        click("shuffle layout", SHUFFLE_X, SHUFFLE_LAYOUT_Y);
        back("return home after layout shuffle");
    }

    void back(String name) { click(name, 14, 33); }
    void previous(String name) { click(name, 45, -34); }
    void apply(String name) { click(name, 89, -14); }

    void noAdjustments(String name, int cells) {
        client("scroll in the world with " + name + " selected", mc -> {
            if (screen(mc) != null || !BrushClient.ready()) return false;
            lockedPaint = BrushClient.selection();
            require(lockedPaint.blocks().size() == cells && BrushClient.adjustments().isEmpty()
                    && BrushClient.adjustment().isEmpty(), "Unexpected adjustment for " + name);
            return ReachPlaytest.scroll(mc, -1, 0);
        });
        int[] ticks = {0};
        client("keep the full " + name + " selection and held brush after scrolling", mc -> {
            require(BrushClient.ready() && lockedPaint.equals(BrushClient.selection())
                    && PlaytestInput.slot(mc.player) == 0 && BrushTerrain.current() != null
                    && BrushTerrain.current().size() == cells, "Wheel changed " + name);
            return ++ticks[0] >= 4;
        });
    }

    void cancelPreview(String name) {
        minimize();
        cancelSelection(name);
    }

    void cancelSelection(String name) {
        client(name, mc -> ControlsPlaytest.key(mc, InputConstants.KEY_ESCAPE, 0, InputConstants.PRESS));
        client("release Escape in the world", mc -> ControlsPlaytest.key(mc, InputConstants.KEY_ESCAPE, 0, InputConstants.RELEASE));
        client("release the selection and its preview", mc -> screen(mc) == null && !BrushClient.busySelecting()
                && BrushClient.selection() == null && BrushTerrain.current() == null);
    }

    void click(String name, int x, int y) {
        client(name, mc -> {
            var screen = editor(mc);
            // Hit regions are refreshed on the next frame.
            return PlaytestInput.click(screen, x * screen.scale(),
                    (y < 0 ? screen.panelHeight() + y : y) * screen.scale());
        });
    }

    //? if >=26.3 {
    /*private static Hud hud(Minecraft mc) { return mc.gui.hud; }
    *///?} else {
    private static Gui hud(Minecraft mc) { return mc.gui; }
    //?}

    void waitForActionBar() {
        client("let feedback clear before the screenshot", mc -> {
            try {
                var time = hud(mc).getClass().getDeclaredField("overlayMessageTime");
                time.setAccessible(true);
                return time.getInt(hud(mc)) <= 0;
            } catch (ReflectiveOperationException e) {
                throw new AssertionError("Cannot inspect the action bar", e);
            }
        });
    }

    void feedback(String expected) {
        client("show only in the action bar: " + expected, mc -> {
            try {
                var history = ChatComponent.class.getDeclaredField("allMessages");
                history.setAccessible(true);
                @SuppressWarnings("unchecked")
                var lines = (List<GuiMessage>) history.get(hud(mc).getChat());
                require(lines.stream().noneMatch(line -> expected.equals(line.content().getString())),
                        "Block & Brush posted to chat: " + expected);

                var text = hud(mc).getClass().getDeclaredField("overlayMessageString");
                var time = hud(mc).getClass().getDeclaredField("overlayMessageTime");
                text.setAccessible(true);
                time.setAccessible(true);
                var message = (Component) text.get(hud(mc));
                // Consecutive Undo requests must each produce a new, still visible confirmation.
                if (message == null || message == lastFeedback || time.getInt(hud(mc)) <= 0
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
            var field = hud(mc).getClass().getDeclaredField("overlayMessageString");
            field.setAccessible(true);
            var message = (Component) field.get(hud(mc));
            overlay = message == null ? "" : message.getString();
        } catch (ReflectiveOperationException e) {
            overlay = "unavailable";
        }
        return "screen=" + screen(mc) + " hit=" + (hit == null ? "none" : hit.getBlockPos() + "/" + hit.getDirection())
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
            PlaytestFrame.capture(mc, image -> {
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

    private static boolean panel(NativeImage image) {
        for (int y = 24; y < 230; y += 30)
            if (!gray(image, 3, y, 0x20)) return false;
        return true;
    }

    static boolean home(NativeImage image) {
        if (!panel(image) || !buttonFace(image, 10, 263)) return false;
        for (int row = 0; row < 7; row++)
            if (mint(image, 7, 99 + row * 20)) return true;
        return false;
    }

    static boolean subpage(NativeImage image) {
        return panel(image) && buttonFace(image, 8, 27);
    }

    static boolean depthPage(NativeImage image) {
        return subpage(image) && buttonFace(image, 168, 166) && buttonFace(image, 158, 87);
    }

    private static boolean materials(NativeImage image) {
        return subpage(image) && gray(image, 168, 166, 0x20);
    }

    static boolean buttonFace(NativeImage image, int x, int y) {
        return gray(image, x, y, 0x39) || gray(image, x, y, 0x52);
    }

    static boolean gray(NativeImage image, int x, int y, int shade) {
        return color(image, x, y, shade, shade, shade);
    }

    static boolean tabIndicator(NativeImage image, int x, int y, boolean active) {
        return active ? mint(image, x, y) : gray(image, x, y, 0x47);
    }

    static boolean mint(NativeImage image, int x, int y) {
        return color(image, x, y, 0x8d, 0xe3, 0xcc);
    }

    private static boolean color(NativeImage image, int x, int y, int red, int green, int blue) {
        // GUI scale two. The 178-unit panel must stop eight GUI units before the crosshair.
        double scale = 2 * BrushLayout.scale(image.getWidth() / 2, image.getHeight() / 2);
        int pixel = PlaytestFrame.pixel(image, (int) (x * scale), (int) (y * scale));
        return Math.abs((pixel >> 16 & 255) - red) <= 4 && Math.abs((pixel >> 8 & 255) - green) <= 4
                && Math.abs((pixel & 255) - blue) <= 4;
    }

    // Wait for the actual chunk mesh. The server reply and the render worker finish on different frames.
    private static boolean wallRendered(NativeImage image, boolean red, int top, int bottom) {
        return wallRendered(image, red ? PlaytestWorld.RED_WOOL : PlaytestWorld.WHITE_WOOL, top, bottom);
    }

    private static boolean wallRendered(NativeImage image, Block wool, int top, int bottom) {
        int matching = 0, total = 0;
        for (int x = image.getWidth() * 43 / 100; x < image.getWidth() * 57 / 100; x += 3) {
            for (int y = image.getHeight() * top / 100; y < image.getHeight() * bottom / 100; y += 3) {
                int pixel = PlaytestFrame.pixel(image, x, y);
                int r = pixel >> 16 & 255, g = pixel >> 8 & 255, b = pixel & 255;
                if (wool == PlaytestWorld.RED_WOOL ? r > 2 * g && r > 2 * b
                        : wool == PlaytestWorld.BLUE_WOOL ? b > 2 * r && b > 2 * g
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
        String directory = System.getProperty("block_and_brush.playtest");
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
