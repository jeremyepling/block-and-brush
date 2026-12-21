package net.j40climb.mallet.client;

import static net.j40climb.mallet.client.BrushPlaytest.require;
import static net.j40climb.mallet.client.MalletWheelInput.screen;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.Map;
import net.j40climb.mallet.BoxOrientation;
import net.j40climb.mallet.ToolTarget;
import net.j40climb.mallet.WorkshopStates;
import net.j40climb.mallet.edit.BoxTransform;
import net.j40climb.mallet.edit.Plan.Point;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

/** Real corner, middle-click, scroll and Use actions in a private Survival world. */
final class SketchbookPlaytest {
    private static final Block RED = PlaytestWorld.RED_WOOL, BLUE = PlaytestWorld.BLUE_WOOL, WHITE = PlaytestWorld.WHITE_WOOL;
    private static final BlockPos SOURCE = new BlockPos(6, 151, 6), CUT = SOURCE.south(5);
    private static final BlockPos DESTINATION = SOURCE.east(5);
    private static final BlockPos SUPPORT = DESTINATION.below();
    private static final Map<BlockPos, Block> ORIGINAL = layout(SOURCE, 0, 0, 2, 0, 2, 1);
    private static final Map<BlockPos, Block> RAISED = layout(SOURCE.above(), 0, 0, 2, 0, 2, 1);
    private static final Map<BlockPos, Block> ROTATED = layout(SOURCE.above(), 1, 0, 1, 2, 0, 2);
    private static final Map<BlockPos, Block> FLIPPED = layout(SOURCE.above(), 0, 0, 0, 2, 1, 2);
    private static final Map<BlockPos, Block> CUT_SAMPLE = Map.of(CUT, BLUE, CUT.offset(1, 0, 1), WHITE);
    private static final Map<BlockPos, Block> COPY_PASTE = layout(DESTINATION, 0, 0, 2, 0, 2, 1);
    private static final Map<BlockPos, Block> CUT_PASTE = Map.of(DESTINATION, BLUE, DESTINATION.offset(1, 0, 1), WHITE);
    private static final BlockPos VERTICAL = new BlockPos(8, 151, 3);
    private static final Block SLAB = Blocks.STONE_SLAB;
    private static final int STOCK = 12;
    private final BrushPlaytest test;

    SketchbookPlaytest(BrushPlaytest test) { this.test = test; }

