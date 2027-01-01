package net.j40climb.mallet.client;

import static net.j40climb.mallet.client.BrushPlaytest.require;
import static net.j40climb.mallet.client.MalletWheelInput.screen;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.j40climb.mallet.ToolTarget;
import net.j40climb.mallet.edit.Plan.Point;
import net.minecraft.client.KeyMapping;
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
    private static final BlockPos WALL_SUPPORT = new BlockPos(9, 164, 12);
    private static final BlockPos FLOOR_SUPPORT = new BlockPos(10, 161, 14);
    private static final BlockPos CUBE_LAST = new BlockPos(9, 164, 13);
    private static final BlockPos AIR_FIRST = new BlockPos(7, 162, 14);
    private static final BlockPos AIR_LAST = new BlockPos(11, 164, 12);
    private static final BlockPos AWAY = new BlockPos(11, 164, 13);
    private static final BlockPos HOLLOW_CENTER = FIRST.offset(1, 1, 1);
    private static final Direction FIRST_FACE = Direction.EAST;
    private static final int STOCK = 64;
    private static final String RED = "minecraft:red_wool";
    private static final Identifier MALLET = Identifier.parse("block_and_brush:mallet");
    private static final Set<BlockPos> RECTANGLE_SUPPORTS = Set.of(FIRST_SUPPORT, WALL_SUPPORT, FLOOR_SUPPORT);
    private static final Set<BlockPos> AIR_RECTANGLE_SUPPORTS = Set.of(FIRST_SUPPORT, FLOOR_SUPPORT);
    private static final Set<BlockPos> CUBE_SUPPORTS = Set.of(FIRST_SUPPORT);
    private final BrushPlaytest test;

    ShapePlacementPlaytest(BrushPlaytest test) { this.test = test; }

    void steps() {
        test.select(0);
        test.server("prepare floating supports and stock 64 wool in Survival", p -> {
            var level = PlaytestWorld.level(p);
            level.setBlockAndUpdate(new BlockPos(7, 160, 6), Blocks.STONE.defaultBlockState());
            for (var pos : RECTANGLE_SUPPORTS) level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
            PlaytestWorld.teleport(p, level, 7.5, 161, 6.5, 0);
            p.getInventory().clearContent();
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(BuiltInRegistries.ITEM.getOptional(MALLET).orElseThrow()));
            p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(PlaytestWorld.RED_WOOL, STOCK));
            p.inventoryMenu.broadcastChanges();
            return balance(p, STOCK);
        });
        test.client("arrive with the Mallet and 64 wool", mc -> screen(mc) == null
                && Math.abs(mc.player.getY() - 161) < .01 && mc.player.getOffhandItem().getCount() == STOCK
                && matches(mc.level, RECTANGLE_SUPPORTS, Set.of()));
        mode("rectangle");

        var wall = cells(FIRST, WALL_SUPPORT.north());
        var floor = cells(FIRST, FLOOR_SUPPORT.above());
        firstCorner("rectangle");
        face("rectangle wall", WALL_SUPPORT, Direction.NORTH);
        test.client("Rectangle live wall plane has all nine XY cells", mc ->
                preview("rectangle", false, false, FIRST, WALL_SUPPORT.north(), wall));
        face("rectangle floor", FLOOR_SUPPORT, Direction.UP);
        test.client("Rectangle switches live to sixteen XZ cells through the first corner", mc ->
                preview("rectangle", false, false, FIRST, FLOOR_SUPPORT.above(), floor));
        lock("rectangle", FIRST, FLOOR_SUPPORT.above(), floor);
        commitAndUndo("rectangle", false, FIRST, FLOOR_SUPPORT.above(), RECTANGLE_SUPPORTS, floor);

        test.server("remove the wall support to open the same wall-plane ray in air", p ->
                p.level().removeBlock(WALL_SUPPORT, false));
        test.client("wait for the wall support to disappear before pinning again", mc ->
                matches(mc.level, AIR_RECTANGLE_SUPPORTS, Set.of()));
        firstCorner("rectangle");
        aim("Rectangle wall plane through air", Vec3.atCenterOf(WALL_SUPPORT.north()));
        var rectangleAir = new BlockPos(10, 165, 13);
        test.server("server sees the Rectangle eight-block air endpoint beyond the wall plane", p ->
                airHit(p, rectangleAir));
        test.client("Rectangle projects its air ray into the same nine-cell wall through the first corner", mc ->
                airHit(mc.player, rectangleAir) && preview("rectangle", false, false, FIRST, WALL_SUPPORT.north(), wall));
        lock("rectangle", FIRST, WALL_SUPPORT.north(), wall);
        commitAndUndo("rectangle", false, FIRST, WALL_SUPPORT.north(), AIR_RECTANGLE_SUPPORTS, wall);

        test.server("remove the floor support for the Cube fixture", p -> {
            p.level().removeBlock(FLOOR_SUPPORT, false);
            return balance(p, STOCK);
        });
        test.client("wait for the Cube fixture to reach the client", mc -> matches(mc.level, CUBE_SUPPORTS, Set.of()));
        mode("cube");
        var solid = cells(FIRST, CUBE_LAST);
        var hollow = new HashSet<>(solid);
        hollow.remove(HOLLOW_CENTER);

        cubeCorners(hollow);
        commitAndUndo("cube", false, FIRST, CUBE_LAST, CUBE_SUPPORTS, hollow);

        cubeCorners(hollow);
        test.client("scroll once to switch the locked Cube from Hollow to Solid", mc ->
                preview("cube", true, false, FIRST, CUBE_LAST, hollow) && ReachPlaytest.scroll(mc, 1, 0));
        test.client("Solid fills the same Cube and adds its center to the 27-wool cost", mc ->
                preview("cube", true, true, FIRST, CUBE_LAST, solid));
        commitAndUndo("cube", true, FIRST, CUBE_LAST, CUBE_SUPPORTS, solid);
        cancelAndRestartCube(hollow, solid);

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

    private void cancelAndRestartCube(Set<BlockPos> hollow, Set<BlockPos> solid) {
        air("Cube air-first corner", -15, -15, CUBE_LAST);
        pin("cube", CUBE_LAST, "the unsupported air point");
        face("Cube second corner after starting in air", FIRST_SUPPORT, FIRST_FACE);
        lock("cube", CUBE_LAST, FIRST, hollow);
        test.client("scroll the air-to-face Cube from Hollow to Solid", mc ->
                preview("cube", true, false, CUBE_LAST, FIRST, hollow) && ReachPlaytest.scroll(mc, 1, 0));
        test.client("Escape cancels the exact 27-cell air-to-face Cube", mc -> {
            if (!preview("cube", true, true, CUBE_LAST, FIRST, solid)) return false;
            PlaytestInput.key(mc, InputConstants.KEY_ESCAPE, 0, InputConstants.PRESS);
            PlaytestInput.key(mc, InputConstants.KEY_ESCAPE, 0, InputConstants.RELEASE);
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
            var ray = target.subtract(mc.player.getEyePosition());
            mc.player.setYRot((float) Math.toDegrees(Math.atan2(-ray.x, ray.z)));
            mc.player.setXRot((float) Math.toDegrees(Math.atan2(-ray.y, Math.hypot(ray.x, ray.z))));
            return true;
        });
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
                || WorkshopTarget.adjusting() != locked || !ghost.vertices().equals(List.of(first))
                || !ghost.extension().equals(List.of(first, last)) || ghost.solidCube() != solid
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
        for (var p : BlockPos.betweenClosed(5, 161, 10, 12, 165, 15)) {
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
