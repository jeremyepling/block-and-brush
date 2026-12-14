package net.j40climb.mallet;

//? if >=26.1.2 {
import net.j40climb.mallet.BrushPackets.*;
import net.j40climb.mallet.edit.ChiselSettings;
import net.j40climb.mallet.edit.Plan.Point;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.WallSide;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Map;

/** Drive the server handlers with the same acknowledged preview IDs a client would send. */
final class ChiselTests {
    private static final BlockPos START = new BlockPos(2, 2, 1);
    private static final BlockPos END = START.east(2);
    private static final BlockPos CENTER = START.east().south();
    private static final List<BlockPos> ROW = List.of(CENTER.west(), CENTER, CENTER.east());
    private static final ChiselSettings STRAIGHT = ChiselSettings.DEFAULT.adjust("curvature", -15).adjust("irregularity", -2);
    private static final ChiselSettings DENSE = ChiselSettings.defaults(ChiselSettings.Mode.FOLIAGE)
            .adjust("depth", -4).adjust("density", 9).adjust("droop", -5).adjust("irregularity", -12);
    private final GameTestHelper helper;
    private final SurvivalPlayer fixture;
    private final ServerPlayer player;

    static void run(GameTestHelper helper) {
        var fixture = SurvivalPlayer.join(helper, "workshop-chisel", new BlockPos(4, 1, 6));
        try {
            var test = new ChiselTests(helper, fixture);
            test.branch();
            test.trail();
            test.form();
            test.thinBranch(8, Blocks.SPRUCE_FENCE);
            test.thinBranch(10, Blocks.MUD_BRICK_WALL);
            test.foliage();
            helper.runAfterDelay(3, () -> {
                try (fixture) {
                    test.undoFoliage();
                    helper.succeed();
                }
            });
        } catch (RuntimeException | Error failure) {
            fixture.close();
            throw failure;
        }
    }

