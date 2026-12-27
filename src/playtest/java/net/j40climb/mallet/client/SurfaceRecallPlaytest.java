package net.j40climb.mallet.client;

import static net.j40climb.mallet.client.BrushPlaytest.require;
import static net.j40climb.mallet.client.MalletWheelInput.screen;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.j40climb.mallet.BrushNetwork;
import net.j40climb.mallet.DimensionProbe;
import net.j40climb.mallet.ToolTarget;
import net.j40climb.mallet.WorkshopStates;
import net.j40climb.mallet.brush.BrushColor;
import net.j40climb.mallet.brush.BrushPreset;
import net.j40climb.mallet.brush.BrushPreview;
import net.j40climb.mallet.brush.BrushSettings;
import net.j40climb.mallet.brush.PaletteBuilder;
import net.j40climb.mallet.edit.Plan.Point;
import net.minecraft.client.KeyMapping;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Commit two wall treatments with one brush, then recall the first without replanning it. */
final class SurfaceRecallPlaytest {
    private static final BlockPos A = new BlockPos(7, 156, 14), ANCHOR = A.east(4);
    private static final BlockPos B = A.east(16);
    private static final int A_CELLS = 117, B_CELLS = 25;
    private static final BlockState HAND_EDIT = Blocks.OBSIDIAN.defaultBlockState();
    private static final BlockState BACKING = WorkshopStates.decode("minecraft:black_concrete");
    private static final List<String> A_COLORS = List.of("minecraft:calcite", "minecraft:light_gray_concrete", "minecraft:polished_andesite");
    private static final List<String> B_COLORS = List.of("minecraft:red_concrete", "minecraft:orange_concrete", "minecraft:magenta_concrete");
    private static final List<String> RUNOFF_COLORS = List.of("minecraft:gray_concrete", "minecraft:deepslate_tiles", "minecraft:blackstone");
    private static final BrushSettings FIRST = BrushSettings.defaults("texture", A_COLORS, 9107).withColors(A_COLORS);
    private static final BrushSettings SECOND = BrushSettings.defaults("texture", B_COLORS, 2213).withColors(B_COLORS);

    private final BrushPlaytest test;
    private ItemStack held;
    private BrushPreview aBlend, bBlend, runoff, attackRecall;
    private Set<WorkshopTarget.Line> aOutline;

    SurfaceRecallPlaytest(BrushPlaytest test) { this.test = test; }

