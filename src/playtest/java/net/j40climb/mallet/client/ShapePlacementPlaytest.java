package net.j40climb.mallet.client;

import static net.j40climb.mallet.client.BrushPlaytest.require;
import static net.j40climb.mallet.client.MalletWheelInput.screen;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.j40climb.mallet.ExtrudeStop;
import net.j40climb.mallet.ToolTarget;
import net.j40climb.mallet.edit.Plan.Point;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Prove two real corner clicks, live planes, locked variants and paid placement in Survival. */
final class ShapePlacementPlaytest {
    private static final BlockPos FIRST = new BlockPos(7, 162, 11);
    private static final BlockPos FIRST_SUPPORT = FIRST.west();
    private static final BlockPos WALL_FIRST_SUPPORT = FIRST.south();
    private static final BlockPos FLOOR_FIRST_SUPPORT = FIRST.below();
    private static final BlockPos WALL_SUPPORT = new BlockPos(9, 164, 12);
    private static final BlockPos FLOOR_SUPPORT = new BlockPos(10, 161, 14);
    private static final BlockPos CUBE_LAST = new BlockPos(9, 164, 13);
    private static final BlockPos AIR_FIRST = new BlockPos(7, 162, 14);
    private static final BlockPos AIR_LAST = new BlockPos(11, 164, 12);
    private static final BlockPos AWAY = new BlockPos(11, 164, 13);
    private static final BlockPos HOLLOW_CENTER = FIRST.offset(1, 1, 1);
    private static final BlockPos EXTRUDE_SOURCE = new BlockPos(8, 163, 12);
    private static final Vec3 EXTRUDE_GRAB = new Vec3(8.5, 163.5, 12);
    private static final Vec3 EXTRUDE_PULL = new Vec3(8.5, 162.4, 12);
    private static final Direction FIRST_FACE = Direction.EAST;
    private static final int STOCK = 64;
    private static final int CURSOR_GOLD = 0xffffce62;
    private static final int CURSOR_MINT = 0xffbdffec;
    private static final int CUBE_ARROW_GOLD = 0xffffdf85;
    private static final int CUBE_ARROW_MINT = 0xff90ffe0;
    private static final String RED = "minecraft:red_wool";
    private static final Identifier MALLET = Identifier.parse("block_and_brush:mallet");
    private static final Set<BlockPos> WALL_SUPPORTS = Set.of(WALL_FIRST_SUPPORT, WALL_SUPPORT, FLOOR_SUPPORT);
    private static final Set<BlockPos> AIR_WALL_SUPPORTS = Set.of(WALL_FIRST_SUPPORT, FLOOR_SUPPORT);
    private static final Set<BlockPos> FLOOR_SUPPORTS = Set.of(FLOOR_FIRST_SUPPORT, FLOOR_SUPPORT);
    private static final Set<BlockPos> CUBE_SUPPORTS = Set.of(FIRST_SUPPORT);
    private final BrushPlaytest test;
    private int canceledDragReleaseTick;
    private int refusedScrollTick;
    private int comparisonEventTick;
    private int cubeReleaseTick;
    private int extrudeDistance;
    private int extrudeReleaseTick;
    private long extrudeReleasedServerTick;
    private ExtrudeStop initialExtrudeStop;

    ShapePlacementPlaytest(BrushPlaytest test) { this.test = test; }