    void steps() {
        test.select(0);
        test.server("build two asymmetric blueprints and stock Survival materials once", p -> {
            var level = PlaytestWorld.level(p);
            level.setBlockAndUpdate(new BlockPos(4, 151, 2), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(SUPPORT, Blocks.STONE.defaultBlockState());
            ORIGINAL.forEach((pos, block) -> level.setBlockAndUpdate(pos, block.defaultBlockState()));
            CUT_SAMPLE.forEach((pos, block) -> level.setBlockAndUpdate(pos, block.defaultBlockState()));
            PlaytestWorld.teleport(p, level, 4.5, 152, 2.5, 0);
            var inventory = p.getInventory();
            inventory.clearContent();
            inventory.setItem(0, new ItemStack(item("mallet")));
            inventory.setItem(1, new ItemStack(item("architects_sketchbook")));
            inventory.setItem(9, new ItemStack(RED, STOCK));
            inventory.setItem(10, new ItemStack(BLUE, STOCK));
            inventory.setItem(11, new ItemStack(WHITE, STOCK));
            p.inventoryMenu.broadcastChanges();
            return true;
        });
        test.client("receive the Mallet and initial source", mc -> held(mc.player, "mallet")
                && Math.abs(mc.player.getX() - 4.5) < .01 && Math.abs(mc.player.getY() - 152) < .01
                && matches(mc.level, SOURCE, 2, ORIGINAL));
        move();

        test.select(1);
        test.client("receive the Sketchbook in hand", mc -> held(mc.player, "architects_sketchbook"));
        capture("copy", SOURCE, SOURCE.offset(2, 0, 1));
        test.feedback("Copied · 3 blocks");
        ledger("Copy left both sources and Survival stock unchanged", ORIGINAL, CUT_SAMPLE, Map.of(), STOCK);
        savePlan();
        paste(COPY_PASTE);
        ledger("Copy paste placed every material and spent one of each", ORIGINAL, CUT_SAMPLE, COPY_PASTE, STOCK - 1);
        undo();
        ledger("Undo refunded every material from copy paste", ORIGINAL, CUT_SAMPLE, Map.of(), STOCK);

        capture("cut", CUT, CUT.offset(1, 0, 1));
        test.feedback("Cut pending · 2 blocks");
        ledger("Cut left its own source standing until paste", ORIGINAL, CUT_SAMPLE, Map.of(), STOCK);
        staleCut();
        paste(CUT_PASTE);
        ledger("Cut paste moved the second source without charging stock", ORIGINAL, Map.of(), CUT_PASTE, STOCK);
        undo();
        ledger("Undo restored the cut source and cleared its destination", ORIGINAL, CUT_SAMPLE, Map.of(), STOCK);

        loadPlan();
        paste(COPY_PASTE);
        ledger("Loaded Tower reproduced the saved asymmetry and original cost", ORIGINAL, CUT_SAMPLE, COPY_PASTE, STOCK - 1);
        undo();
        flipY();
        nativeOrientation();
        ledger("Sketchbook scenario restored every block and Survival material", ORIGINAL, CUT_SAMPLE, Map.of(), STOCK);
        anotherWorld();
    }

    private void flipY() {
        test.server("build the two-level slab sample and stock slabs", p -> {
            p.level().setBlockAndUpdate(VERTICAL, RED.defaultBlockState());
            p.level().setBlockAndUpdate(VERTICAL.above(), slab(SlabType.BOTTOM));
            p.level().setBlockAndUpdate(VERTICAL.offset(1, 1, 1), WHITE.defaultBlockState());
            p.getInventory().setItem(12, new ItemStack(SLAB, STOCK));
            p.inventoryMenu.broadcastChanges();
            return true;
        });
        capture("copy", VERTICAL, VERTICAL.offset(1, 1, 1));
        test.feedback("Copied · 3 blocks");
        lockPaste(Map.of(DESTINATION, RED, DESTINATION.above(), SLAB, DESTINATION.offset(1, 1, 1), WHITE));
        for (String setting : new String[]{"Z", "X", "Rotation", "Flip"}) middle("cycle Paste to " + setting);
        test.client("Paste reached the Flip setting", mc -> WorkshopTarget.moveCycle().active() == MalletControls.MoveSetting.FLIP);

        test.client("scroll from no flip to Flip X", mc -> ReachPlaytest.scroll(mc, 1, 1));
        test.client("Flip X mirrors the sample east to west", mc -> placements("paste", Map.of(
                DESTINATION.east(), RED, DESTINATION.east().above(), SLAB, DESTINATION.south().above(), WHITE)));
        test.client("scroll from Flip X to Flip Z", mc -> ReachPlaytest.scroll(mc, 1, 1));
        test.client("Flip Z mirrors the sample north to south", mc -> placements("paste", Map.of(
                DESTINATION.south(), RED, DESTINATION.south().above(), SLAB, DESTINATION.east().above(), WHITE)));
        test.client("scroll from Flip Z to Flip Y", mc -> ReachPlaytest.scroll(mc, 1, 1));
        test.client("Flip Y lowers the slab and changes it to a top-half slab", mc -> {
            if (!placements("paste", Map.of(DESTINATION.above(), RED, DESTINATION, SLAB,
                    DESTINATION.offset(1, 0, 1), WHITE))) return false;
            var position = new Point(DESTINATION.getX(), DESTINATION.getY(), DESTINATION.getZ());
            return slab(SlabType.TOP).equals(WorkshopStates.decode(WorkshopTarget.preview().placements().get(position)));
        });
        test.frame("sketchbook-flip-y", image -> image.getWidth() == 1280);
        use("paste the vertically flipped slab sample", "paste");
        test.server("Flip Y placed a top-half slab below the moved red block and spent each material once", p -> {
            if (!matches(p.level(), DESTINATION, 1, Map.of(DESTINATION.above(), RED, DESTINATION, SLAB,
                    DESTINATION.offset(1, 0, 1), WHITE))) return false;
            require(p.level().getBlockState(DESTINATION).equals(slab(SlabType.TOP)), "Pasted slab is not top-half");
            require(verticalSourceIntact(p.level()), "Copy Paste changed the original slab sample");
            var stock = p.getInventory();
            require(stock.countItem(RED.asItem()) == STOCK - 1 && stock.countItem(WHITE.asItem()) == STOCK - 1
                    && stock.countItem(SLAB.asItem()) == STOCK - 1 && stock.countItem(BLUE.asItem()) == STOCK,
                    "Wrong Survival stock after vertically flipped Paste");
            return true;
        });
        undo();
        test.server("Flip Y Undo restored the slab stock and preserved every source block", p -> {
            require(p.getInventory().countItem(SLAB.asItem()) == STOCK, "Undo lost or duplicated slabs");
            require(verticalSourceIntact(p.level()), "Undo changed the original slab sample");
            return true;
        });
    }

    private static boolean verticalSourceIntact(Level level) {
        return matches(level, VERTICAL, 1, Map.of(VERTICAL, RED, VERTICAL.above(), SLAB,
                VERTICAL.offset(1, 1, 1), WHITE)) && level.getBlockState(VERTICAL.above()).equals(slab(SlabType.BOTTOM));
    }

    private void nativeOrientation() {
        test.server("native Flip Y preserves stair facing and refuses floor snow", p -> {
            var flip = BoxOrientation.forTransform(new BoxTransform(0, 3));
            var stair = Blocks.STONE_STAIRS.defaultBlockState()
                    .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST)
                    .setValue(BlockStateProperties.HALF, Half.BOTTOM);
            String stairId = "minecraft:stone_stairs[facing=east,half=bottom,shape=straight,waterlogged=false]";
            var flipped = WorkshopStates.decode(flip.apply(stairId));
            require(flipped.equals(stair.setValue(BlockStateProperties.HALF, Half.TOP)),
                    "Flip Y must set stairs to top-half and retain facing and shape");

            String snow = "minecraft:snow";
            try {
                flip.apply(snow);
            } catch (IllegalStateException expected) {
                require(expected.getMessage().equals("Cannot turn " + snow + " upside down"),
                        "Unexpected reason for rejecting floor snow: " + expected.getMessage());
                return true;
            }
            throw new AssertionError("Flip Y accepted a floor snow layer");
        });
    }

