package net.j40climb.mallet.client;

import static net.j40climb.mallet.client.BrushPlaytest.require;
import static net.j40climb.mallet.client.MalletWheelInput.screen;
import static net.j40climb.mallet.client.SurfaceWallsPlaytest.CENTER;
import static net.j40climb.mallet.client.SurfaceWallsPlaytest.HALF_HEIGHT;
import static net.j40climb.mallet.client.SurfaceWallsPlaytest.HALF_WIDTH;
import static net.j40climb.mallet.client.SurfaceWallsPlaytest.LAYOUT_SEED;
import static net.j40climb.mallet.client.SurfaceWallsPlaytest.wall;

import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import net.j40climb.mallet.BrushMemory;
import net.j40climb.mallet.BrushNetwork;
import net.j40climb.mallet.DimensionProbe;
import net.j40climb.mallet.ToolTarget;
import net.j40climb.mallet.WorkshopStates;
import net.j40climb.mallet.brush.BrushPreset;
import net.j40climb.mallet.brush.BrushPreview;
import net.j40climb.mallet.brush.BrushSettings;
import net.j40climb.mallet.brush.PaletteBuilder.Style;
import net.j40climb.mallet.edit.Plan.Point;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Applied weathering comparisons from the same camera as Surface Walls. */
final class WeatherWallsPlaytest {
    private static final String STONE = "minecraft:stone";
    private static final String SHADOW_PIN = "minecraft:cyan_concrete", GROUND_PIN = "minecraft:orange_concrete";
    private static final BlockState GRAY = WorkshopStates.decode("minecraft:gray_concrete");
    private static final BlockState FRAME = WorkshopStates.decode("minecraft:polished_andesite");
    private static final BlockState RECESS = WorkshopStates.decode("minecraft:black_concrete");
    private static final int LIP_HALF_WIDTH = 12, LIP_Y = 5, SHADOW_REACH = 4;

    private record Family(String pattern, String capture, List<Style> styles) {}
    private record Draft(BrushPreview preview, Style style, int seed, int steps, Map<Integer, String> pins) {}
    private static final Family SHADOW = new Family("shadow", "shadow", List.of(Style.DARK, Style.DEEP));
    private static final Family GROUND = new Family("ground", "overgrown", List.of(Style.MOSS, Style.EARTH));
    private static final Family RUNOFF = new Family("runoff", "runoff", List.of(Style.DARK, Style.LIGHT, Style.MOSS));
    private static final Family GRADIENT = new Family("vertical", "gradient", List.of(Style.DARK, Style.LIGHT, Style.VALUE));

    private final BrushPlaytest test;
    private BrushPreview preview;
    private List<String> mossPalette;

    WeatherWallsPlaytest(BrushPlaytest test) { this.test = test; }

    void steps() {
        SurfaceWallsPlaytest.prepareGallery(test);
        test.server("lock the Weather Walls gallery to clear noon", p -> {
            var server = PlaytestWorld.level(p).getServer();
            var source = server.createCommandSourceStack();
            server.getCommands().performPrefixedCommand(source, "time set noon");
            server.getCommands().performPrefixedCommand(source, "weather clear");
            return true;
        });
        test.client("receive the clear noon lighting", mc -> {
            boolean clear = !mc.level.isRaining() && !mc.level.isThundering();
            //? if >=26.3 {
            /*return clear && Math.floorMod(mc.level.getOverworldClockTime(), 24000) == 6000;
            *///?} else {
            return clear;
            //?}
        });
        for (var family : List.of(SHADOW, GROUND, RUNOFF, GRADIENT)) {
            for (int style = 0; style < family.styles().size(); style++) capture(family, style);
        }
        styleLifecycle();
        mushroomChoice("minecraft:brown_mushroom_block");
        mushroomChoice("minecraft:red_mushroom_block");
        mushroomChoice("minecraft:mushroom_stem");
        test.client("Weather walls complete", mc -> screen(mc) == null && BrushClient.selection() == null);
    }