    private ChiselTests(GameTestHelper helper, SurvivalPlayer fixture) {
        this.helper = helper;
        this.fixture = fixture;
        player = fixture.player();
        var id = Identifier.fromNamespaceAndPath(ToolItem.MOD_ID, "sculptors_chisel");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(BuiltInRegistries.ITEM.getValue(id)));
        for (var pos : ROW) helper.setBlock(pos.north(), Blocks.STONE);
    }

    private void branch() {
        var reserve = new ItemStack(Items.OAK_LOG);
        reserve.set(DataComponents.CUSTOM_NAME, Component.literal("Reserved"));
        player.getInventory().setItem(9, reserve.copy());
        player.getInventory().setItem(10, new ItemStack(Items.OAK_LOG, 4));
        display(1, START, STRAIGHT);
        act(1, Action.POINT);
        var preview = display(2, END, STRAIGHT);
        helper.assertTrue(preview.footprint().equals(ROW.stream().map(helper::absolutePos).toList())
                        && preview.costs().equals(Map.of("minecraft:oak_log", 3))
                        && preview.stock().equals(Map.of("minecraft:oak_log", 4)),
                "Expected a payable three-log branch, got " + preview);
        untouched(false);

        // No new aim, preview or pin. Only the middle of the quoted branch changed.
        helper.setBlock(CENTER, Blocks.STONE);
        var ray = ChiselService.pick(player);
        helper.assertTrue(ray.getBlockPos().equals(helper.absolutePos(END)) && ray.getDirection() == Direction.SOUTH,
                "Obstruction masked the stale plan by moving the target");
        act(2, Action.BUILD);
        untouched(true);
        helper.setBlock(CENTER, Blocks.AIR);
        act(2, Action.BUILD);
        untouched(false);
        display(3, END, STRAIGHT);
        act(3, Action.BUILD);
        act(3, Action.BUILD);
        for (var pos : ROW) helper.assertBlockState(pos,
                Blocks.OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X));
        count(Items.OAK_LOG, 2);
        var history = BuildService.journal(player.level()).load().timelines().get(player.getUUID());
        helper.assertTrue(history != null && history.undo().size() == 1 && history.redo().isEmpty()
                        && history.top(false).plan().operation().equals("branch"),
                "Expected one branch transaction, got " + history);
        undo();
        for (var pos : ROW) helper.assertBlockPresent(Blocks.AIR, pos);
        count(Items.OAK_LOG, 5);
        helper.assertTrue(ItemStack.matches(reserve, player.getInventory().getItem(9)), "Spent the named log");
    }

    private void untouched(boolean obstructed) {
        helper.assertBlockPresent(Blocks.AIR, CENTER.west());
        helper.assertBlockPresent(Blocks.AIR, CENTER.east());
        helper.assertBlockPresent(obstructed ? Blocks.STONE : Blocks.AIR, CENTER);
        for (var pos : ROW) helper.assertBlockPresent(Blocks.STONE, pos.north());
        count(Items.OAK_LOG, 5);
        helper.assertTrue(!BuildService.journal(player.level()).load().timelines().containsKey(player.getUUID()),
                "Preview or stale branch wrote history");
    }

    private void trail() {
        ToolItem.setMode(player, "trail");
        player.getInventory().setItem(11, new ItemStack(Items.DIRT, 3));
        var settings = ChiselSettings.defaults(ChiselSettings.Mode.TRAIL).adjust("width", -2).adjust("wear", 10);
        display(4, START, settings);
        act(4, Action.POINT);
        var preview = display(5, END, settings);
        helper.assertTrue(preview.costs().equals(Map.of("minecraft:dirt", 3, "minecraft:stone", -3)),
                "Expected three dirt for three stone, got " + preview.costs());
        act(5, Action.BUILD);
        for (var pos : ROW) helper.assertBlockPresent(Blocks.DIRT_PATH, pos.north());
        count(Items.DIRT, 0);
        count(Items.STONE, 3);
        undo();
        for (var pos : ROW) helper.assertBlockPresent(Blocks.STONE, pos.north());
        count(Items.DIRT, 3);
        count(Items.STONE, 0);
        count(Items.DIRT_PATH, 0);
    }

    private void form() {
        ToolItem.setMode(player, "form");
        player.getInventory().setItem(13, new ItemStack(Items.STONE));
        var settings = ChiselSettings.defaults(ChiselSettings.Mode.FORM).adjust("width", -3);
        display(6, START, settings);
        act(6, Action.POINT);
        var preview = display(7, END, settings);
        helper.assertTrue(preview.footprint().equals(List.of(helper.absolutePos(START.south()))),
                "Pinned sphere followed the cursor to the other support");
        act(7, Action.BUILD);
        helper.assertBlockPresent(Blocks.STONE, START.south());
        helper.assertBlockPresent(Blocks.AIR, END.south());
        count(Items.STONE, 0);
        undo();
        helper.assertBlockPresent(Blocks.AIR, START.south());
        helper.assertBlockPresent(Blocks.STONE, START);
        count(Items.STONE, 1);
    }

    private void thinBranch(long id, Block block) {
        ToolItem.setMode(player, "branch");
        var item = block.asItem();
        String key = BuiltInRegistries.ITEM.getKey(item).toString();
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(item, 3));
        display(id, START, STRAIGHT);
        act(id, Action.POINT);
        var preview = display(id + 1, END, STRAIGHT);
        helper.assertTrue(preview.footprint().equals(ROW.stream().map(helper::absolutePos).toList())
                        && preview.costs().equals(Map.of(key, 3)) && preview.stock().equals(Map.of(key, 3)),
                "Expected three payable " + key + " from the offhand, got " + preview);
        helper.assertTrue(ItemStack.matches(player.getOffhandItem(), new ItemStack(item, 3)), "Preview spent " + key);
        // Neighbor updates during placement could hide missing links in the displayed plan.
        for (var pos : ROW) {
            previewState(preview, pos, branchState(block, pos, false));
            helper.assertBlockPresent(Blocks.AIR, pos);
        }
        act(id + 1, Action.BUILD);
        helper.assertTrue(player.getOffhandItem().isEmpty(), "Branch did not spend the offhand stack");
        connected(block, false);
        if (block == Blocks.MUD_BRICK_WALL) foliageOnWall(id + 2);
        undoBranch(item);
        String result = BuildService.replay(player, true);
        helper.assertTrue("OK".equals(result), "Thin branch redo failed: " + result);
        connected(block, false);
        undoBranch(item);
    }

    private void previewState(MalletPreview preview, BlockPos pos, BlockState expected) {
        var hit = helper.absolutePos(pos);
        var state = preview.placements().get(new Point(hit.getX(), hit.getY(), hit.getZ()));
        helper.assertTrue(state != null && WorkshopStates.decode(state) == expected,
                "Expected preview at " + pos + " to show " + expected + ", got " + state);
    }

    private void connected(Block block, boolean covered) {
        count(block.asItem(), 0);
        for (var pos : ROW) {
            helper.assertBlockPresent(Blocks.STONE, pos.north());
            helper.assertBlockState(pos, branchState(block, pos, covered));
        }
    }

    private static BlockState branchState(Block block, BlockPos pos, boolean covered) {
        boolean west = !pos.equals(CENTER.west()), east = !pos.equals(CENTER.east());
        var side = covered && pos.equals(CENTER) ? WallSide.TALL : WallSide.LOW;
        return block == Blocks.SPRUCE_FENCE
                ? block.defaultBlockState().setValue(BlockStateProperties.NORTH, true)
                        .setValue(BlockStateProperties.WEST, west).setValue(BlockStateProperties.EAST, east)
                : block.defaultBlockState().setValue(BlockStateProperties.NORTH_WALL, side)
                        .setValue(BlockStateProperties.WEST_WALL, west ? side : WallSide.NONE)
                        .setValue(BlockStateProperties.EAST_WALL, east ? side : WallSide.NONE);
    }

    private void undoBranch(Item item) {
        undo();
        for (var pos : ROW) helper.assertBlockPresent(Blocks.AIR, pos);
        count(item, 3);
    }

    private void foliageOnWall(long id) {
        ToolItem.setMode(player, "foliage");
        player.getInventory().setItem(12, new ItemStack(Items.OAK_LEAVES, 2));
        var preview = display(id, CENTER, DENSE.adjust("width", -4).adjust("height", -1));
        helper.assertTrue(preview.footprint().size() == 2 && preview.footprint().contains(helper.absolutePos(CENTER.above()))
                        && preview.costs().equals(Map.of("minecraft:oak_leaves", 1))
                        && preview.stock().equals(Map.of("minecraft:oak_leaves", 2)),
                "Expected one leaf above the wall, got " + preview);
        previewState(preview, CENTER, branchState(Blocks.MUD_BRICK_WALL, CENTER, true));
        connected(Blocks.MUD_BRICK_WALL, false);
        helper.assertBlockPresent(Blocks.AIR, CENTER.above());
        act(id, Action.BUILD);
        helper.assertBlockPresent(Blocks.OAK_LEAVES, CENTER.above());
        count(Items.OAK_LEAVES, 1);
        connected(Blocks.MUD_BRICK_WALL, true);
        undo();
        helper.assertBlockPresent(Blocks.AIR, CENTER.above());
        count(Items.OAK_LEAVES, 2);
        connected(Blocks.MUD_BRICK_WALL, false);
    }

    private void foliage() {
        ToolItem.setMode(player, "foliage");
        helper.setBlock(CENTER, Blocks.OAK_LOG);
        display(13, CENTER, DENSE.adjust("width", -2).adjust("height", -2));
        act(13, Action.BUILD);
        helper.assertBlockPresent(Blocks.OAK_LOG, CENTER);
        count(Items.OAK_LEAVES, 0);
        for (var side : List.of(CENTER.west(), CENTER.east())) {
            helper.assertBlockPresent(Blocks.OAK_LEAVES, side);
            // Trigger a neighbor update so vanilla schedules its leaf distance calculation.
            helper.setBlock(side.above(), Blocks.STONE);
        }
    }

    private void undoFoliage() {
        for (var side : List.of(CENTER.west(), CENTER.east())) {
            var leaf = helper.getBlockState(side);
            helper.assertTrue(leaf.is(Blocks.OAK_LEAVES) && leaf.getValue(LeavesBlock.PERSISTENT)
                            && leaf.getValue(LeavesBlock.DISTANCE) == 1, "Expected persistent leaf by log, got " + leaf);
        }
        undo();
        helper.assertBlockPresent(Blocks.OAK_LOG, CENTER);
        helper.assertBlockPresent(Blocks.AIR, CENTER.west());
        helper.assertBlockPresent(Blocks.AIR, CENTER.east());
        count(Items.OAK_LEAVES, 2);
    }

    private MalletPreview display(long id, BlockPos target, ChiselSettings settings) {
        var hit = helper.absolutePos(target);
        player.lookAt(Anchor.EYES, Vec3.atCenterOf(hit).relative(Direction.SOUTH, .5));
        ChiselService.packet(player, new Sculpt(id, hit, Direction.SOUTH, settings));
        for (Object message : fixture.channel().outboundMessages()) {
            if (message instanceof ClientboundCustomPayloadPacket packet && packet.payload() instanceof Scoped<?> body
                    && body.body() instanceof Ghost ghost && ghost.id() == id) {
                var preview = ghost.preview();
                helper.assertTrue(preview != null && (preview.message().isEmpty()
                                || target.equals(START) && preview.message().equals("Left-click a start point")),
                        "Invalid chisel preview " + id + ": " + preview);
                act(id, Action.DISPLAY);
                return preview;
            }
        }
        throw helper.assertionException("No chisel preview " + id);
    }

    private void act(long id, Action action) {
        ChiselService.packet(player, new Seen(id, action));
    }

    private void count(Item item, int expected) {
        int actual = player.getInventory().countItem(item);
        helper.assertTrue(actual == expected, "Expected " + expected + " " + item + ", got " + actual);
        helper.assertEntityNotPresent(BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace("item")));
    }

    private void undo() {
        String result = BuildService.replay(player, false);
        helper.assertTrue("OK".equals(result), "Chisel undo failed: " + result);
    }
}
//?}