    private static BlockState slab(SlabType half) {
        return SLAB.defaultBlockState().setValue(SlabBlock.TYPE, half);
    }

    private void anotherWorld() {
        test.client("leave the first world after saving Tower", mc -> {
            //? if >=26.1 {
            mc.disconnectFromWorld(Component.literal("Test the personal Library in another world"));
            //?} else {
            /*mc.level.disconnect();
            mc.disconnect();
            mc.setScreen(new TitleScreen());
            *///?}
            return true;
        });
        test.client("create a different disposable Survival world", mc -> {
            if (!(screen(mc) instanceof TitleScreen title) || PlaytestWorld.loading(mc) || mc.getSingleplayerServer() != null)
                return false;
            PlaytestWorld.create(mc, title, "sketchbook-library-world");
            return true;
        });
        test.server("supply only a Paste support and materials in the second world", p -> {
            if (!PlaytestWorld.loaded(p)) return false;
            var level = PlaytestWorld.level(p);
            level.setBlockAndUpdate(new BlockPos(4, 151, 2), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(SUPPORT, Blocks.STONE.defaultBlockState());
            PlaytestWorld.teleport(p, level, 4.5, 152, 2.5, 0);
            var stock = p.getInventory();
            stock.setItem(0, new ItemStack(item("architects_sketchbook")));
            stock.setItem(9, new ItemStack(RED, STOCK));
            stock.setItem(10, new ItemStack(BLUE, STOCK));
            stock.setItem(11, new ItemStack(WHITE, STOCK));
            p.inventoryMenu.broadcastChanges();
            return true;
        });
        test.client("receive a fresh Sketchbook and support in the second world", mc -> screen(mc) == null
                && held(mc.player, "architects_sketchbook") && Math.abs(mc.player.getY() - 152) < .01
                && mc.level.getBlockState(SUPPORT).is(Blocks.STONE));
        loadPlan();
        paste(COPY_PASTE);
        test.server("Personal Library loaded and pasted Tower in a second world", p -> {
            if (!matches(p.level(), DESTINATION, 2, COPY_PASTE)) return false;
            require(matches(p.level(), SOURCE, 2, Map.of()) && matches(p.level(), CUT, 1, Map.of()),
                    "The second world unexpectedly contains the original sources");
            var stock = p.getInventory();
            require(stock.countItem(RED.asItem()) == STOCK - 1 && stock.countItem(BLUE.asItem()) == STOCK - 1
                    && stock.countItem(WHITE.asItem()) == STOCK - 1, "Wrong Tower cost in the second world");
            return true;
        });
    }

    private void move() {
        mode("move");
        corners("move", SOURCE, SOURCE.offset(2, 0, 1));
        awaitAxis(Direction.Axis.Z);
        middle("cycle from Z to X");
        awaitAxis(Direction.Axis.X);
        middle("cycle from X to Y");
        awaitAxis(Direction.Axis.Y);
        test.client("scroll up to move one block above the original", mc -> ReachPlaytest.scroll(mc, 1, 0));
        test.client("preview the raised sample before rotation", mc -> placements("move", RAISED));
        middle("cycle from Y to Rotation");
        test.client("scroll once to rotate clockwise", mc -> ReachPlaytest.scroll(mc, 1, 0));
        test.client("preview the clockwise rotation above the source", mc -> placements("move", ROTATED));
        middle("cycle from Rotation to Flip");
        test.client("scroll once to mirror X", mc -> ReachPlaytest.scroll(mc, 1, 0));
        test.client("preview the rotated and mirrored layout", mc -> placements("move", FLIPPED));
        test.frame("move-rotation-and-flip", image -> image.getWidth() == 1280);
        ledger("Move preview did not remove its source or spend stock", ORIGINAL, CUT_SAMPLE, Map.of(), STOCK);
        use("commit rotated and mirrored Move", "move");
        ledger("Move committed the preview and relocated each block once", FLIPPED, CUT_SAMPLE, Map.of(), STOCK);
        undo();
        ledger("Move Undo restored every block and stock", ORIGINAL, CUT_SAMPLE, Map.of(), STOCK);
    }

    private void capture(String mode, BlockPos first, BlockPos last) {
        mode(mode);
        corners(mode, first, last);
        use("confirm " + mode + " selection", mode);
    }

    private void openLibrary(boolean captureWheel) {
        test.client("hold C to open the Sketchbook wheel", mc ->
                ControlsPlaytest.key(mc, InputConstants.KEY_C, 0, InputConstants.PRESS));
        test.client("point at Library on the Sketchbook wheel", mc -> {
            if (!(screen(mc) instanceof MalletWheelScreen wheel)) return false;
            var library = wheel.children().stream().filter(RadialButton.class::isInstance)
                    .map(RadialButton.class::cast).filter(button -> button.action().id().equals("library"))
                    .findFirst().orElseThrow(() -> new AssertionError("No Library wedge"));
            PlaytestInput.move(mc, library.getX() + library.getWidth() / 2, library.getY() + library.getHeight() / 2);
            return true;
        });
        if (captureWheel) test.frame("sketchbook-wheel", image -> image.getWidth() == 1280);
        test.client("release C over Library", mc -> {
            KeyMapping.set(PlaytestInput.binding(InputConstants.KEY_C), false);
            require(PlaytestInput.release(screen(mc), InputConstants.KEY_C), "Sketchbook ignored wheel release");
            return true;
        });
        test.client("receive the Library list", mc -> screen(mc) instanceof SketchbookScreen library && library.ready());
    }

    private void savePlan() {
        openLibrary(true);
        test.client("name the copied blueprint Tower and click Save", mc -> {
            var library = (SketchbookScreen) screen(mc);
            var name = library.children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast)
                    .findFirst().orElseThrow(() -> new AssertionError("Library is missing the plan name field"));
            name.setValue("Tower");
            clickLibraryButton(library, Component.translatable("sketchbook.block_and_brush.save").getString());
            return true;
        });
        test.feedback("Saved Tower");
        test.client("show Tower in the Sketchbook Library", mc ->
                screen(mc) instanceof SketchbookScreen library && library.ready() && library.containsPlan("Tower"));
        test.frame("sketchbook-library", image -> image.getWidth() == 1280);
        test.client("close Library without replacing the clipboard", mc -> {
            screen(mc).onClose();
            return screen(mc) == null;
        });
    }