    private void capture(Family family, int index) {
        var style = family.styles().get(index);
        var filename = "weather-" + family.capture() + "-" + style.name().toLowerCase(Locale.ROOT);
        opening(family, STONE, true);
        var old = new Draft[1];
        test.client("record the natural opening stone palette", mc -> {
            old[0] = snapshot((BrushScreen) screen(mc));
            return true;
        });
        pattern(family, family.styles().getFirst());
        for (int i = 1; i <= index; i++) style(family.styles().get(i));
        test.client("verify the " + filename + " palette and placement", mc -> {
            var draft = snapshot((BrushScreen) screen(mc));
            require(draft.style() == style && draft.pins().equals(old[0].pins())
                    && draft.seed() == old[0].seed() && draft.preview().settings().seed() == LAYOUT_SEED
                    && !draft.preview().settings().paletteStrip().equals(old[0].preview().settings().paletteStrip()),
                    "Weathering did not adapt the automatic slots while retaining the sampled pin");
            require(preview.settings().reach() == (family == RUNOFF ? 6 : 4),
                    "Wrong default reach for " + filename + ": " + preview.settings().reach());
            if (style == Style.MOSS && family == GROUND) mossPalette = preview.settings().paletteStrip();
            if (style == Style.EARTH) require(!preview.settings().paletteStrip().equals(mossPalette),
                    "Overgrown Earth kept the Moss palette");
            require(!preview.blocks().isEmpty() && preview.blocked().isEmpty(), "No valid wall preview for " + filename);
            require(preview.blocks().keySet().stream().anyMatch(pos -> weatherRegion(family, pos)),
                    "Weathering missed its defining geometry for " + filename);
            for (var pos : preview.blocks().keySet()) {
                var cell = new BlockPos(pos.x(), pos.y(), pos.z());
                require(cell.getZ() == CENTER.getZ() && Math.abs(cell.getX() - CENTER.getX()) <= HALF_WIDTH
                        && Math.abs(cell.getY() - CENTER.getY()) <= HALF_HEIGHT && selectable(family, cell)
                        && original(family, STONE, cell).is(Blocks.STONE),
                        "Weathering reached outside the original stone surface at " + pos);
                if (family == RUNOFF)
                    require(runoffRegion(pos, preview.settings().reach()), "Runoff reached outside the selected stone sill columns at " + pos);
            }
            if (family == RUNOFF) checkRunoffStreaks(preview);
            if (family == SHADOW) checkShadowEdge(preview);
            return true;
        });
        test.apply("apply " + filename + " through the real footer");
        test.client("receive the applied wall and hide the HUD for " + filename, mc -> {
            if (screen(mc) != null || BrushClient.selection() != null || BrushTerrain.current() != null
                    || !matches(mc.level, family, STONE, preview)) return false;
            PlaytestFrame.hideGui(mc, true);
            return true;
        });
        test.server("read every applied cell and its material count for " + filename, p -> {
            require(matches(PlaytestWorld.level(p), family, STONE, preview), "Applied weathering differs from its preview");
            var counts = new TreeMap<String, Integer>();
            for (var id : preview.blocks().values()) counts.merge(id, 1, Integer::sum);
            LogUtils.getLogger().info("WeatherWall\t{}\t{}\t{}\t{}\t{}\t{}", filename, family.pattern(), style,
                    preview.settings().seed(), String.join(",", preview.settings().paletteStrip()), counts);
            return true;
        });
        test.select(8);
        int[] settled = {0};
        test.client("settle the wall with empty hands for " + filename, mc -> mc.player.getMainHandItem().isEmpty()
                && mc.player.getOffhandItem().isEmpty() && ++settled[0] >= 20);
        test.frame(filename, image -> image.getWidth() == SurfaceWallsPlaytest.WIDTH && image.getHeight() == SurfaceWallsPlaytest.HEIGHT);
    }