    void steps() {
        test.select(0);
        test.server("build the framed stone wall and the independent quartz wall", p -> {
            var level = PlaytestWorld.level(p);
            p.setGameMode(GameType.CREATIVE);
            p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            DimensionProbe.freshBlendBrush(p);
            held = p.getMainHandItem();
            for (var pos : wallA()) {
                level.setBlock(pos, opening(pos) ? Blocks.AIR.defaultBlockState() : Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
                level.setBlock(pos.south(), BACKING, Block.UPDATE_CLIENTS);
            }
            for (var pos : wallB()) level.setBlock(pos, Blocks.QUARTZ_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
            for (var aim : List.of(ANCHOR, B))
                level.setBlock(new BlockPos(aim.getX(), 154, 8), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
            level.setBlock(new BlockPos(B.getX(), 154, 19), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
            return PlaytestWorld.teleport(p, level, ANCHOR.getX() + .5, 155, 8.5, 0);
        });
        aim(ANCHOR);
        test.openEditor();
        configure("the first Blend", FIRST, 2);
        test.swatch("open slot two of the first Blend", 1);
        test.client("pin slot two of the first Blend", mc -> {
            var editor = (BrushScreen) screen(mc);
            return editor.pinned(1) || PlaytestInput.click(editor, BrushPlaytest.cellCenter(1) * editor.scale(), 56 * editor.scale());
        });
        test.back("return to the first Blend controls");
        test.client("record the first Blend and its exact selection before Apply", mc -> {
            var editor = (BrushScreen) screen(mc);
            if (WorkshopTarget.lines().isEmpty()) return false;
            verifyPins(editor, 2);
            aBlend = editor.preview();
            requireBlend(aBlend, FIRST, A_CELLS, Direction.NORTH);
            aOutline = Set.copyOf(WorkshopTarget.lines());
            return true;
        });
        cycleModes();
        apply("the first Blend");
        test.server("verify the first Blend committed before moving to quartz", p -> {
            DimensionProbe.brushCleared(p);
            require(p.getMainHandItem() == held, "The first Apply switched brushes");
            verifyA(PlaytestWorld.level(p), false, null);
            return PlaytestWorld.teleport(p, PlaytestWorld.level(p), B.getX() + .5, 155, 8.5, 0);
        });

        aim(B);
        test.openEditor();
        oppositeFace();
        configure("the second Blend", SECOND, 0);
        test.client("record the different Blend on quartz before Apply", mc -> {
            bBlend = ((BrushScreen) screen(mc)).preview();
            requireBlend(bBlend, SECOND, B_CELLS, Direction.SOUTH);
            return true;
        });
        apply("the second Blend");
        test.server("verify the second Blend and replace only the first wall's aimed block", p -> {
            DimensionProbe.brushCleared(p);
            require(p.getMainHandItem() == held, "The second Apply switched brushes");
            var level = PlaytestWorld.level(p);
            verifyB(level);
            verifyA(level, false, null);
            var painted = level.getBlockState(ANCHOR);
            require(painted != Blocks.STONE.defaultBlockState() && painted != HAND_EDIT, "The anchor must receive real Blend paint");
            level.setBlock(ANCHOR, HAND_EDIT, Block.UPDATE_CLIENTS);
            return PlaytestWorld.teleport(p, level, ANCHOR.getX() + .5, 155, 8.5, 0);
        });

        aim(ANCHOR);
        test.client("the foreign block is visible with no active selection before J", mc -> mc.level.getBlockState(ANCHOR) == HAND_EDIT
                && BrushClient.selection() == null && BrushTerrain.current() == null);
        test.openEditor();
        inspect("fresh J restores the first Blend and leaves Apply disabled", FIRST, 2);
        test.cancelPreview("clear the recalled Blend before the independent Attack check");
        test.client("Attack targets the edited anchor with no preexisting selection", mc -> {
            if (!aimed(mc.player, ANCHOR) || BrushClient.selection() != null) return false;
            KeyMapping.click(mc.options.keyAttack.getDefaultKey());
            return true;
        });
        test.client("the first Attack reply restores the Blend without proposing edits", mc -> {
            var preview = BrushClient.selection();
            if (preview == null) return false;
            require(screen(mc) == null, "Attack unexpectedly opened the sidebar");
            requireIdle(preview, FIRST);
            attackRecall = preview;
            return true;
        });
        test.client("attempt world confirmation on the idle recalled wall", mc -> {
            KeyMapping.click(mc.options.keyUse.getDefaultKey());
            return true;
        });
        var confirmTick = new long[]{-1};
        test.server("world confirmation leaves both walls unchanged", p -> {
            var level = PlaytestWorld.level(p);
            if (confirmTick[0] < 0) confirmTick[0] = level.getGameTime();
            verifyA(level, true, null);
            verifyB(level);
            return level.getGameTime() >= confirmTick[0] + 4;
        });
        test.client("world confirmation did not replace the idle recall or send an edit", mc -> {
            require(attackRecall.equals(BrushClient.selection()), "World confirmation changed the idle recall");
            requireIdle(attackRecall, FIRST);
            return true;
        });
        test.openEditor();
        inspect("J after Attack still leaves the recalled first Blend idle", FIRST, 2);

        test.pattern("runoff");
        test.client("the real pattern button enables an editable Runoff draft", mc ->
                ((BrushScreen) screen(mc)).preview().settings().pattern().equals("runoff"));
        var weather = new BrushSettings("weather", "runoff", RUNOFF_COLORS, false, 100, 3, BrushSettings.RUNOFF_REACH,
                7419, BrushSettings.Tuning.DEFAULT).withColors(RUNOFF_COLORS);
        configure("the contrasting Runoff treatment", weather, 0);
        test.client("Runoff adds streaks only below the opening", mc -> {
            runoff = ((BrushScreen) screen(mc)).preview();
            require(runoff.message().isBlank() && runoff.blocked().isEmpty() && runoff.blocks().size() > 5,
                    "Expected an actionable Runoff layer: " + runoff);
            for (int x = -2; x <= 2; x++)
                require(runoff.blocks().containsKey(point(A.east(x))), "Runoff missed the sill column " + x);
            runoff.blocks().forEach((pos, color) -> require(pos.x() >= A.getX() - 2 && pos.x() <= A.getX() + 2
                    && pos.z() == A.getZ() && pos.y() <= A.getY() && pos.y() > A.getY() - weather.reach()
                    && RUNOFF_COLORS.contains(color), "Runoff escaped the window streaks at " + pos + ": " + color));
            return true;
        });
        test.server("Runoff planning leaves the applied Blend and anchor edit intact", p -> {
            verifyA(PlaytestWorld.level(p), true, null);
            return true;
        });
        apply("the Runoff layer");
        test.server("the Runoff layer actually changes its streaks and preserves everything else", p -> {
            DimensionProbe.brushCleared(p);
            var level = PlaytestWorld.level(p);
            verifyA(level, true, runoff);
            verifyB(level);
            return true;
        });
        test.openEditor();
        inspect("a fresh J recalls the latest applied Runoff without proposing more paint", weather, 0);
        test.cancelPreview("leave the latest recalled Runoff idle");
        test.server("Surface recall complete", p -> {
            DimensionProbe.brushCleared(p);
            verifyA(PlaytestWorld.level(p), true, runoff);
            return true;
        });
    }

    private void cycleModes() {
        var controls = new ControlsPlaytest(test);
        test.minimize();
        controls.chooseBrushMode("paint");
        test.client("the wheel actually switched the locked wall to Paint", mc -> {
            var preview = BrushClient.selection();
            return preview != null && preview.settings().wheelMode().equals("paint");
        });
        controls.chooseBrushMode("texture");
        test.client("the Texture wheel reply restores the first Blend without a sidebar edit", mc -> {
            var preview = BrushClient.selection();
            if (preview == null || !preview.settings().wheelMode().equals("texture")) return false;
            require(preview.settings().equals(FIRST) && preview.blocks().equals(aBlend.blocks()),
                    "Returning to Texture lost the original Blend draft");
            return true;
        });
        test.openEditor();
        test.client("the wheel round trip preserves the authored pin before Apply", mc -> {
            var editor = (BrushScreen) screen(mc);
            require(editor.preview().settings().equals(FIRST) && editor.preview().blocks().equals(aBlend.blocks()),
                    "Reopening J after the wheel round trip changed the Blend");
            verifyPins(editor, 2);
            // The caller applies directly, without a sidebar update that could restore server-side pins.
            return true;
        });
    }

    private void oppositeFace() {
        var north = new BrushPreview[1];
        configure("the unsaved north-face diagnostic Blend", FIRST, 0);
        test.client("record the north-face draft before walking around the free-standing wall", mc -> {
            north[0] = ((BrushScreen) screen(mc)).preview();
            require(north[0].settings().equals(FIRST) && north[0].face() == Direction.NORTH
                    && WorkshopTarget.selectedCount() == B_CELLS && !north[0].blocks().isEmpty(),
                    "Expected an unsaved north-face draft on the quartz wall");
            return true;
        });
        test.minimize();
        test.server("move to the south side without dropping the brush", p -> {
            require(p.getMainHandItem() == held, "Moving around the wall switched brushes");
            return PlaytestWorld.teleport(p, PlaytestWorld.level(p), B.getX() + .5, 155, 19.5, 0);
        });
        test.client("aim from the south at the very same quartz block while North is still selected", mc -> {
            if (mc.player.getZ() < 19) return false;
            mc.player.setYRot(180);
            var hit = ToolTarget.pick(mc.player);
            if (hit == null || !hit.getBlockPos().equals(B) || hit.getDirection() != Direction.SOUTH) return false;
            require(north[0].equals(BrushClient.selection()), "The setup lost the north-face draft before J");
            return true;
        });
        test.openEditor();
        test.client("J on the opposite face samples fresh quartz instead of reopening the north-face draft", mc -> {
            var editor = (BrushScreen) screen(mc);
            var preview = editor.preview();
            require(preview.face() == Direction.SOUTH && preview.source().equals("minecraft:quartz_block")
                    && WorkshopTarget.selectedCount() == B_CELLS, "J kept the original north-facing selection or lost the wall");
            require(!editor.workingColors().isEmpty() && editor.workingColors().getFirst().equals("minecraft:quartz_block"),
                    "J carried the unsaved north-face palette to the south face: " + editor.workingColors());
            verifyPins(editor, 1);
            return true;
        });
    }

    private void aim(BlockPos pos) {
        test.client("aim at the intended north wall", mc -> aimed(mc.player, pos));
    }

    private static boolean aimed(Player player, BlockPos pos) {
        var hit = ToolTarget.pick(player);
        return hit != null && hit.getBlockPos().equals(pos) && hit.getDirection() == Direction.NORTH;
    }

    private void configure(String name, BrushSettings settings, int pins) {
        var preset = new BrushPreset(settings, new BrushPreset.Controls(settings.mix().getFirst(), BrushColor.Pick.AUTO,
                settings.mix().size(), 0, PaletteBuilder.Scheme.BLEND, pins, PaletteBuilder.Style.initial(settings.pattern())));
        test.client("configure " + name + " with fixed placement and swatch order", mc -> {
            var editor = (BrushScreen) screen(mc);
            BrushNetwork.preset("sidebar", editor.preview().id(), preset, BrushClient.editorRequest(mc));
            return true;
        });
        test.client("receive the exact settings for " + name, mc -> {
            var editor = (BrushScreen) screen(mc);
            return editor.preview().settings().equals(settings) && editor.preview().equals(BrushClient.selection());
        });
    }

    private void apply(String name) {
        test.apply("Apply " + name);
        test.client("receive completion of " + name, mc -> screen(mc) == null && BrushClient.selection() == null && BrushTerrain.current() == null);
    }

    private void inspect(String name, BrushSettings settings, int pins) {
        test.client(name, mc -> {
            var editor = (BrushScreen) screen(mc);
            requireIdle(editor.preview(), settings);
            require(editor.workingColors().equals(settings.paletteStrip()) && aOutline.equals(new HashSet<>(WorkshopTarget.lines())),
                    "Recalled the wrong working palette or locked wall outline");
            verifyPins(editor, pins);
            require(!PlaytestInput.click(editor, 123 * editor.scale(), (editor.panelHeight() - 13) * editor.scale()),
                    "Recall made Apply clickable");
            return true;
        });
    }

    private static void requireIdle(BrushPreview preview, BrushSettings settings) {
        require(preview.settings().equals(settings), "Wrong recalled treatment: " + preview.settings() + ", expected " + settings);
        require(preview.message().isBlank() && preview.blocks().isEmpty() && preview.blocked().isEmpty()
                && preview.costs().isEmpty() && BrushTerrain.current() == null && WorkshopTarget.selectedCount() == A_CELLS,
                "Recall proposed paint, reported a warning, or lost the selection: " + preview);
    }

    private static void verifyPins(BrushScreen editor, int pins) {
        for (int i = 0; i < editor.workingColors().size(); i++)
            require(editor.pinned(i) == ((pins & (1 << i)) != 0), "Wrong recalled pin state at slot " + i);
    }

    private static void requireBlend(BrushPreview preview, BrushSettings settings, int cells, Direction face) {
        require(preview.settings().equals(settings) && preview.face() == face && preview.blocks().size() == cells
                && new HashSet<>(preview.blocks().values()).size() > 1 && WorkshopTarget.selectedCount() == cells,
                "The independently authored Blend must change the whole wall with several shades: " + preview);
    }

    private void verifyA(Level level, boolean handEdit, BrushPreview layer) {
        for (var pos : wallA()) {
            BlockState expected = opening(pos) ? Blocks.AIR.defaultBlockState() : WorkshopStates.decode(aBlend.blocks().get(point(pos)));
            if (handEdit && pos.equals(ANCHOR)) expected = HAND_EDIT;
            String next = layer == null ? null : layer.blocks().get(point(pos));
            if (next != null) {
                var layered = WorkshopStates.decode(next);
                require(expected != layered, "The Runoff layer did not recolor its Blend cell at " + pos);
                expected = layered;
            }
            require(level.getBlockState(pos) == expected && level.getBlockState(pos.south()) == BACKING,
                    "Wrong wall A state or backing at " + pos + ": expected " + expected + ", got " + level.getBlockState(pos));
        }
    }

    private void verifyB(Level level) {
        for (var pos : wallB())
            require(level.getBlockState(pos) == WorkshopStates.decode(bBlend.blocks().get(point(pos))), "Wrong wall B state at " + pos);
    }

    private static boolean opening(BlockPos pos) {
        return Math.abs(pos.getX() - A.getX()) <= 2 && pos.getY() > A.getY() && pos.getY() <= A.getY() + 3;
    }

    private static Iterable<BlockPos> wallA() { return BlockPos.betweenClosed(A.offset(-5, -7, 0), A.offset(5, 4, 0)); }
    private static Iterable<BlockPos> wallB() { return BlockPos.betweenClosed(B.offset(-2, -2, 0), B.offset(2, 2, 0)); }
    private static Point point(BlockPos pos) { return new Point(pos.getX(), pos.getY(), pos.getZ()); }
}