    private void loadPlan() {
        openLibrary(false);
        test.client("click Tower's Load row in the Library", mc -> {
            clickLibraryButton((SketchbookScreen) screen(mc), "Tower");
            return true;
        });
        test.feedback("Loaded Tower");
        test.client("Library closed after loading Tower", mc -> screen(mc) == null);
    }

    private static void clickLibraryButton(SketchbookScreen library, String label) {
        var button = library.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                .filter(child -> child.getMessage().getString().equals(label)).findFirst()
                .orElseThrow(() -> new AssertionError("Library is missing " + label));
        require(button.isActive() && PlaytestInput.click(library, button.getX() + button.getWidth() / 2,
                button.getY() + button.getHeight() / 2), "Library click failed for " + label);
    }

    private void staleCut() {
        test.server("replace one source block after Cut without capturing a new selection", p -> {
            p.level().setBlockAndUpdate(CUT, RED.defaultBlockState());
            return true;
        });
        aim(SUPPORT, Direction.UP);
        test.client("reject a Paste offer for the stale Cut at the original destination", mc ->
                ready("paste") && WorkshopTarget.preview().message().equals("Cut source changed. Select again"));
        ledger("Stale Cut left the newer source and stock intact and placed nothing", ORIGINAL,
                Map.of(CUT, RED, CUT.offset(1, 0, 1), WHITE), Map.of(), STOCK);
        test.server("restore the original cut source for a fresh control", p -> {
            p.level().setBlockAndUpdate(CUT, BLUE.defaultBlockState());
            return true;
        });
        capture("cut", CUT, CUT.offset(1, 0, 1));
        test.feedback("Cut pending · 2 blocks");
    }