    private static void checkShadowEdge(BrushPreview preview) {
        require(!preview.settings().tuning().smooth(), "Expected noisy Shadow");
        var depths = new ArrayList<Integer>();
        int spared = 0;
        for (int x = -LIP_HALF_WIDTH; x <= LIP_HALF_WIDTH; x++) {
            var shade = new Point(CENTER.getX() + x, CENTER.getY() + LIP_Y, CENTER.getZ());
            require(preview.blocks().containsKey(shade.offset(0, -1, 0)),
                    "Shadow left a gap directly beneath the ledge at column " + x);
            int lowest = SHADOW_REACH;
            while (!preview.blocks().containsKey(shade.offset(0, -lowest, 0))) lowest--;
            depths.add(lowest);
            if (lowest < SHADOW_REACH) spared++;
        }
        require(spared >= 3 && new HashSet<>(depths).size() > 1,
                "Expected a varied Shadow edge with at least three untouched cells in the lowest row, got depths " + depths);
        for (var pos : preview.blocks().keySet()) {
            require(shadowRegion(pos), "Shadow spilled beyond the ledge's four-block band at " + pos);
        }
    }

    private static void checkRunoffStreaks(BrushPreview preview) {
        require(!preview.settings().tuning().smooth(), "Expected noisy Runoff");
        var lengths = new ArrayList<Integer>();
        int total = 0;
        for (int x : new int[]{-9, -8, -7, 7, 8, 9}) {
            int length = 0;
            var sill = CENTER.offset(x, 1, 0);
            while (length < preview.settings().reach()
                    && preview.blocks().containsKey(new Point(sill.getX(), sill.getY() - length, sill.getZ()))) {
                length++;
            }
            require(length > 0, "Runoff omitted a stone sill cell at " + sill);
            lengths.add(length);
            total += length;
        }
        require(total == preview.blocks().size() && new HashSet<>(lengths).size() > 1,
                "Expected contiguous Runoff streaks of varied lengths, got " + lengths);
    }

