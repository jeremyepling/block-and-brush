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
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/** Exercise ordinary and Creative Mallet placement in Survival with and without a solid face inside vanilla reach. */
final class AirPlacementPlaytest {
    // Eyes at (7.5, 102.62, 6.5). +Z at eight blocks lands in (7, 102, 14).
    private static final BlockPos AIR = new BlockPos(7, 102, 14);
    private static final BlockPos OBSTACLE = new BlockPos(7, 102, 10);
    private static final String RED = "minecraft:red_wool";
    private final boolean creative;
    private final Identifier mallet;
    private final BrushPlaytest test;
    private int blockedAt;

    AirPlacementPlaytest(BrushPlaytest test, boolean creative) {
        this.test = test;
        this.creative = creative;
        mallet = Identifier.parse(creative ? "block_and_brush:creative_mallet" : "block_and_brush:mallet");
    }

    void steps() {
        test.server("equip the Mallet in Survival and face a stone within vanilla reach", p -> {
            var level = PlaytestWorld.level(p);
            level.setBlockAndUpdate(new BlockPos(7, 100, 6), Blocks.OAK_PLANKS.defaultBlockState());
            level.setBlockAndUpdate(OBSTACLE, Blocks.STONE.defaultBlockState());
            PlaytestWorld.teleport(p, level, 7.5, 101, 6.5, 0);
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(BuiltInRegistries.ITEM
                    .getOptional(mallet).orElseThrow()));
            // One wool funds the single-cell control and falls short of the three-cell edit.
            if (creative) p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(PlaytestWorld.RED_WOOL));
            p.inventoryMenu.broadcastChanges();
            return check(p, true, OBSTACLE, 0);
        });
        test.client("start in Air against the stone face", mc -> {
            var hit = ToolTarget.pick(mc.player);
            return screen(mc) == null && hit != null && hit.getBlockPos().equals(OBSTACLE)
                    && selection("air");
        });
        test.client("Use cannot place through stone or snap to its closer face", mc -> {
            if (WorkshopTarget.preview() != null || WorkshopTarget.previewReady()) return false;
            require(mc.level.getBlockState(OBSTACLE).is(Blocks.STONE), "Expected a solid obstruction");
            blockedAt = mc.player.tickCount;
            KeyMapping.click(mc.options.keyUse.getDefaultKey());
            return true;
        });
        test.client("allow time for an accidental vanilla offhand placement", mc -> mc.player.tickCount >= blockedAt + 6);
        test.server("blocked Air spent nothing and changed neither side of the stone", p -> {
            check(p, true, OBSTACLE, 0);
            return p.level().removeBlock(OBSTACLE, false);
        });
        build(AIR, 1, false);
        build(AIR, 3, false);
        test.client("look straight ahead again", mc -> {
            mc.player.setYRot(0);
            return true;
        });
        cycle("path", true);
        test.client("Path has no preview over empty space", mc -> ToolTarget.pick(mc.player) == null
                && WorkshopTarget.preview() == null && !WorkshopTarget.previewReady());
        test.server("restore the same stone support without restocking", p ->
                p.level().setBlockAndUpdate(OBSTACLE, Blocks.STONE.defaultBlockState()));
        build(OBSTACLE.north(), 1, true);
        checkDefaultCircleAir();
        test.server(creative ? "Creative Air placement complete" : "Air placement complete", p -> check(p, true, OBSTACLE, 0));
    }

    private void checkDefaultCircleAir() {
        var initial = circleRing(AIR, 2);
        var widened = circleRing(AIR, 3);
        test.client("switch from Outline to Circle without touching the targeting control", mc -> {
            MalletWheelInput.send(mc, "mallet mode circle");
            return true;
        });
        test.client("Circle defaults to Air and does not target the obstructing stone", mc ->
                selection("air") && mc.level.getBlockState(OBSTACLE).is(Blocks.STONE)
                        && WorkshopTarget.preview() == null && !WorkshopTarget.previewReady());
        test.server("clear the obstruction for the eight-block Circle center", p -> p.level().removeBlock(OBSTACLE, false));
        test.client("left-click the default radius-two Circle in midair", mc -> {
            if (!selection("air") || !circlePreview(initial, 2)) return false;
            KeyMapping.click(mc.options.keyAttack.getDefaultKey());
            return true;
        });
        test.client("scroll once at the pinned Circle to increase its radius", mc -> {
            if (WorkshopTarget.canSwitchSelection() || !circlePreview(initial, 2)) return false;
            return ReachPlaytest.scroll(mc, 1, PlaytestInput.slot(mc.player));
        });
        test.client("wait for the widened Circle and turn away from its pin", mc -> {
            if (!circlePreview(widened, 3)) return false;
            mc.player.setYRot(90);
            return true;
        });
        test.client("right-click the original pin while the live Air target is elsewhere", mc -> {
            var projection = ToolTarget.air(mc.player);
            if (projection == null || projection.getBlockPos().equals(AIR) || !circlePreview(widened, 3)) return false;
            KeyMapping.click(mc.options.keyUse.getDefaultKey());
            return true;
        });
        test.server("build the exact sixteen-cell ring around the original Air center", p -> {
            if (!p.level().getBlockState(AIR.east(3)).is(PlaytestWorld.RED_WOOL)) return false;
            for (var cell : BlockPos.betweenClosed(AIR.offset(-3, 0, -3), AIR.offset(3, 0, 3))) {
                var expected = widened.contains(point(cell)) ? PlaytestWorld.RED_WOOL : Blocks.AIR;
                require(p.level().getBlockState(cell).is(expected), "Wrong pinned Circle cell at " + cell);
            }
            int stock = p.getInventory().countItem(PlaytestWorld.RED_WOOL.asItem());
            require(stock == (creative ? 1 : 4), "Circle changed the wool balance by the wrong amount: " + stock);
            return true;
        });
        test.client("wait for Circle placement to release its pin and undo", mc -> {
            if (!selection("air") || !mc.level.getBlockState(AIR.east(3)).is(PlaytestWorld.RED_WOOL)) return false;
            MalletWheelInput.send(mc, "mallet undo");
            return true;
        });
        test.feedback("undo · OK");
        test.server("restore the same block face after Circle Undo", p -> {
            for (var cell : widened) {
                require(p.level().isEmptyBlock(new BlockPos(cell.x(), cell.y(), cell.z())), "Circle Undo left a block at " + cell);
            }
            return p.level().setBlockAndUpdate(OBSTACLE, Blocks.STONE.defaultBlockState());
        });
        test.client("face the restored stone while still in Circle Air", mc -> {
            mc.player.setYRot(0);
            return true;
        });
        test.client("Circle Air still refuses the closer block face", mc -> {
            var hit = ToolTarget.pick(mc.player);
            return hit != null && hit.getBlockPos().equals(OBSTACLE)
                    && selection("air") && WorkshopTarget.preview() == null && !WorkshopTarget.previewReady();
        });
        cycle("block_face", false);
        test.client("Circle now previews against the stone block face", mc -> {
            var ghost = WorkshopTarget.preview();
            if (!selection("block_face") || ghost == null || !WorkshopTarget.previewReady() || !ghost.mode().equals("circle")) return false;
            var footprint = Set.copyOf(ghost.footprint().stream().map(AirPlacementPlaytest::point).toList());
            return footprint.equals(circleRing(OBSTACLE.north(), 2)) || footprint.equals(circleRing(OBSTACLE.north(), 3));
        });
    }

    private boolean circlePreview(Set<Point> ring, int radius) {
        var ghost = WorkshopTarget.preview();
        if (ghost == null || !WorkshopTarget.previewReady() || !ghost.mode().equals("circle") || ghost.width() != radius) return false;
        require(ghost.message().isBlank() && ghost.creative() == creative && ghost.blocked().isEmpty()
                        && ghost.costs().equals(Map.of(RED, ring.size())) && ghost.placements().keySet().equals(ring)
                        && ghost.placements().values().stream().allMatch(RED::equals),
                "Wrong Circle preview around the eight-block Air center: " + ghost);
        return true;
    }

    private static Set<Point> circleRing(BlockPos center, int radius) {
        // Radius two has four axial and eight near-axial cells; radius three adds four diagonal cells.
        var c = point(center);
        var ring = new HashSet<>(Set.of(c.offset(radius, 0, 0), c.offset(-radius, 0, 0),
                c.offset(0, 0, radius), c.offset(0, 0, -radius)));
        for (int a : List.of(-1, 1)) {
            for (int b : List.of(-1, 1)) {
                ring.add(c.offset(a * radius, 0, b));
                ring.add(c.offset(a, 0, b * radius));
                if (radius == 3) ring.add(c.offset(a * 2, 0, b * 2));
            }
        }
        return ring;
    }

    private static Point point(BlockPos pos) {
        return new Point(pos.getX(), pos.getY(), pos.getZ());
    }

    private static boolean selection(String name) {
        return WorkshopTarget.canSwitchSelection() && WorkshopTarget.selectionLabel().equals("selection_" + name);
    }

    private void cycle(String expected, boolean backtick) {
        test.client("cycle selection with " + (backtick ? "Backtick" : "Pick Block"), mc -> {
            if (!WorkshopTarget.canSwitchSelection() || screen(mc) != null) return false;
            KeyMapping.click(backtick ? PlaytestInput.binding(InputConstants.KEY_GRAVE) : mc.options.keyPickItem.getDefaultKey());
            return true;
        });
        test.client("selection is now " + expected, mc -> selection(expected));
    }

    private void build(BlockPos first, int count, boolean support) {
        String method = support ? "path" : "air";
        test.client("left-click the projected " + method + " start " + first, mc -> {
            if (!selection(method) || !preview(first, 1, false)) return false;
            var hit = ToolTarget.pick(mc.player);
            require(support ? hit != null && hit.getBlockPos().equals(OBSTACLE) : hit == null,
                    "Wrong vanilla ray for " + method);
            KeyMapping.click(mc.options.keyAttack.getDefaultKey());
            return true;
        });
        test.client("only the first vertex is pinned", mc ->
                !WorkshopTarget.canSwitchSelection() && preview(first, 1, true));
        if (count == 3) {
            // floor(7.5 + 8 sin(14.5°)) = 9, floor(6.5 + 8 cos(14.5°)) = 14.
            test.client("aim two cells east without moving or changing depth", mc -> {
                mc.player.setYRot(-14.5f);
                return true;
            });
        }
        test.client("render the exact " + count + "-block " + method + " plan", mc -> preview(first, count, true));
        test.server("a pinned preview neither builds nor spends", p -> check(p, support, first, 0));
        test.client("right-click once to confirm " + method, mc -> {
            if (!preview(first, count, true)) return false;
            KeyMapping.click(mc.options.keyUse.getDefaultKey());
            return true;
        });
        test.server(creative ? "build without spending wool" : "build and debit exactly " + count + " wool", p ->
                p.level().getBlockState(first).is(PlaytestWorld.RED_WOOL) && check(p, support, first, count));
        test.client("the edit arrived and released its vertices before undo", mc -> {
            if (!selection(method) || !mc.level.getBlockState(first.east(count - 1)).is(PlaytestWorld.RED_WOOL)) return false;
            MalletWheelInput.send(mc, "mallet undo");
            return true;
        });
        test.feedback("undo · OK");
        test.server(creative ? "undo without refunding wool" : "undo and restore all twenty wool", p -> check(p, support, first, 0));
        test.client("wait for the original space to sync", mc -> mc.level.isEmptyBlock(first)
                && mc.level.isEmptyBlock(first.east(count - 1)));
    }

    private boolean preview(BlockPos first, int count, boolean pinned) {
        var ghost = WorkshopTarget.preview();
        if (!WorkshopTarget.previewReady() || ghost == null || !ghost.mode().equals("line")
                || !ghost.vertices().equals(pinned ? List.of(first) : List.of()) || ghost.placements().size() != count)
            return false;
        require(ghost.creative() == creative && ghost.message().isBlank() && ghost.costs().equals(Map.of(RED, count))
                        && (!creative || ghost.stock().equals(Map.of(RED, 1))),
                "Wrong Mallet quote " + ghost);
        for (int i = 0; i < count; i++)
            require(RED.equals(ghost.placements().get(new Point(first.getX() + i, first.getY(), first.getZ()))),
                    "Wrong " + count + "-block projection " + ghost.placements());
        return true;
    }

    private boolean check(ServerPlayer p, boolean support, BlockPos first, int count) {
        int left = p.getInventory().countItem(PlaytestWorld.RED_WOOL.asItem());
        require(!p.isCreative() && !p.isSpectator() && !p.getAbilities().instabuild,
                "Mallet changed the player's Survival abilities");
        require(mallet.equals(BuiltInRegistries.ITEM.getKey(p.getMainHandItem().getItem())),
                "Expected main hand tool " + mallet);
        require(creative ? left == 1 && ItemStack.matches(p.getOffhandItem(), new ItemStack(PlaytestWorld.RED_WOOL))
                        : left == 20 - count,
                "Unexpected Survival wool count " + left + " or offhand stack " + p.getOffhandItem());
        require(p.level().getEntitiesOfClass(ItemEntity.class, new AABB(AIR).inflate(12),
                        item -> item.getItem().is(PlaytestWorld.RED_WOOL.asItem())).isEmpty(),
                "Mallet dropped red wool");
        // Include the entire ray and neighbors above, below and beyond the unsupported projection.
        for (var pos : BlockPos.betweenClosed(6, 101, 7, 10, 103, 15)) {
            var expected = support && pos.equals(OBSTACLE) ? Blocks.STONE
                    : pos.getY() == first.getY() && pos.getZ() == first.getZ()
                    && pos.getX() >= first.getX() && pos.getX() < first.getX() + count ? PlaytestWorld.RED_WOOL : Blocks.AIR;
            require(p.level().getBlockState(pos).is(expected), "Expected " + expected + " at " + pos);
        }
        return true;
    }
}