    private void corners(String mode, BlockPos first, BlockPos last) {
        aim(first, Direction.NORTH);
        test.client("left-click the first " + mode + " corner", mc -> {
            if (!ready(mode) || !WorkshopTarget.preview().vertices().isEmpty()) return false;
            KeyMapping.click(mc.options.keyAttack.getDefaultKey());
            return true;
        });
        test.client("show the first " + mode + " corner", mc ->
                ready(mode) && WorkshopTarget.preview().vertices().contains(first));
        // Approaching from above clears the first corner even when the two cubes overlap in yaw.
        aim(last, Direction.UP);
        test.client("left-click the opposite " + mode + " corner", mc -> {
            if (!ready(mode) || !WorkshopTarget.preview().vertices().contains(first)) return false;
            KeyMapping.click(mc.options.keyAttack.getDefaultKey());
            return true;
        });
        test.client("lock the " + mode + " box", mc -> WorkshopTarget.adjusting() && ready(mode));
    }

    private void paste(Map<BlockPos, Block> expected) {
        lockPaste(expected);
        use("paste the locked blueprint", "paste");
    }

    private void lockPaste(Map<BlockPos, Block> expected) {
        aim(SUPPORT, Direction.UP);
        test.client("show Paste at the face-adjacent minimum corner", mc -> placements("paste", expected));
        test.client("left-click to lock Paste", mc -> {
            if (!placements("paste", expected)) return false;
            KeyMapping.click(mc.options.keyAttack.getDefaultKey());
            return true;
        });
        test.client("confirm Paste locked the displayed offer", mc ->
                WorkshopTarget.adjusting() && placements("paste", expected));
    }