    void steps() {
        test.select(0);
        test.server("prepare floating supports and stock 64 wool in Survival", p -> {
            var level = PlaytestWorld.level(p);
            level.setBlockAndUpdate(new BlockPos(7, 160, 6), Blocks.STONE.defaultBlockState());
            for (var pos : WALL_SUPPORTS) level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
            PlaytestWorld.teleport(p, level, 7.5, 161, 6.5, 0);
            p.getInventory().clearContent();
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(BuiltInRegistries.ITEM.getOptional(MALLET).orElseThrow()));
            p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(PlaytestWorld.RED_WOOL, STOCK));
            p.inventoryMenu.broadcastChanges();
            return balance(p, STOCK);
        });
        test.client("arrive with the Mallet and 64 wool", mc -> screen(mc) == null
                && Math.abs(mc.player.getY() - 161) < .01 && mc.player.getOffhandItem().getCount() == STOCK
                && matches(mc.level, WALL_SUPPORTS, Set.of()));
        mode("rectangle");
        wallRectangle();
        floorRectangle();
        ceilingRectangle();
        test.server("restore the original low platform and supports for Cube", p -> {
            p.level().removeBlock(FLOOR_FIRST_SUPPORT, false);
            p.level().removeBlock(FLOOR_SUPPORT, false);
            p.level().setBlockAndUpdate(FIRST_SUPPORT, Blocks.STONE.defaultBlockState());
            PlaytestWorld.teleport(p, PlaytestWorld.level(p), 7.5, 161, 6.5, 0);
            return balance(p, STOCK);
        });
        test.client("wait for the Cube fixture to reach the client", mc ->
                Math.abs(mc.player.getY() - 161) < .01 && matches(mc.level, CUBE_SUPPORTS, Set.of()));
        airFirstRectangle();
        mode("cube");
        var solid = cells(FIRST, CUBE_LAST);
        var hollow = new HashSet<>(solid);
        hollow.remove(HOLLOW_CENTER);

        cubeCorners(hollow);
        commitAndUndo("cube", false, FIRST, CUBE_LAST, CUBE_SUPPORTS, hollow);

        cubeCorners(hollow);
        test.client("Shift-scroll once to switch the locked Cube from Hollow to Solid", mc ->
                preview("cube", true, false, FIRST, CUBE_LAST, hollow) && shiftScroll(mc));
        test.client("Solid fills the same Cube and adds its center to the 27-wool cost", mc ->
                preview("cube", true, true, FIRST, CUBE_LAST, solid));
        commitAndUndo("cube", true, FIRST, CUBE_LAST, CUBE_SUPPORTS, solid);
        dragCube(hollow);
        cancelAndRestartCube(hollow, solid);

        dragExtrude();
        test.server("Mallet Rectangle and Cube complete", p ->
                balance(p, STOCK) && matches(p.level(), CUBE_SUPPORTS, Set.of()));
    }

    private void mode(String mode) {
        test.client("choose " + mode + " through the Mallet wheel command", mc -> {
            if (screen(mc) != null) return false;
            MalletWheelInput.send(mc, "mallet mode " + mode);
            return true;
        });
        test.feedback("mallet · " + mode);
    }

    private void wallRectangle() {
        var last = WALL_SUPPORT.north();
        var wall = cells(FIRST, last);
        face("Rectangle first wall corner", WALL_FIRST_SUPPORT, Direction.NORTH);
        pin("rectangle", FIRST, "the support's NORTH face");
        face("Rectangle opposite wall corner", WALL_SUPPORT, Direction.NORTH);
        test.client("live Rectangle has nine XY cells and an internal positioning grid", mc ->
                preview("rectangle", false, false, FIRST, last, wall) && wallGrid());
        test.frame("rectangle-wall-live-grid", image -> image.getWidth() > 0);
        test.client("a live Rectangle defaults to Drag before any comparison input", mc ->
                WorkshopTarget.rectangleGesture().equals("drag"));
        gesture("scroll");
        test.client("an M tap keeps the nine live cells and the first pin", mc ->
                preview("rectangle", false, false, FIRST, last, wall));
        gesture("click");
        gesture("drag");

        face("other support below the locked XY plane", FLOOR_SUPPORT, Direction.UP);
        test.client("aiming at an UP face changes the endpoint without turning the XY plane", mc -> {
            var ghost = WorkshopTarget.preview();
            return WorkshopTarget.previewReady() && ghost != null && ghost.mode().equals("rectangle")
                    && ghost.vertices().equals(List.of(FIRST)) && ghost.extension().size() == 2
                    && !ghost.extension().getLast().equals(last) && !ghost.placements().isEmpty()
                    && ghost.placements().keySet().stream().allMatch(cell -> cell.z() == FIRST.getZ());
        });

        var obstacle = new BlockPos(10, 163, 11);
        test.server("place an obstacle one cell beyond the open wall side", p ->
                p.level().setBlockAndUpdate(obstacle, Blocks.STONE.defaultBlockState()));
        aim("just inside the Rectangle obstacle's west edge", new Vec3(10.01, 163.5, 11.5));
        test.client("the blocked in-plane aim snaps west into the adjacent open cell", mc ->
                mc.level.getBlockState(obstacle).is(Blocks.STONE) && faceHit(mc.player, obstacle, Direction.WEST)
                        && preview("rectangle", false, false, FIRST, obstacle.west(), cells(FIRST, obstacle.west())));

        test.server("clear the obstacle and second support for air projection", p -> {
            p.level().removeBlock(obstacle, false);
            return p.level().removeBlock(WALL_SUPPORT, false);
        });
        aim("Rectangle wall plane through air", Vec3.atCenterOf(last));
        var rectangleAir = new BlockPos(10, 165, 13);
        test.server("server sees the eight-block air endpoint beyond the Rectangle wall", p -> airHit(p, rectangleAir));
        test.client("Rectangle projects through air into the same nine-cell XY wall", mc ->
                airHit(mc.player, rectangleAir) && matches(mc.level, AIR_WALL_SUPPORTS, Set.of())
                        && preview("rectangle", false, false, FIRST, last, wall));
        lock("rectangle", FIRST, last, wall);
        adjustWall(wall, last);
    }

    private void adjustWall(Set<BlockPos> wall, BlockPos last) {
        var shifted = cells(FIRST.north(), last.north());
        var edge = cells(FIRST, last.east());
        var corner = cells(FIRST, last.east(2).above());
        var wider = cells(FIRST, last.east(2));
        test.client("the newly locked Rectangle still uses Drag", mc ->
                WorkshopTarget.rectangleGesture().equals("drag") && wallPreview(wall));
        dragCursor("rectangle-drag-edge", "east edge in Drag", 9.5, 163.5, RectangleEditor.Handle.E);
        dragCursor("rectangle-drag-corner", "upper east corner in Drag", 9.5, 164.5, RectangleEditor.Handle.NE);
        dragCursor("rectangle-drag-center", "center in Drag", 8.5, 163.5, RectangleEditor.Handle.CENTER);
        for (var handle : RectangleEditor.Handle.values()) {
            wallHandle(handle.name() + " Rectangle handle in Drag", 8.5 + handle.u, 163.5 + handle.v);
            test.client("the locked Rectangle exposes handle " + handle, mc ->
                    WorkshopTarget.rectangle().hover(mc) == handle && wallPreview(wall));
        }
        gesture("scroll");
        compareHeldKey(wall, last);

        wallHandle("center", 8.5, 163.5);
        scrollWall(wall);
        expectWall("center scroll moves the whole sheet one block outward", shifted);
        escapeRectangle("undo the center scroll");
        expectWall("Escape restores the original sheet", wall);

        wallHandle("east edge", 9.5, 163.5);
        test.frame("rectangle-wall-scroll-east", image -> !cursorPixels(image, CURSOR_GOLD, 6)
                && !cursorPixels(image, CURSOR_MINT, 6));
        scrollWall(wall);
        expectWall("east edge scroll adds one column", edge);
        wallHandle("the broad Rectangle face, one block off center", 8.05, 163.5);
        test.client("the broad face exposes the depth handle even away from its center", mc ->
                WorkshopTarget.rectangle().hover(mc) == RectangleEditor.Handle.CENTER && wallPreview(edge));
        var widenedAndShifted = cells(FIRST.north(), last.east().north());
        scrollWall(edge);
        expectWall("scroll on the broad face moves the widened sheet out one layer", widenedAndShifted);
        escapeRectangle("undo only the broad-face depth adjustment");
        expectWall("the widened Rectangle stays locked", edge);
        gesture("click");
        gesture("drag");
        wallHandle("the off-center broad face in Drag", 8.05, 163.5);
        test.client("hold Attack on the broad face", mc -> {
            if (!wallPreview(edge) || WorkshopTarget.rectangle().hover(mc) != RectangleEditor.Handle.CENTER) return false;
            attack(mc.options.keyAttack);
            mc.options.keyAttack.setDown(true);
            return true;
        });
        test.client("aim downward four degrees with the broad face grabbed", mc -> {
            if (!mc.options.keyAttack.isDown() || !WorkshopTarget.rectangle().grabbing()) return false;
            mc.player.setXRot(mc.player.getXRot() + 4);
            return true;
        });
        test.client("aiming down pulls the whole widened sheet toward the player, then release", mc -> {
            if (!WorkshopTarget.rectangle().grabbing() || !wallPreview(widenedAndShifted)) return false;
            mc.options.keyAttack.setDown(false);
            return true;
        });
        test.client("release keeps the shifted draft", mc ->
                !WorkshopTarget.rectangle().grabbing() && wallPreview(widenedAndShifted));
        escapeRectangle("undo the released broad-face drag");
        expectWall("the widened Rectangle stays locked at its original depth", edge);
        gesture("scroll");
        wallHandle("upper east corner", 10.5, 164.5);
        scrollWall(edge);
        expectWall("corner scroll adds both adjoining sides", corner);
        escapeRectangle("undo only the corner scroll");
        expectWall("Escape leaves the earlier east edge scroll applied", edge);
        escapeRectangle("undo the east edge scroll");
        expectWall("second Escape restores the nine-cell locked wall", wall);

        gesture("click");
        wallHandle("east edge for click-aim-click", 9.5, 163.5);
        clickWall("pick the east edge with Attack", wall);
        wallHandle("one column farther east for click-aim-click", 10.5, 163.5);
        clickWall("confirm the click-aim-click resize", edge);
        expectWall("click-aim-click accepts the twelve-cell wall", edge);

        gesture("drag");
        dragEast(edge, wider);
        test.client("the held Drag cursor still owns the east edge", mc ->
                WorkshopTarget.rectangle().grabbing() && WorkshopTarget.rectangle().hover(mc) == RectangleEditor.Handle.E);
        test.frame("rectangle-drag-held", image -> cursorPixels(image, CURSOR_MINT, 10));
        test.client("Escape cancels the visibly resized draft while Attack stays held", mc -> {
            if (!mc.options.keyAttack.isDown() || !wallPreview(wider)) return false;
            tapEscape(mc);
            require(mc.options.keyAttack.isDown(), "Escape released Attack before the canceled drag could be checked");
            return true;
        });
        test.client("the held, canceled drag restores the twelve-cell wall before release", mc -> {
            if (!wallPreview(edge)) return false;
            require(mc.options.keyAttack.isDown(), "Attack released while waiting for the canceled drag");
            mc.options.keyAttack.setDown(false);
            canceledDragReleaseTick = mc.player.tickCount;
            return true;
        });
        test.client("releasing Attack cannot accept the canceled fifteen-cell draft", mc ->
                mc.player.tickCount >= canceledDragReleaseTick + 5 && wallPreview(edge));
        test.server("drag and Escape leave the wall supports, air and stock intact", p -> {
            require(matches(p.level(), AIR_WALL_SUPPORTS, Set.of()), "Canceled drag changed the world");
            return balance(p, STOCK);
        });
        dragEast(edge, wider);
        test.client("release Attack to accept the retried east edge resize", mc -> {
            if (!wallPreview(wider) || !mc.options.keyAttack.isDown()) return false;
            mc.options.keyAttack.setDown(false);
            return true;
        });
        expectWall("the retried drag locks the exact fifteen-cell wall", wider);
        commitAndUndo("rectangle", false, FIRST, last.east(2), AIR_WALL_SUPPORTS, wider);
    }

    private void floorRectangle() {
        test.server("prepare two UP supports and a high viewing platform", p -> {
            var level = PlaytestWorld.level(p);
            level.removeBlock(WALL_FIRST_SUPPORT, false);
            level.setBlockAndUpdate(FLOOR_FIRST_SUPPORT, Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(new BlockPos(7, 166, 6), Blocks.STONE.defaultBlockState());
            PlaytestWorld.teleport(p, level, 7.5, 167, 6.5, 0);
            return balance(p, STOCK);
        });
        test.client("reach the high platform and see the floor supports", mc ->
                Math.abs(mc.player.getY() - 167) < .01 && matches(mc.level, FLOOR_SUPPORTS, Set.of()));
        face("Rectangle first floor corner", FLOOR_FIRST_SUPPORT, Direction.UP);
        pin("rectangle", FIRST, "the support's UP face");
        // Cross the center plane in (10,162,14) and still hit the UP face half a block below.
        aim("Rectangle opposite floor corner", new Vec3(10.25, 162.5, 14.15));
        test.server("server sees the opposite floor support's UP face", p -> faceHit(p, FLOOR_SUPPORT, Direction.UP));
        test.client("client sees the opposite floor support's UP face", mc -> faceHit(mc.player, FLOOR_SUPPORT, Direction.UP));
        var last = FLOOR_SUPPORT.above();
        var floor = cells(FIRST, last);
        lock("rectangle", FIRST, last, floor);
        escapeRectangle("return from locked XZ to choosing its second corner");
        test.client("Escape keeps the first UP pin and restores the live XZ rectangle", mc ->
                preview("rectangle", false, false, FIRST, last, floor));
        escapeRectangle("clear the first floor pin");
        test.client("Escape leaves an unpinned Rectangle", mc -> screen(mc) == null && unpinned("rectangle"));
        test.server("the unbuilt XZ rectangle leaves world and stock intact", p ->
                matches(p.level(), FLOOR_SUPPORTS, Set.of()) && balance(p, STOCK));
    }

    private void ceilingRectangle() {
        var first = new BlockPos(7, 319, 11);
        var last = new BlockPos(9, 319, 13);
        var platform = new BlockPos(7, 319, 6);
        var square = cells(first, last);
        var expanded = cells(first, last.east());
        test.server("prepare UP supports for Rectangle at the Overworld build limit", p -> {
            var level = PlaytestWorld.level(p);
            for (var pos : List.of(platform, first.below(), last.below()))
                level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
            PlaytestWorld.teleport(p, level, 7.5, 320, 6.5, 0);
            return ceilingIntact(p, first, last, platform);
        });
        test.client("stand above the legal top layer and see both supports", mc ->
                Math.abs(mc.player.getY() - 320) < .01 && mc.level.getBlockState(platform).is(Blocks.STONE)
                        && mc.level.getBlockState(first.below()).is(Blocks.STONE)
                        && mc.level.getBlockState(last.below()).is(Blocks.STONE));
        gesture("scroll");
        face("build-limit first corner", first.below(), Direction.UP);
        pin("rectangle", first, "the first build-limit support's UP face");
        // Aim at the backing UP face itself. From this shallow viewpoint the ray crosses y319.5 a cell early.
        face("build-limit opposite corner", last.below(), Direction.UP);
        lock("rectangle", first, last, square);

        aim("center handle above the top legal layer", new Vec3(8.5, 320.005, 12.5));
        test.client("scroll up on the center, which would move the Rectangle to illegal y320", mc -> {
            if (!preview("rectangle", true, false, first, last, square)) return false;
            require(WorkshopTarget.rectangle().hover(mc) == RectangleEditor.Handle.CENTER,
                    "Build-limit test must actually target the center handle");
            refusedScrollTick = mc.player.tickCount;
            return ReachPlaytest.scroll(mc, 1, 0);
        });
        test.client("refused lift preserves the drawn square, both pins and nine-wool quote", mc -> {
            require(preview("rectangle", true, false, first, last, square),
                    "Build-limit refusal withdrew the locked Rectangle or changed its quote");
            return mc.player.tickCount >= refusedScrollTick + 6;
        });
        test.server("the refused lift changed no blocks or stock", p -> ceilingIntact(p, first, last, platform));

        aim("east edge handle for a legal top-layer resize", new Vec3(9.5, 320.005, 12.5));
        test.client("scroll the east edge, then re-aim and scroll west before the first reply", mc -> {
            if (!preview("rectangle", true, false, first, last, square)) return false;
            require(WorkshopTarget.rectangle().hover(mc) == RectangleEditor.Handle.E,
                    "Build-limit recovery must begin on the east handle");
            if (!ReachPlaytest.scroll(mc, 1, 0)) return false;
            lookAt(mc, new Vec3(7.5, 320.005, 12.5));
            return ReachPlaytest.scroll(mc, 1, 0);
        });
        test.client("rapid re-aim leaves exactly one new east column and a twelve-wool quote", mc ->
                preview("rectangle", true, false, first, last.east(), expanded));
        escapeRectangle("undo only the legal east resize");
        test.client("Escape restores the locked top-layer square", mc ->
                preview("rectangle", true, false, first, last, square));
        face("original build-limit opposite corner before unlocking", last.below(), Direction.UP);
        escapeRectangle("unlock without a history step for the refused lift");
        test.client("the second Escape retains the first corner and restores live selection", mc ->
                preview("rectangle", false, false, first, last, square));
        escapeRectangle("clear the build-limit first pin");
        test.client("the third Escape returns to an unpinned Rectangle", mc -> unpinned("rectangle"));
        test.server("check and remove the private build-limit fixture", p -> {
            ceilingIntact(p, first, last, platform);
            for (var pos : List.of(platform, first.below(), last.below())) p.level().removeBlock(pos, false);
            return true;
        });
    }

    private static boolean ceilingIntact(ServerPlayer p, BlockPos first, BlockPos last, BlockPos platform) {
        require(p.level().getBlockState(platform).is(Blocks.STONE), "Build-limit viewing platform changed");
        for (var pos : BlockPos.betweenClosed(first.below(), last.east())) {
            var expected = pos.equals(first.below()) || pos.equals(last.below()) ? Blocks.STONE : Blocks.AIR;
            require(p.level().getBlockState(pos).is(expected), "Build-limit fixture changed at " + pos);
        }
        return balance(p, STOCK);
    }

    private void airFirstRectangle() {
        air("Rectangle first corner looking straight south", 0, 0, AIR_FIRST);
        pin("rectangle", AIR_FIRST, "the eight-block air point");
        var last = AIR_FIRST.offset(2, 2, 0);
        var wall = cells(AIR_FIRST, last);
        aim("the XY plane through the first air corner", Vec3.atCenterOf(last));
        test.client("the first air ray chose the face-on XY plane", mc ->
                ToolTarget.pick(mc.player) == null && preview("rectangle", false, false, AIR_FIRST, last, wall));
        escapeRectangle("clear the first air pin");
        test.client("the air-first Rectangle returns to an unpinned preview", mc -> unpinned("rectangle"));
    }

    private void scrollWall(Set<BlockPos> expected) {
        test.client("scroll once on the current Rectangle handle", mc ->
                wallPreview(expected) && ReachPlaytest.scroll(mc, 1, 0));
    }

    private void clickWall(String name, Set<BlockPos> expected) {
        test.client(name, mc -> wallPreview(expected) && attack(mc.options.keyAttack));
    }

    private void dragEast(Set<BlockPos> locked, Set<BlockPos> resized) {
        wallHandle("east edge for hold-drag-release", 10.5, 163.5);
        test.client("hold Attack on the east edge", mc -> {
            if (!wallPreview(locked)) return false;
            attack(mc.options.keyAttack);
            mc.options.keyAttack.setDown(true);
            return true;
        });
        wallHandle("one column farther east while dragging", 11.5, 163.5);
        test.client("held drag displays the fifteen-cell draft", mc -> mc.options.keyAttack.isDown() && wallPreview(resized));
    }

    private void dragCursor(String frame, String target, double x, double y, RectangleEditor.Handle handle) {
        wallHandle(target, x, y);
        test.client("hover the " + target + " with no active grab", mc -> WorkshopTarget.rectangleGesture().equals("drag")
                && !WorkshopTarget.rectangle().grabbing() && WorkshopTarget.rectangle().hover(mc) == handle);
        test.frame(frame, image -> cursorPixels(image, CURSOR_GOLD, 10) && !cursorPixels(image, CURSOR_MINT, 10));
    }

    private static boolean cursorPixels(NativeImage image, int color, int guiRadius) {
        // Brush Studio uses GUI scale 2.
        int radius = guiRadius * 2;
        int centerX = image.getWidth() / 2;
        int centerY = image.getHeight() / 2;
        int matches = 0;
        for (int y = centerY - radius; y <= centerY + radius; y++) {
            for (int x = centerX - radius; x <= centerX + radius; x++) {
                if ((PlaytestFrame.pixel(image, x, y) & 0xffffff) == (color & 0xffffff) && ++matches >= 2)
                    return true;
            }
        }
        return false;
    }

    private void gesture(String expected) {
        test.client("tap M through Minecraft's keyboard handler", mc -> {
            comparisonKey(mc, InputConstants.PRESS);
            comparisonKey(mc, InputConstants.RELEASE);
            return true;
        });
        test.client("Rectangle adjustment method is now " + expected, mc -> WorkshopTarget.rectangleGesture().equals(expected));
    }

    private void compareHeldKey(Set<BlockPos> wall, BlockPos last) {
        test.client("press and hold M on the locked Rectangle", mc -> {
            if (!preview("rectangle", true, false, FIRST, last, wall)) return false;
            comparisonEventTick = mc.player.tickCount;
            comparisonKey(mc, InputConstants.PRESS);
            return true;
        });
        test.client("one M press selects Click on the same locked wall", mc ->
                WorkshopTarget.rectangleGesture().equals("click") && preview("rectangle", true, false, FIRST, last, wall));
        test.frame("rectangle-m-click", image -> image.getWidth() > 0);
        test.client("keep M held through the initial auto-repeat interval", mc -> {
            requireClickOnWall(wall, last);
            return mc.player.tickCount >= comparisonEventTick + 12;
        });
        for (int repeat = 0; repeat < 2; repeat++) {
            test.client("send M auto-repeat through Minecraft's keyboard handler", mc -> {
                comparisonEventTick = mc.player.tickCount;
                comparisonKey(mc, InputConstants.REPEAT);
                return true;
            });
            test.client("M auto-repeat leaves Click and the locked wall intact", mc -> {
                requireClickOnWall(wall, last);
                return mc.player.tickCount >= comparisonEventTick + 3;
            });
        }
        test.client("release M through Minecraft's keyboard handler", mc -> {
            comparisonEventTick = mc.player.tickCount;
            comparisonKey(mc, InputConstants.RELEASE);
            return true;
        });
        test.client("M release leaves Click and the locked wall intact", mc -> {
            requireClickOnWall(wall, last);
            return mc.player.tickCount >= comparisonEventTick + 3;
        });
        gesture("drag");
        test.client("a fresh M tap selects Drag without changing either locked corner", mc ->
                preview("rectangle", true, false, FIRST, last, wall));
        test.frame("rectangle-m-drag", image -> image.getWidth() > 0);
        gesture("scroll");
    }

    private static void requireClickOnWall(Set<BlockPos> wall, BlockPos last) {
        require(WorkshopTarget.rectangleGesture().equals("click") && preview("rectangle", true, false, FIRST, last, wall),
                "Holding or releasing M changed the selected gesture or the locked wall");
    }

    private static void comparisonKey(Minecraft mc, int action) {
        require(screen(mc) == null, "Rectangle comparison key requires the in-game view");
        PlaytestInput.key(mc, InputConstants.KEY_M, 0, action);
    }

    private void wallHandle(String name, double x, double y) {
        aim("Rectangle " + name, new Vec3(x, y, 11.005));
    }

    private void expectWall(String name, Set<BlockPos> cells) {
        test.client(name, mc -> wallPreview(cells));
    }

    private static boolean wallPreview(Set<BlockPos> cells) {
        return preview("rectangle", true, false, null, null, cells);
    }

    private void escapeRectangle(String name) {
        test.client("Escape to " + name, mc -> {
            tapEscape(mc);
            return true;
        });
    }

    private static void tapEscape(Minecraft mc) {
        PlaytestInput.key(mc, InputConstants.KEY_ESCAPE, 0, InputConstants.PRESS);
        PlaytestInput.key(mc, InputConstants.KEY_ESCAPE, 0, InputConstants.RELEASE);
    }

    private static boolean wallGrid() {
        var lines = WorkshopTarget.lines();
        return lines.stream().anyMatch(line -> Math.abs(line.x1() - 8) < .02 && Math.abs(line.x2() - 8) < .02
                && Math.abs(line.y2() - line.y1()) > .9 && line.z1() >= 10.95 && line.z1() <= 12.05);
    }

    private void firstCorner(String mode) {
        face(mode + " first corner", FIRST_SUPPORT, FIRST_FACE);
        pin(mode, FIRST, "the support's EAST face");
    }

    private void pin(String mode, BlockPos first, String target) {
        test.client(mode + " first Attack on " + target, mc -> unpinned(mode) && attack(mc.options.keyAttack));
        test.client(mode + " has only its first corner " + first + " after Attack is released", mc -> {
            var ghost = WorkshopTarget.preview();
            return !mc.options.keyAttack.isDown() && !WorkshopTarget.adjusting() && WorkshopTarget.previewReady()
                    && ghost != null && ghost.mode().equals(mode) && ghost.vertices().equals(List.of(first));
        });
    }

    private static boolean unpinned(String mode) {
        var ghost = WorkshopTarget.preview();
        return ghost != null && WorkshopTarget.previewReady() && ghost.mode().equals(mode)
                && !WorkshopTarget.adjusting() && ghost.vertices().isEmpty() && !ghost.solidCube();
    }

    private void cubeCorners(Set<BlockPos> hollow) {
        firstCorner("cube");
        // From eyes (7.5,162.62,6.5), this projects (9.5,164.69,13.96) after eight blocks.
        air("Cube second corner", -15, -15, CUBE_LAST);
        lock("cube", FIRST, CUBE_LAST, hollow);
    }

    private void dragCube(Set<BlockPos> originalHollow) {
        var faceFirst = FIRST.north();
        var faceSolid = cells(faceFirst, CUBE_LAST);
        var faceHollow = new HashSet<>(faceSolid);
        faceHollow.removeAll(cells(new BlockPos(8, 163, 11), new BlockPos(8, 163, 12)));
        var originalSolid = cells(FIRST, CUBE_LAST);
        var cornerFirst = FIRST.north();
        var cornerLast = CUBE_LAST.east().above();
        var cornerSolid = cells(cornerFirst, cornerLast);
        var cornerHollow = new HashSet<>(cornerSolid);
        cornerHollow.removeAll(cells(new BlockPos(8, 163, 11), new BlockPos(9, 164, 12)));

        cubeCorners(originalHollow);
        compareCubeGestures(originalHollow, faceFirst, faceHollow, faceSolid);
        captureObliqueCubeArrow(originalHollow);
        aim("center of the Cube's north face", new Vec3(8.5, 163.5, 11));
        test.client("hover the Cube's north face", mc -> cubeHandle(mc, false)
                && preview("cube", true, false, FIRST, CUBE_LAST, originalHollow)
                && northArrow(11, CUBE_ARROW_GOLD));
        test.frame("cube-drag-face", image -> cursorPixels(image, CURSOR_GOLD, 10));
        grabCube(false);
        aim("one cell upward on the north face", new Vec3(8.5, 164.5, 11));
        var shrunkFirst = FIRST.south();
        var shrunk = cells(shrunkFirst, CUBE_LAST);
        test.client("aiming up pushes the held north face inward without moving the south face", mc ->
                mc.options.keyAttack.isDown() && WorkshopTarget.cube().grabbing() && cubeHandle(mc, false)
                        && preview("cube", true, false, shrunkFirst, CUBE_LAST, shrunk)
                        && northArrow(12, CUBE_ARROW_MINT));
        aim("one cell downward from the original north face grab", new Vec3(8.5, 162.5, 11));
        test.client("aiming down pulls the same held face outward and the mint arrow follows it", mc ->
                mc.options.keyAttack.isDown() && WorkshopTarget.cube().grabbing() && cubeHandle(mc, false)
                        && preview("cube", true, false, faceFirst, CUBE_LAST, faceHollow)
                        && northArrow(10, CUBE_ARROW_MINT));
        test.frame("cube-depth-arrow-held", image -> image.getWidth() > 0);
        releaseCube(false, faceFirst, CUBE_LAST, faceHollow);
        test.client("released face resize adds a north layer to the Hollow Cube", mc ->
                !WorkshopTarget.cube().grabbing() && preview("cube", true, false, faceFirst, CUBE_LAST, faceHollow));

        aim("the border between the Cube's north and east faces, away from a corner", new Vec3(9.95, 163.5, 10));
        test.client("a border hover still selects the north face and its outward arrow", mc -> cubeHandle(mc, false)
                && !WorkshopTarget.cube().grabbing() && northArrow(10, CUBE_ARROW_GOLD));
        test.client("Escape returns the released face resize to the original Cube", mc -> {
            tapEscape(mc);
            return true;
        });
        test.client("the original 26-cell Hollow Cube stays locked", mc ->
                preview("cube", true, false, FIRST, CUBE_LAST, originalHollow));

        aimCubeCorner("the Cube's upper north-east corner");
        test.client("hover the corner joining NORTH, EAST and UP", mc -> cubeHandle(mc, true)
                && !WorkshopTarget.cube().grabbing());
        test.frame("cube-drag-corner", image -> cursorPixels(image, CURSOR_GOLD, 10));
        resizeCubeCorner();
        test.client("held corner resize grows all three sides and quotes 56 Hollow cells", mc ->
                WorkshopTarget.cube().grabbing() && preview("cube", true, false, cornerFirst, cornerLast, cornerHollow));
        test.frame("cube-drag-held", image -> cursorPixels(image, CURSOR_MINT, 10));
        aimCubeCorner("the original off-corner grab point with Attack still held");
        test.client("returning along the diagonal shrinks all three sides to their original bounds", mc ->
                mc.options.keyAttack.isDown() && WorkshopTarget.cube().grabbing()
                        && preview("cube", true, false, FIRST, CUBE_LAST, originalHollow));
        aimCubeCornerOutward();
        test.client("Shift-scroll the resized Cube to Solid while the corner is still held", mc ->
                mc.options.keyAttack.isDown() && WorkshopTarget.cube().grabbing()
                        && preview("cube", true, false, cornerFirst, cornerLast, cornerHollow)
                        && shiftScroll(mc));
        test.client("Escape cancels a visible 64-cell Solid draft with Attack still held", mc -> {
            if (!mc.options.keyAttack.isDown() || !WorkshopTarget.cube().grabbing()
                    || !preview("cube", true, true, cornerFirst, cornerLast, cornerSolid)) return false;
            tapEscape(mc);
            require(mc.options.keyAttack.isDown(), "Escape released Attack before the canceled Cube drag could be checked");
            return true;
        });
        test.client("the canceled Cube returns to 27 Solid cells before releasing Attack", mc -> {
            if (WorkshopTarget.cube().grabbing() || !preview("cube", true, true, FIRST, CUBE_LAST, originalSolid))
                return false;
            require(mc.options.keyAttack.isDown(), "Attack released while waiting for the canceled Cube resize");
            mc.options.keyAttack.setDown(false);
            cubeReleaseTick = mc.player.tickCount;
            return true;
        });
        test.client("the delayed release and stock refresh preserve the restored Solid Cube", mc -> {
            require(!WorkshopTarget.cube().grabbing() && preview("cube", true, true, FIRST, CUBE_LAST, originalSolid)
                            && WorkshopTarget.preview().stock().getOrDefault(RED, 0) == STOCK,
                    "Releasing the canceled Cube drag changed its Solid draft or stock quote");
            return mc.player.tickCount >= cubeReleaseTick + 12;
        });
        test.server("Cube drag, fill and Escape leave the world and wool intact", p ->
                matches(p.level(), CUBE_SUPPORTS, Set.of()) && balance(p, STOCK));
        test.server("add one wool to a spare slot to force a distinct stock refresh", p -> {
            p.getInventory().setItem(10, new ItemStack(PlaytestWorld.RED_WOOL));
            p.inventoryMenu.broadcastChanges();
            return balance(p, STOCK + 1);
        });
        test.client("fresh stock changes to 65 while the exact Solid quote stays at 27", mc ->
                preview("cube", true, true, FIRST, CUBE_LAST, originalSolid)
                        && WorkshopTarget.preview().stock().getOrDefault(RED, 0) == STOCK + 1);
        test.server("remove the spare test wool before retrying the drag", p -> {
            p.getInventory().setItem(10, ItemStack.EMPTY);
            p.inventoryMenu.broadcastChanges();
            return balance(p, STOCK);
        });
        test.client("the stock quote returns to 64 without changing the Solid draft", mc ->
                preview("cube", true, true, FIRST, CUBE_LAST, originalSolid)
                        && WorkshopTarget.preview().stock().getOrDefault(RED, 0) == STOCK);

        aimCubeCorner("the restored upper north-east corner for the retry");
        resizeCubeCorner();
        releaseCube(true, cornerFirst, cornerLast, cornerSolid);
        test.client("the retried corner resize locks all 64 Solid cells", mc ->
                !WorkshopTarget.cube().grabbing() && preview("cube", true, true, cornerFirst, cornerLast, cornerSolid));
        test.client("Escape backs out the completed corner resize", mc -> {
            tapEscape(mc);
            return true;
        });
        test.client("a completed resize unwinds without losing Solid", mc ->
                !WorkshopTarget.cube().grabbing() && preview("cube", true, true, FIRST, CUBE_LAST, originalSolid));
        aimCubeCorner("the restored upper north-east corner before building");
        resizeCubeCorner();
        releaseCube(true, cornerFirst, cornerLast, cornerSolid);
        test.client("the final Solid resize is locked and ready for Use", mc ->
                !WorkshopTarget.cube().grabbing() && preview("cube", true, true, cornerFirst, cornerLast, cornerSolid));
        commitAndUndo("cube", true, cornerFirst, cornerLast, CUBE_SUPPORTS, cornerSolid);
        reEquipCubeRefund();
    }

    private static boolean isFullWoolRefund(ItemStack stack) {
        // The scenario is assembled before item components bind on modern clients.
        return ItemStack.matches(stack, new ItemStack(PlaytestWorld.RED_WOOL, STOCK));
    }

    private void reEquipCubeRefund() {
        // The full-stack payment empties offhand, so Undo fills the first empty inventory slot.
        int refundSlot = 1;
        test.client("Undo places the full Cube refund in slot one and leaves offhand empty", mc ->
                mc.player.getOffhandItem().isEmpty()
                        && isFullWoolRefund(mc.player.getInventory().getItem(refundSlot)));
        test.server("move the exact refunded stack from slot one to offhand", p -> {
            var inventory = p.getInventory();
            var refund = inventory.getItem(refundSlot);
            require(p.getOffhandItem().isEmpty() && isFullWoolRefund(refund),
                    "Expected the complete Cube refund in slot one before re-equipping it");
            balance(p, STOCK);
            inventory.setItem(refundSlot, ItemStack.EMPTY);
            p.setItemInHand(InteractionHand.OFF_HAND, refund);
            inventory.setChanged();
            p.inventoryMenu.broadcastChanges();
            return balance(p, STOCK);
        });
        test.client("the refunded wool reaches the offhand before the next Cube", mc ->
                isFullWoolRefund(mc.player.getOffhandItem())
                        && mc.player.getInventory().getItem(refundSlot).isEmpty());
    }

    private void captureObliqueCubeArrow(Set<BlockPos> originalHollow) {
        var platform = new BlockPos(3, 160, 9);
        test.server("move to a side platform for an oblique view of the locked Cube", p -> {
            var level = PlaytestWorld.level(p);
            level.setBlockAndUpdate(platform, Blocks.STONE.defaultBlockState());
            return PlaytestWorld.teleport(p, level, 3.5, 161, 9.5, 0);
        });
        test.client("reach the oblique viewpoint with the Cube still locked", mc ->
                mc.player.position().distanceTo(new Vec3(3.5, 161, 9.5)) < .01
                        && preview("cube", true, false, FIRST, CUBE_LAST, originalHollow));
        aim("the north face from the side platform", new Vec3(8.5, 163.5, 11));
        test.client("the gold arrow extends straight out of the north face", mc -> cubeHandle(mc, false)
                && preview("cube", true, false, FIRST, CUBE_LAST, originalHollow)
                && northArrow(11, CUBE_ARROW_GOLD));
        test.frame("cube-depth-arrow-oblique", image -> image.getWidth() > 0);
        test.server("restore the original viewpoint and remove the side platform", p -> {
            var level = PlaytestWorld.level(p);
            if (!PlaytestWorld.teleport(p, level, 7.5, 161, 6.5, 0)) return false;
            level.removeBlock(platform, false);
            return true;
        });
        test.client("restore the original pose without changing the locked Cube", mc ->
                mc.player.position().distanceTo(new Vec3(7.5, 161, 6.5)) < .01
                        && preview("cube", true, false, FIRST, CUBE_LAST, originalHollow));
    }

    private static boolean northArrow(int boundary, int color) {
        var base = new Vec3(8.5, 163.5, boundary - .016);
        var tip = new Vec3(8.5, 163.5, boundary - 1);
        var arrow = WorkshopTarget.lines().stream().filter(line -> line.color() == color).toList();
        boolean shaft = arrow.stream().anyMatch(line ->
                near(line.x1(), line.y1(), line.z1(), base) && near(line.x2(), line.y2(), line.z2(), tip)
                        || near(line.x1(), line.y1(), line.z1(), tip) && near(line.x2(), line.y2(), line.z2(), base));
        long head = arrow.stream().filter(line ->
                near(line.x1(), line.y1(), line.z1(), tip) && behindTip(line.x2(), line.y2(), line.z2(), tip)
                        || near(line.x2(), line.y2(), line.z2(), tip) && behindTip(line.x1(), line.y1(), line.z1(), tip))
                .count();
        return shaft && head >= 2;
    }

    private static boolean near(double x, double y, double z, Vec3 point) {
        return Math.abs(x - point.x) < 1e-4 && Math.abs(y - point.y) < 1e-4 && Math.abs(z - point.z) < 1e-4;
    }

    private static boolean behindTip(double x, double y, double z, Vec3 tip) {
        return z > tip.z + 1e-4 && (Math.abs(x - tip.x) > 1e-4 || Math.abs(y - tip.y) > 1e-4);
    }

    private void compareCubeGestures(Set<BlockPos> originalHollow, BlockPos faceFirst,
                                     Set<BlockPos> faceHollow, Set<BlockPos> faceSolid) {
        var originalSolid = cells(FIRST, CUBE_LAST);
        test.client("Cube defaults to Drag independently of Rectangle's Scroll setting", mc ->
                WorkshopTarget.cube().gesture().equals("drag") && WorkshopTarget.rectangleGesture().equals("scroll")
                        && preview("cube", true, false, FIRST, CUBE_LAST, originalHollow));
        aim("center of the Cube's north face in Drag", new Vec3(8.5, 163.5, 11));
        test.client("plain scroll grows the hovered north face even in Drag", mc ->
                cubeHandle(mc, false) && preview("cube", true, false, FIRST, CUBE_LAST, originalHollow)
                        && ReachPlaytest.scroll(mc, 1, 0));
        test.client("the Drag wheel nudge adds just the north layer, then Escape", mc -> {
            if (!preview("cube", true, false, faceFirst, CUBE_LAST, faceHollow)) return false;
            tapEscape(mc);
            return true;
        });
        test.client("the Drag wheel nudge is reversible", mc ->
                preview("cube", true, false, FIRST, CUBE_LAST, originalHollow));
        cubeGesture("scroll");
        aim("center of the Cube's north face in Scroll", new Vec3(8.5, 163.5, 11));
        test.client("plain scroll grows the Cube's north face without changing Hollow", mc ->
                cubeHandle(mc, false) && preview("cube", true, false, FIRST, CUBE_LAST, originalHollow)
                        && ReachPlaytest.scroll(mc, 1, 0));
        test.client("Shift-scroll changes the 34-cell shell to Solid at the same bounds", mc ->
                preview("cube", true, false, faceFirst, CUBE_LAST, faceHollow) && shiftScroll(mc));
        test.client("Shift-scroll fills all 36 cells without resizing the Cube", mc ->
                preview("cube", true, true, faceFirst, CUBE_LAST, faceSolid));
        test.client("Escape backs out the Scroll resize while retaining Solid", mc -> {
            tapEscape(mc);
            return true;
        });
        test.client("the original Solid Cube is still locked", mc -> preview("cube", true, true, FIRST, CUBE_LAST, originalSolid));

        cubeGesture("click");
        aim("center of the Cube's north face in Click", new Vec3(8.5, 163.5, 11));
        test.client("one Attack grabs the Cube face in Click mode", mc ->
                cubeHandle(mc, false) && preview("cube", true, true, FIRST, CUBE_LAST, originalSolid)
                        && attack(mc.options.keyAttack));
        test.client("Click keeps its grab after Attack is released", mc ->
                !mc.options.keyAttack.isDown() && WorkshopTarget.cube().grabbing());
        aim("one cell downward for the Cube Click resize", new Vec3(8.5, 162.5, 11));
        test.client("a second Attack accepts the 36-cell Solid Cube", mc ->
                WorkshopTarget.cube().grabbing() && preview("cube", true, true, faceFirst, CUBE_LAST, faceSolid)
                        && attack(mc.options.keyAttack));
        test.client("Shift-scroll in Click restores Hollow without changing the resized bounds", mc ->
                !WorkshopTarget.cube().grabbing() && preview("cube", true, true, faceFirst, CUBE_LAST, faceSolid)
                        && shiftScroll(mc));
        test.client("the Click resize remains 34-cell Hollow until Escape", mc -> {
            if (!preview("cube", true, false, faceFirst, CUBE_LAST, faceHollow)) return false;
            tapEscape(mc);
            return true;
        });
        test.client("Escape restores the original locked Hollow Cube", mc ->
                preview("cube", true, false, FIRST, CUBE_LAST, originalHollow));
        aim("center of the restored Cube north face in Click", new Vec3(8.5, 163.5, 11));
        test.client("plain scroll nudges the hovered face even in Click", mc ->
                cubeHandle(mc, false) && !WorkshopTarget.cube().grabbing()
                        && preview("cube", true, false, FIRST, CUBE_LAST, originalHollow)
                        && ReachPlaytest.scroll(mc, 1, 0));
        test.client("the Click wheel nudge adds just the north layer, then Escape", mc -> {
            if (!preview("cube", true, false, faceFirst, CUBE_LAST, faceHollow)) return false;
            tapEscape(mc);
            return true;
        });
        test.client("the Click wheel nudge is reversible", mc ->
                preview("cube", true, false, FIRST, CUBE_LAST, originalHollow));
        cubeGesture("drag");
        test.client("comparison leaves Cube in Drag and Rectangle in Scroll", mc ->
                WorkshopTarget.rectangleGesture().equals("scroll")
                        && preview("cube", true, false, FIRST, CUBE_LAST, originalHollow));
    }

    private void cubeGesture(String expected) {
        test.client("tap M through Minecraft's keyboard handler on the locked Cube", mc -> {
            comparisonKey(mc, InputConstants.PRESS);
            comparisonKey(mc, InputConstants.RELEASE);
            return true;
        });
        test.client("the same locked Cube now uses " + expected, mc ->
                WorkshopTarget.adjusting() && WorkshopTarget.cube().gesture().equals(expected));
    }

    private static boolean cubeHandle(Minecraft mc, boolean corner) {
        var handle = WorkshopTarget.cube().hover(mc);
        return handle != null && handle.face() == Direction.NORTH && handle.corner() == corner
                && (!corner || handle.u() == Direction.EAST && handle.v() == Direction.UP);
    }

    private void grabCube(boolean corner) {
        test.client("hold Attack on the hovered Cube handle", mc -> {
            if (!WorkshopTarget.previewReady() || !cubeHandle(mc, corner)) return false;
            attack(mc.options.keyAttack);
            mc.options.keyAttack.setDown(true);
            return true;
        });
        test.client("Cube recognizes the held Attack before the camera moves", mc ->
                mc.options.keyAttack.isDown() && WorkshopTarget.cube().grabbing());
    }

    private void aimCubeCorner(String name) {
        aim(name, new Vec3(9.82, 164.82, 11));
    }

    private void resizeCubeCorner() {
        grabCube(true);
        aimCubeCornerOutward();
    }

    private void aimCubeCornerOutward() {
        aim("one block along the Cube's upper north-east diagonal", new Vec3(10.82, 165.82, 10));
    }

    private void releaseCube(boolean solid, BlockPos first, BlockPos last, Set<BlockPos> expected) {
        test.client("release Attack to finish the Cube resize", mc -> {
            if (!mc.options.keyAttack.isDown() || !WorkshopTarget.cube().grabbing()
                    || !preview("cube", true, solid, first, last, expected)) return false;
            mc.options.keyAttack.setDown(false);
            return true;
        });
    }

    private void cancelAndRestartCube(Set<BlockPos> hollow, Set<BlockPos> solid) {
        air("Cube air-first corner", -15, -15, CUBE_LAST);
        pin("cube", CUBE_LAST, "the unsupported air point");
        face("Cube second corner after starting in air", FIRST_SUPPORT, FIRST_FACE);
        lock("cube", CUBE_LAST, FIRST, hollow);
        test.client("Shift-scroll the air-to-face Cube from Hollow to Solid", mc ->
                preview("cube", true, false, CUBE_LAST, FIRST, hollow) && shiftScroll(mc));
        test.client("Escape unlocks the exact 27-cell air-to-face Cube", mc -> {
            if (!preview("cube", true, true, CUBE_LAST, FIRST, solid)) return false;
            tapEscape(mc);
            return true;
        });
        test.client("the unlocked Cube is live Hollow with the air pin intact", mc ->
                preview("cube", false, false, CUBE_LAST, FIRST, hollow));
        test.client("Escape clears the remaining air pin", mc -> {
            tapEscape(mc);
            return true;
        });
        test.client("Cube returns to an unpinned Hollow preview before the player re-aims", mc ->
                screen(mc) == null && unpinned("cube"));
        test.server("Escape leaves the air-to-face volume empty and spends no wool", p -> {
            require(matches(p.level(), CUBE_SUPPORTS, Set.of()), "Escape built or changed the Cube fixture");
            return balance(p, STOCK);
        });

        // The new air ray at (-35°, -15°) ends at (11.93,164.69,12.83), east of the stone support.
        air("fresh Cube first air corner", 0, 0, AIR_FIRST);
        pin("cube", AIR_FIRST, "a new unsupported air point after Escape");
        air("fresh Cube second air corner", -35, -15, AIR_LAST);
        var freshHollow = cells(AIR_FIRST, AIR_LAST);
        freshHollow.removeAll(cells(new BlockPos(8, 163, 13), new BlockPos(10, 163, 13)));
        lock("cube", AIR_FIRST, AIR_LAST, freshHollow);
        commitAndUndo("cube", false, AIR_FIRST, AIR_LAST, CUBE_SUPPORTS, freshHollow);
    }

    private static boolean shiftScroll(Minecraft mc) {
        require(!mc.options.keyShift.isDown(), "Expected a fresh Shift press");
        mc.options.keyShift.setDown(true);
        try {
            return ReachPlaytest.scroll(mc, 1, 0);
        } finally {
            mc.options.keyShift.setDown(false);
        }
    }

    private void dragExtrude() {
        var sourceOnly = Set.of(EXTRUDE_SOURCE);
        test.server("place an isolated red wool source for a direct Extrude drag", p ->
                p.level().setBlockAndUpdate(EXTRUDE_SOURCE, PlaytestWorld.RED_WOOL.defaultBlockState()));
        mode("extrude");
        face("the Extrude source", EXTRUDE_SOURCE, Direction.NORTH);
        test.client("left-click the live Extrude surface to select it", mc -> {
            var ghost = WorkshopTarget.preview();
            return WorkshopTarget.previewReady() && ghost != null && ghost.mode().equals("extrude")
                    && ghost.selected().isEmpty() && ghost.candidate().equals(List.of(EXTRUDE_SOURCE))
                    && attack(mc.options.keyAttack);
        });
        test.client("a plain left-click selects the north face with distance zero", mc -> {
            if (!extrudeSelection() || WorkshopTarget.preview().height() != 0) return false;
            initialExtrudeStop = WorkshopTarget.preview().stop();
            return true;
        });
        pullExtrude(sourceOnly, false);
        test.client("Escape reverts the released Extrude distance on its original selection", mc -> {
            tapEscape(mc);
            return true;
        });
        test.client("the same Extrude source stays selected at distance zero", mc ->
                screen(mc) == null && extrudeSelection() && WorkshopTarget.preview().height() == 0
                        && WorkshopTarget.preview().stop() == initialExtrudeStop);
        test.server("Escape leaves the Extrude source, nearby cells and stock intact", p ->
                extrudeUnedited(p, sourceOnly));

        pullExtrude(sourceOnly, true);
        test.client("right-click once to commit the exact released Extrude draft", mc -> {
            if (!extrudeDraft(extrudeDistance)) return false;
            require(matches(mc.level, CUBE_SUPPORTS, sourceOnly), "Extrude edited before the right-click");
            KeyMapping.click(mc.options.keyUse.getDefaultKey());
            return true;
        });
        test.server("right-click builds only the planned Extrude layer cells and pays for each", p -> {
            if (!p.level().getBlockState(EXTRUDE_SOURCE.north()).is(PlaytestWorld.RED_WOOL)) return false;
            require(matches(p.level(), CUBE_SUPPORTS, cells(EXTRUDE_SOURCE, EXTRUDE_SOURCE.north(extrudeDistance))),
                    "Extrude did not apply the exact forward cells");
            return balance(p, STOCK - extrudeDistance);
        });
        test.client("the Extrude commit reaches the client, then Undo", mc -> {
            if (!matches(mc.level, CUBE_SUPPORTS, cells(EXTRUDE_SOURCE, EXTRUDE_SOURCE.north(extrudeDistance))))
                return false;
            MalletWheelInput.send(mc, "mallet undo");
            return true;
        });
        test.feedback("undo · OK");
        test.server("one Undo restores the entire Extrude draft and its stock", p -> extrudeUnedited(p, sourceOnly));
        test.server("restore the empty test scene after Extrude drag", p ->
                p.level().removeBlock(EXTRUDE_SOURCE, false));
        test.server("Mallet Extrude drag complete", p ->
                matches(p.level(), CUBE_SUPPORTS, Set.of()) && balance(p, STOCK));
    }

    private void pullExtrude(Set<BlockPos> sourceOnly, boolean retry) {
        aim("the selected north Extrude face", EXTRUDE_GRAB);
        test.client("press and hold Attack on the highlighted source face", mc -> {
            if (!extrudeSelection() || !faceHit(mc.player, EXTRUDE_SOURCE, Direction.NORTH)) return false;
            attack(mc.options.keyAttack);
            mc.options.keyAttack.setDown(true);
            return true;
        });
        test.client("the held Extrude press leaves the distance at zero before any aim movement", mc ->
                mc.options.keyAttack.isDown() && extrudeSelection() && WorkshopTarget.preview().height() == 0);
        aim("down from the grabbed north face to pull it toward the player", EXTRUDE_PULL);
        test.client("holding Attack while aiming down creates a positive manual Extrude distance", mc -> {
            if (!mc.options.keyAttack.isDown() || !extrudeSelection()) return false;
            int distance = WorkshopTarget.preview().height();
            if (distance < 1 || distance > 4 || !extrudeDraft(distance)) return false;
            if (retry) require(distance == extrudeDistance, "Same drag after Escape produced a different distance");
            else extrudeDistance = distance;
            return true;
        });
        test.server("the held Extrude preview has changed no blocks and spent no wool", p -> extrudeUnedited(p, sourceOnly));
        test.client("release Attack without moving aim or using the Mallet", mc -> {
            if (!mc.options.keyAttack.isDown() || !extrudeDraft(extrudeDistance)) return false;
            require(matches(mc.level, CUBE_SUPPORTS, sourceOnly), "Extrude edited while Attack was held");
            mc.options.keyAttack.setDown(false);
            extrudeReleaseTick = mc.player.tickCount;
            return true;
        });
        test.client("Attack release keeps the selected face and manual preview without updating blocks", mc -> {
            require(matches(mc.level, CUBE_SUPPORTS, sourceOnly), "Extrude applied cells on Attack release");
            return !mc.options.keyAttack.isDown() && extrudeDraft(extrudeDistance);
        });
        test.server("the server still has the source alone after Attack release", p -> {
            extrudeReleasedServerTick = p.level().getGameTime();
            return extrudeUnedited(p, sourceOnly);
        });
        test.client("the released Extrude preview remains visible across client ticks without Use", mc ->
                mc.player.tickCount >= extrudeReleaseTick + 6 && extrudeDraft(extrudeDistance));
        test.server("Attack release leaves Extrude cells and stock unchanged across server ticks", p ->
                extrudeUnedited(p, sourceOnly) && p.level().getGameTime() >= extrudeReleasedServerTick + 3);
    }

    private static boolean extrudeSelection() {
        var ghost = WorkshopTarget.preview();
        return WorkshopTarget.previewReady() && ghost != null && ghost.mode().equals("extrude")
                && ghost.selected().equals(List.of(EXTRUDE_SOURCE)) && WorkshopTarget.extrusion() != null;
    }

    private static boolean extrudeDraft(int distance) {
        if (!extrudeSelection()) return false;
        var ghost = WorkshopTarget.preview();
        if (ghost.stop() != ExtrudeStop.MANUAL || ghost.height() != distance) return false;
        var expected = new HashMap<Point, String>();
        for (int i = 1; i <= distance; i++) expected.put(point(EXTRUDE_SOURCE.north(i)), RED);
        require(ghost.placements().equals(expected) && ghost.costs().equals(Map.of(RED, distance))
                        && ghost.blocked().isEmpty() && ghost.removed().isEmpty() && ghost.message().isBlank(),
                "Wrong forward Extrude preview: " + ghost);
        return true;
    }

    private static boolean extrudeUnedited(ServerPlayer player, Set<BlockPos> sourceOnly) {
        require(matches(player.level(), CUBE_SUPPORTS, sourceOnly), "Extrude changed the world before Use");
        return balance(player, STOCK);
    }

    private void lock(String mode, BlockPos first, BlockPos last, Set<BlockPos> expected) {
        test.client(mode + " second Attack on the exact live preview of " + expected.size() + " cells", mc ->
                preview(mode, false, false, first, last, expected) && attack(mc.options.keyAttack));
        test.client(mode + " locks the same " + expected.size() + " cells after the second Attack", mc ->
                !mc.options.keyAttack.isDown() && preview(mode, true, false, first, last, expected));
    }

    private static boolean attack(KeyMapping key) {
        require(!key.isDown(), "Attack must be released between corner clicks");
        KeyMapping.click(key.getDefaultKey());
        return true;
    }

    private void commitAndUndo(String mode, boolean solid, BlockPos first, BlockPos last,
                               Set<BlockPos> supports, Set<BlockPos> expected) {
        int count = expected.size();
        test.server(mode + " locked " + count + " cells without spending or building", p -> {
            require(matches(p.level(), supports, Set.of()), "World changed before Use in " + mode);
            return balance(p, STOCK);
        });
        // This ray remains in range and affordable and would change the shape if used as corner two.
        air(mode + " displaced aim", -30, -15, AWAY);
        test.client(mode + " keeps its locked " + count + " cells after aiming elsewhere, then Use", mc -> {
            if (!airHit(mc.player, AWAY) || !preview(mode, true, solid, first, last, expected)) return false;
            KeyMapping.click(mc.options.keyUse.getDefaultKey());
            return true;
        });
        test.server(mode + " builds exactly " + count + " cells and debits that much wool", p -> {
            if (!p.level().getBlockState(first).is(PlaytestWorld.RED_WOOL)) return false;
            require(matches(p.level(), supports, expected), "Wrong cells after placing " + mode + " with " + count + " blocks");
            return balance(p, STOCK - count);
        });
        test.client(mode + " releases both corners after the build, then Undo", mc -> {
            if (WorkshopTarget.adjusting() || !matches(mc.level, supports, expected)) return false;
            MalletWheelInput.send(mc, "mallet undo");
            return true;
        });
        test.feedback("undo · OK");
        test.server(mode + " Undo restores every cell and all 64 wool", p -> {
            require(matches(p.level(), supports, Set.of()), "Undo left blocks or changed supports for " + mode);
            return balance(p, STOCK);
        });
        test.client("wait for " + mode + " Undo to reach the client", mc -> matches(mc.level, supports, Set.of()));
    }

    private void face(String name, BlockPos support, Direction face) {
        // Aim through the center of the desired face, just inside the block.
        aim(name + " support " + face,
                Vec3.atCenterOf(support).add(face.getStepX() * .49, face.getStepY() * .49, face.getStepZ() * .49));
        test.server("server sees " + name + " face " + face, p -> faceHit(p, support, face));
        test.client("client sees " + name + " face " + face, mc -> faceHit(mc.player, support, face));
    }

    private void aim(String name, Vec3 target) {
        test.client("aim at " + name, mc -> {
            lookAt(mc, target);
            return true;
        });
    }

    private static void lookAt(Minecraft mc, Vec3 target) {
        var ray = target.subtract(mc.player.getEyePosition());
        mc.player.setYRot((float) Math.toDegrees(Math.atan2(-ray.x, ray.z)));
        mc.player.setXRot((float) Math.toDegrees(Math.atan2(-ray.y, Math.hypot(ray.x, ray.z))));
    }

    private void air(String name, float yaw, float pitch, BlockPos expected) {
        test.client("aim at " + name + " in air", mc -> {
            mc.player.setYRot(yaw);
            mc.player.setXRot(pitch);
            return true;
        });
        test.server("server sees " + name + " at the eight-block projection", p -> airHit(p, expected));
        test.client("client sees " + name + " at the eight-block projection", mc -> airHit(mc.player, expected));
    }

    private static boolean faceHit(Player p, BlockPos support, Direction face) {
        var hit = ToolTarget.pick(p);
        return hit != null && hit.getBlockPos().equals(support) && hit.getDirection() == face;
    }

    private static boolean airHit(Player p, BlockPos expected) {
        var hit = ToolTarget.air(p);
        return ToolTarget.pick(p) == null && hit != null && hit.getBlockPos().equals(expected);
    }

    private static boolean preview(String mode, boolean locked, boolean solid, BlockPos first, BlockPos last,
                                   Set<BlockPos> expected) {
        var ghost = WorkshopTarget.preview();
        if (ghost == null || !WorkshopTarget.previewReady() || !ghost.mode().equals(mode)
                || WorkshopTarget.adjusting() != locked
                || first != null && !ghost.vertices().equals(List.of(first))
                || last != null && !ghost.extension().equals(List.of(first, last)) || ghost.solidCube() != solid
                || !ghost.placements().keySet().equals(Set.copyOf(expected.stream().map(ShapePlacementPlaytest::point).toList())))
            return false;
        require(!ghost.creative() && ghost.message().isBlank() && ghost.blocked().isEmpty()
                        && ghost.costs().equals(Map.of(RED, expected.size()))
                        && ghost.placements().values().stream().allMatch(RED::equals),
                "Wrong Survival quote for " + mode + ": " + ghost);
        int quads = 0;
        for (var cell : expected) {
            for (var direction : Direction.values()) {
                if (!expected.contains(cell.relative(direction))) quads++;
            }
        }
        var faces = WorkshopTarget.faces();
        require(faces.size() == quads && faces.stream().allMatch(face -> expected.contains(face.pos())),
                "Expected " + quads + " exposed wool quads for " + mode + ", found " + faces.size());
        return true;
    }

    private static Point point(BlockPos p) { return new Point(p.getX(), p.getY(), p.getZ()); }

    private static Set<BlockPos> cells(BlockPos a, BlockPos b) {
        var result = new HashSet<BlockPos>();
        for (var p : BlockPos.betweenClosed(a, b)) result.add(p.immutable());
        return result;
    }

    private static boolean matches(Level level, Set<BlockPos> supports, Set<BlockPos> placed) {
        // Include both original supports, the inside of Hollow, the full alternative aim and a margin.
        for (var p : BlockPos.betweenClosed(5, 161, 8, 12, 166, 15)) {
            var expected = supports.contains(p) ? Blocks.STONE : placed.contains(p) ? PlaytestWorld.RED_WOOL : Blocks.AIR;
            if (!level.getBlockState(p).is(expected)) return false;
        }
        return true;
    }

    private static boolean balance(ServerPlayer p, int expected) {
        require(!p.isCreative() && !p.isSpectator() && !p.getAbilities().instabuild, "Expected Survival");
        int stock = p.getInventory().countItem(PlaytestWorld.RED_WOOL.asItem());
        require(stock == expected, "Expected " + expected + " wool, found " + stock);
        require(p.level().getEntitiesOfClass(ItemEntity.class, new AABB(FIRST).inflate(12),
                        item -> item.getItem().is(PlaytestWorld.RED_WOOL.asItem())).isEmpty(),
                "Mallet dropped red wool");
        return true;
    }
}