    private void opening(Family wall, String source, boolean fresh) {
        test.select(0);
        test.server("prepare the " + source + " surface for " + wall.capture(), p -> {
            var level = PlaytestWorld.level(p);
            for (var pos : wall()) {
                level.setBlock(pos, original(wall, source, pos), Block.UPDATE_CLIENTS);
                level.setBlock(pos.south(), openingCell(wall, pos) ? RECESS : GRAY, Block.UPDATE_CLIENTS);
                level.setBlock(pos.north(), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                level.setBlock(pos.north(2), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
            if (wall == SHADOW) for (int x = -LIP_HALF_WIDTH; x <= LIP_HALF_WIDTH; x++) for (int depth = 1; depth <= 2; depth++) {
                level.setBlock(CENTER.offset(x, LIP_Y, -depth), FRAME, Block.UPDATE_CLIENTS);
            }
            if (fresh) DimensionProbe.freshBlendBrush(p);
            return true;
        });
        test.client("aim at the unchanged stone pier", mc -> {
            if (!matches(mc.level, wall, source, null)) return false;
            var hit = ToolTarget.pick(mc.player);
            if (hit == null || !hit.getBlockPos().equals(CENTER) || hit.getDirection() != Direction.NORTH) return false;
            PlaytestFrame.hideGui(mc, false);
            return true;
        });
        test.openEditor();
        var expected = new HashSet<BlockPos>();
        for (var pos : wall()) if (selectable(wall, pos)) expected.add(pos.immutable());
        test.client("read the actual sampled " + source + " selection", mc -> {
            var editor = (BrushScreen) screen(mc);
            var opened = editor.preview();
            if (opened.requestPalette() || !opened.equals(BrushClient.selection()) || WorkshopTarget.selectedCount() == 0) return false;
            int expectedCells = expected.size();
            boolean expectedFallingSupport = wall != RUNOFF;
            require(opened.source().equals(source) && opened.face() == Direction.NORTH
                    && opened.support().supportsFalling() == expectedFallingSupport && WorkshopTarget.selectedCount() == expectedCells,
                    "Wrong weathering selection: source=" + opened.source() + ", face=" + opened.face()
                            + ", support=" + opened.support() + ", cells=" + WorkshopTarget.selectedCount()
                            + " (expected " + expectedCells + ")");
            if (fresh) require(opened.settings().pattern().equals("blend") && editor.paletteStyle() == Style.SUBTLE
                    && snapshot(editor).pins().equals(Map.of(0, source)), "Fresh weathering did not start from the ordinary sampled Blend");
            preview = opened;
            if (fresh) BrushNetwork.send("update", opened.id(), withSeed(opened.settings()), BrushClient.editorRequest(mc));
            return true;
        });
        test.server("verify the exact front-face selection on the server", p -> {
            DimensionProbe.checkSelection(p, expected);
            return true;
        });
        if (fresh) {
            test.client("wait for the fixed layout seed without regenerating the strip", mc -> {
                var next = ((BrushScreen) screen(mc)).preview();
                if (next.id() == preview.id()) return false;
                require(next.settings().equals(withSeed(preview.settings())), "Setting the fixture seed changed the sampled brush");
                preview = next;
                return true;
            });
        }
    }

    private void pattern(Family family, Style expectedStyle) {
        test.pattern(family.pattern());
        test.client("receive " + family.pattern() + " with style " + expectedStyle, mc -> {
            var editor = (BrushScreen) screen(mc);
            var next = editor.preview();
            if (next.id() == preview.id()) return false;
            require(next.settings().pattern().equals(family.pattern()) && editor.paletteStyle() == expectedStyle,
                    "Unexpected pattern style: " + next.settings().pattern() + " " + editor.paletteStyle());
            preview = next;
            return true;
        });
    }

    private void style(Style expected) {
        test.click("choose weathering style " + expected, 78, BrushPlaytest.SHUFFLE_Y);
        test.client("receive the palette for " + expected, mc -> {
            var editor = (BrushScreen) screen(mc);
            var next = editor.preview();
            if (next.id() == preview.id()) return false;
            require(editor.paletteStyle() == expected, "Wrong style after cycling: " + editor.paletteStyle());
            preview = next;
            return true;
        });
    }

    private void pin(String id) {
        test.swatch("open the interior swatch before pinning " + id, 1);
        test.chooseSwatch(id);
        test.client("receive the exact explicit interior pin " + id, mc -> {
            var editor = (BrushScreen) screen(mc);
            if (editor.preview().id() == preview.id()) return false;
            require(editor.pinned(1) && editor.workingColors().get(1).equals(id), "Wrong explicit pin: " + id);
            preview = editor.preview();
            return true;
        });
    }

    private void styleLifecycle() {
        var before = new Draft[1];
        var away = new Draft[1];
        var sidebar = new BrushScreen[1];
        var brush = new ItemStack[1];
        var savedBrush = new ItemStack[1];
        var treatment = new BrushPreset[1];
        int[] savedSlot = {-1};
        long[] loadedRevision = {-1};
        opening(SHADOW, STONE, true);
        pattern(SHADOW, Style.DARK);
        style(Style.DEEP);
        pin(SHADOW_PIN);
        test.client("remember Deep Shadow before leaving the active selection", mc -> {
            brush[0] = mc.player.getMainHandItem();
            sidebar[0] = (BrushScreen) screen(mc);
            before[0] = snapshot(sidebar[0]);
            return true;
        });
        test.minimize();
        var wheel = new ControlsPlaytest(test);
        wheel.chooseBrushMode("paint");
        wheel.chooseBrushMode("texture");
        test.openEditor();
        test.client("the wheel round-trip restores the exact Deep Shadow in a new editor", mc -> {
            var editor = (BrushScreen) screen(mc);
            if (editor.preview().requestPalette()) return false;
            require(editor != sidebar[0] && ItemStack.matches(brush[0], mc.player.getMainHandItem()),
                    "The wheel round-trip did not reopen the same held brush");
            sameDraft(before[0], snapshot(editor));
            preview = editor.preview();
            return true;
        });
        pattern(GROUND, Style.MOSS);
        style(Style.EARTH);
        pin(GROUND_PIN);
        test.client("overwrite the same slot in the separate Earth draft", mc -> {
            away[0] = snapshot((BrushScreen) screen(mc));
            require(away[0].pins().equals(Map.of(0, STONE, 1, GROUND_PIN))
                    && before[0].pins().equals(Map.of(0, STONE, 1, SHADOW_PIN)), "Need two different pattern pins");
            return true;
        });
        pattern(SHADOW, Style.DEEP);
        test.client("returning to Deep restores its exact draft before any other edit", mc -> {
            sameDraft(before[0], snapshot((BrushScreen) screen(mc)));
            return true;
        });
        pattern(GROUND, Style.EARTH);
        test.client("park on Earth with Deep dormant before minimizing", mc -> {
            sidebar[0] = (BrushScreen) screen(mc);
            sameDraft(away[0], snapshot(sidebar[0]));
            return true;
        });
        test.minimize();
        test.openEditor();
        test.client("J reopened a new editor while Deep was still dormant", mc -> {
            var editor = (BrushScreen) screen(mc);
            require(editor != sidebar[0] && mc.player.getMainHandItem() == brush[0], "J did not reopen the same held brush in a new editor");
            sameDraft(away[0], snapshot(editor));
            preview = editor.preview();
            return true;
        });
        pattern(SHADOW, Style.DEEP);
        test.client("Deep survives J even when it was dormant on reopen", mc -> {
            sameDraft(before[0], snapshot((BrushScreen) screen(mc)));
            return true;
        });
        test.click("star the exact Deep Shadow treatment", BrushPlaytest.SAVE_X, BrushPlaytest.SAVED_Y);
        test.client("wait for the Deep save reply", mc -> {
            var editor = (BrushScreen) screen(mc);
            if (editor.preview().id() == preview.id() || editor.savedCount() != 1) return false;
            sameDraft(before[0], snapshot(editor));
            preview = editor.preview();
            return true;
        });
        test.server("the saved Deep treatment carries style and both pin controls", p -> {
            var held = p.getMainHandItem();
            var entries = BrushMemory.entries(held);
            require(held.is(brush[0].getItem()) && held.getCount() == brush[0].getCount() && entries.size() == 1,
                    "Save changed the brush item or its shelf: " + entries);
            var saved = entries.getFirst();
            var controls = saved.controls();
            require(saved.settings().equals(before[0].preview().settings()) && controls != null && controls.style() == Style.DEEP
                    && controls.pins() == 3 && controls.seed() == before[0].seed() && controls.steps() == before[0].steps(),
                    "The authoritative Deep save lost generator controls");
            savedBrush[0] = held.copy();
            treatment[0] = saved;
            savedSlot[0] = PlaytestInput.slot(p);
            return true;
        });
        test.client("receive the exact saved brush component in the original slot", mc ->
                PlaytestInput.slot(mc.player) == savedSlot[0] && ItemStack.matches(savedBrush[0], mc.player.getMainHandItem()));
        pattern(GROUND, Style.EARTH);
        test.click("open the one-entry All saved page", 45, 187);
        test.click("load the Deep treatment directly from the saved row", 15, 55);
        test.client("Load restores the saved Deep palette and its exact placement", mc -> {
            var editor = (BrushScreen) screen(mc);
            if (editor.showingAllSaved() || editor.preview().id() == preview.id()) return false;
            sameDraft(before[0], snapshot(editor));
            loadedRevision[0] = editor.preview().id();
            return true;
        });
        test.cancelPreview("finish the old selection before sampling a different wall");
        opening(SHADOW, "minecraft:tuff", false);
        test.client("the same brush freshly samples Tuff without restoring the old Deep draft", mc -> {
            var editor = (BrushScreen) screen(mc);
            var fresh = snapshot(editor);
            var held = mc.player.getMainHandItem();
            require(PlaytestInput.slot(mc.player) == savedSlot[0] && ItemStack.matches(savedBrush[0], held)
                    && editor.savedCount() == 1 && BrushMemory.entries(held).equals(List.of(treatment[0])),
                    "Fresh J changed the held brush or its exact saved Deep preset");
            var settings = fresh.preview().settings();
            Style defaultStyle = Style.initial(settings.pattern());
            var strip = settings.paletteStrip();
            require(fresh.preview().id() > loadedRevision[0] && fresh.pins().equals(Map.of(0, "minecraft:tuff"))
                    && fresh.style() == defaultStyle && fresh.seed() == 0 && strip.getFirst().equals("minecraft:tuff")
                    && !strip.contains(SHADOW_PIN) && !strip.contains(GROUND_PIN),
                    "Wrong fresh Tuff draft: pattern=" + settings.pattern() + ", style=" + fresh.style() + " (expected "
                            + defaultStyle + "), pins=" + fresh.pins() + ", seed=" + fresh.seed() + ", strip=" + strip
                            + ", revision=" + fresh.preview().id() + " versus loaded " + loadedRevision[0]);
            return true;
        });
        test.server("fresh Tuff selection kept the brush slot and exact authoritative saved treatment", p -> {
            var held = p.getMainHandItem();
            require(PlaytestInput.slot(p) == savedSlot[0] && ItemStack.matches(savedBrush[0], held)
                    && BrushMemory.entries(held).equals(List.of(treatment[0])), "Fresh Tuff selection changed the saved brush server-side");
            return true;
        });
        test.cancelPreview("leave the fresh Tuff selection without painting");
    }

    private void mushroomChoice(String id) {
        opening(GRADIENT, STONE, true);
        test.pattern("flat");
        test.client("enter Solid for the explicit " + id + " placement", mc -> {
            var editor = (BrushScreen) screen(mc);
            if (editor.preview().id() == preview.id()) return false;
            require(editor.preview().settings().wheelMode().equals("paint"), "Mushroom placement needs Solid");
            preview = editor.preview();
            return true;
        });
        test.swatch("open the real mushroom picker", 0);
        test.client("all three exterior mushroom textures remain independent manual faces", mc -> {
            var editor = (BrushScreen) screen(mc);
            var faces = new SwatchFace(preview, false);
            var textures = new HashSet<Object>();
            for (String item : List.of("minecraft:brown_mushroom_block", "minecraft:red_mushroom_block", "minecraft:mushroom_stem")) {
                require(editor.colorGroup(item) >= 0 && faces.variants(item, STONE).contains(item)
                        && faces.automaticVariants(item, STONE).contains(item) && textures.add(faces.textureKey(item)),
                        "Mushroom face is missing, duplicated or treated as oriented timber: " + item);
            }
            return true;
        });
        test.chooseSwatch(id);
        test.client("verify exact north-facing mushroom preview for " + id, mc -> {
            var next = ((BrushScreen) screen(mc)).preview();
            if (next.id() == preview.id()) return false;
            require(next.blocks().size() == (2 * HALF_WIDTH + 1) * (2 * HALF_HEIGHT + 1),
                    "Solid did not cover the entire mushroom canvas: " + id);
            for (var pos : wall()) {
                String placed = next.blocks().get(new Point(pos.getX(), pos.getY(), pos.getZ()));
                require(placed != null && mushroomFace(WorkshopStates.decode(placed), id, pos),
                        "Wrong connected mushroom preview at " + pos + ": " + placed);
            }
            preview = next;
            return true;
        });
        test.apply("place " + id + " through the real footer");
        test.server("all committed cells keep the exterior mushroom face for " + id, p -> {
            var level = PlaytestWorld.level(p);
            for (var pos : wall()) if (!mushroomFace(level.getBlockState(pos), id, pos)) return false;
            return true;
        });
        test.client("receive the committed mushroom face and cleared selection", mc -> {
            if (BrushClient.selection() != null || BrushTerrain.current() != null) return false;
            for (var pos : wall()) if (!mushroomFace(mc.level.getBlockState(pos), id, pos)) return false;
            return true;
        });
    }

    private static boolean mushroomFace(BlockState state, String id, BlockPos pos) {
        int x = pos.getX() - CENTER.getX(), y = pos.getY() - CENTER.getY();
        return state.is(WorkshopStates.decode(id).getBlock()) && state.getValue(BlockStateProperties.NORTH)
                && state.getValue(BlockStateProperties.SOUTH)
                && state.getValue(BlockStateProperties.WEST) == (x == -HALF_WIDTH)
                && state.getValue(BlockStateProperties.EAST) == (x == HALF_WIDTH)
                && state.getValue(BlockStateProperties.DOWN) == (y == -HALF_HEIGHT)
                && state.getValue(BlockStateProperties.UP) == (y == HALF_HEIGHT);
    }

    private static Draft snapshot(BrushScreen editor) {
        var pins = new HashMap<Integer, String>();
        var colors = editor.workingColors();
        for (int slot = 0; slot < colors.size(); slot++) if (editor.pinned(slot)) pins.put(slot, colors.get(slot));
        return new Draft(editor.preview(), editor.paletteStyle(), editor.paletteSeed(), editor.paletteSize(), Map.copyOf(pins));
    }

    private static void sameDraft(Draft expected, Draft actual) {
        require(expected.style() == actual.style() && expected.seed() == actual.seed() && expected.steps() == actual.steps()
                && expected.pins().equals(actual.pins()) && expected.preview().settings().equals(actual.preview().settings())
                && expected.preview().blocks().equals(actual.preview().blocks())
                && expected.preview().blocked().equals(actual.preview().blocked()), "Did not restore the exact weathering draft");
    }

    private static BrushSettings withSeed(BrushSettings settings) {
        return new BrushSettings(settings.mode(), settings.pattern(), settings.mix(), settings.darker(), settings.intensity(),
                settings.size(), settings.reach(), LAYOUT_SEED, settings.tuning());
    }

    private static boolean openingCell(Family family, BlockPos pos) {
        int y = pos.getY() - CENTER.getY();
        return family == RUNOFF && Math.abs(Math.abs(pos.getX() - CENTER.getX()) - 8) <= 1 && y >= 2 && y <= 4;
    }

    private static boolean selectable(Family family, BlockPos pos) {
        // The projecting lip hides one 25-cell strip on the same wall plane.
        boolean behindLip = family == SHADOW && pos.getY() == CENTER.getY() + LIP_Y
                && Math.abs(pos.getX() - CENTER.getX()) <= LIP_HALF_WIDTH;
        return !behindLip && !openingCell(family, pos);
    }

    private static BlockState original(Family family, String source, BlockPos pos) {
        // The stone lintel, jambs and sill belong to the same plane and the same sample.
        return openingCell(family, pos) ? Blocks.AIR.defaultBlockState() : WorkshopStates.decode(source);
    }

    private static boolean matches(Level level, Family family, String source, BrushPreview preview) {
        for (var pos : wall()) {
            String id = preview == null ? null : preview.blocks().get(new Point(pos.getX(), pos.getY(), pos.getZ()));
            var expected = id == null ? original(family, source, pos) : WorkshopStates.decode(id);
            if (level.getBlockState(pos) != expected
                    || level.getBlockState(pos.south()) != (openingCell(family, pos) ? RECESS : GRAY)) return false;
        }
        if (family == SHADOW) for (int x = -LIP_HALF_WIDTH; x <= LIP_HALF_WIDTH; x++) for (int depth = 1; depth <= 2; depth++) {
            if (level.getBlockState(CENTER.offset(x, LIP_Y, -depth)) != FRAME) return false;
        }
        return true;
    }

    private static boolean runoffRegion(Point pos, int reach) {
        int x = pos.x() - CENTER.getX(), y = pos.y() - CENTER.getY();
        // The first runoff cell is the stone sill, directly beneath the first air block.
        return Math.abs(Math.abs(x) - 8) <= 1 && y <= 1 && y > 1 - reach;
    }

    private static boolean shadowRegion(Point pos) {
        int depth = CENTER.getY() + LIP_Y - pos.y();
        return pos.z() == CENTER.getZ() && Math.abs(pos.x() - CENTER.getX()) <= LIP_HALF_WIDTH
                && depth >= 1 && depth <= SHADOW_REACH;
    }

    private static boolean weatherRegion(Family family, Point pos) {
        int x = pos.x() - CENTER.getX(), y = pos.y() - CENTER.getY();
        if (family == SHADOW) return shadowRegion(pos);
        if (family == GROUND) return y == -HALF_HEIGHT;
        if (family == RUNOFF) return runoffRegion(pos, 6);
        return Math.abs(x) <= HALF_WIDTH && pos.z() == CENTER.getZ();
    }
}