    private void aim(BlockPos pos, Direction face) {
        test.client("aim at " + pos + " " + face, mc -> {
            var eye = mc.player.getEyePosition();
            double x = pos.getX() + .5 + .5 * face.getStepX() - eye.x;
            double y = pos.getY() + .5 + .5 * face.getStepY() - eye.y;
            double z = pos.getZ() + .5 + .5 * face.getStepZ() - eye.z;
            mc.player.setYRot((float) -Math.toDegrees(Math.atan2(x, z)));
            mc.player.setXRot((float) -Math.toDegrees(Math.atan2(y, Math.hypot(x, z))));
            return true;
        });
        test.server("server ray reaches " + pos + " " + face, p -> aimed(p, pos, face));
        test.client("client ray reaches " + pos + " " + face, mc -> aimed(mc.player, pos, face));
    }

    private void mode(String mode) {
        test.client("choose " + mode + " on the held Block & Brush tool", mc -> {
            if (screen(mc) != null) return false;
            MalletWheelInput.send(mc, "mallet mode " + mode);
            return true;
        });
    }

    private void awaitAxis(Direction.Axis axis) {
        test.client("Move uses the original " + axis + " axis", mc -> WorkshopTarget.motionAxis() == axis);
    }

    private void middle(String name) {
        test.client(name, mc -> {
            KeyMapping.click(mc.options.keyPickItem.getDefaultKey());
            return true;
        });
    }

    private void use(String name, String mode) {
        test.client(name, mc -> {
            if (!WorkshopTarget.adjusting() || !ready(mode)) return false;
            KeyMapping.click(mc.options.keyUse.getDefaultKey());
            return true;
        });
    }

    private void undo() {
        test.client("undo the committed Block & Brush edit once", mc -> {
            if (screen(mc) != null || WorkshopTarget.adjusting()) return false;
            MalletWheelInput.send(mc, "mallet undo");
            return true;
        });
        test.feedback("undo · OK");
    }

    private void ledger(String name, Map<BlockPos, Block> source, Map<BlockPos, Block> cut,
                        Map<BlockPos, Block> destination, int count) {
        test.server(name, p -> {
            require(!p.isCreative() && p.getAbilities().mayBuild, "Expected Survival");
            if (!matches(p.level(), SOURCE, 2, source) || !matches(p.level(), CUT, 1, cut)
                    || !matches(p.level(), DESTINATION, 2, destination)) return false;
            for (Block block : new Block[]{RED, BLUE, WHITE}) {
                int actual = p.getInventory().countItem(block.asItem());
                require(actual == count, "Expected " + count + " of " + block + ", found " + actual);
            }
            return true;
        });
    }

    private static boolean ready(String mode) {
        return WorkshopTarget.previewReady() && WorkshopTarget.preview().mode().equals(mode);
    }

    private static boolean placements(String mode, Map<BlockPos, Block> expected) {
        if (!ready(mode)) return false;
        var preview = WorkshopTarget.preview();
        if (!preview.message().isBlank() || !preview.blocked().isEmpty()
                || preview.placements().size() != expected.size()) return false;
        return preview.placements().entrySet().stream().allMatch(entry -> {
            var point = entry.getKey();
            var state = WorkshopStates.decode(entry.getValue());
            return state != null && state.is(expected.getOrDefault(new BlockPos(point.x(), point.y(), point.z()), Blocks.AIR));
        });
    }

    private static boolean aimed(Player player, BlockPos pos, Direction face) {
        var hit = ToolTarget.pick(player);
        return hit != null && hit.getBlockPos().equals(pos) && hit.getDirection() == face;
    }

    private static boolean matches(Level level, BlockPos origin, int width, Map<BlockPos, Block> expected) {
        for (var pos : BlockPos.betweenClosed(origin, origin.offset(width, 1, width))) {
            if (!level.getBlockState(pos).is(expected.getOrDefault(pos, Blocks.AIR))) return false;
        }
        return true;
    }

    private static Map<BlockPos, Block> layout(BlockPos origin, int rx, int rz, int bx, int bz, int wx, int wz) {
        return Map.of(origin.offset(rx, 0, rz), RED, origin.offset(bx, 0, bz), BLUE, origin.offset(wx, 0, wz), WHITE);
    }

    private static Item item(String id) {
        return BuiltInRegistries.ITEM.getOptional(Identifier.parse("block_and_brush:" + id)).orElseThrow();
    }

    private static boolean held(Player player, String id) { return player.getMainHandItem().getItem() == item(id); }
}
