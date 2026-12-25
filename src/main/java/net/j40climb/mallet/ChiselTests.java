package net.j40climb.mallet;

import net.j40climb.mallet.BrushPackets.*;
import net.j40climb.mallet.brush.BrushSettings;
import net.j40climb.mallet.brush.Pigments;
import net.j40climb.mallet.edit.ChiselSettings;
import net.j40climb.mallet.edit.Noise;
import net.j40climb.mallet.edit.Plan;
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
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.WallSide;
import net.minecraft.world.phys.Vec3;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

/** Drive the server handlers with the same acknowledged preview IDs a client would send. */
final class ChiselTests {
    private static final BlockPos START = new BlockPos(2, 2, 1);
    private static final BlockPos END = START.east(2);
    private static final BlockPos CENTER = START.east().south();
    private static final List<BlockPos> ROW = List.of(CENTER.west(), CENTER, CENTER.east());
    private static final ChiselSettings STRAIGHT = ChiselSettings.DEFAULT.adjust("profile", -1).adjust("curvature", -15).adjust("irregularity", -2);
    private static final ChiselSettings DENSE = ChiselSettings.defaults(ChiselSettings.Mode.FOLIAGE)
            .adjust("depth", -4).adjust("density", 9).adjust("droop", -5).adjust("irregularity", -12);
    private final GameTestHelper helper;
    private final SurvivalPlayer fixture;
    private final ServerPlayer player;

    static void run(GameTestHelper helper) {
        var fixture = SurvivalPlayer.join(helper, "workshop-chisel", new BlockPos(4, 1, 6));
        try {
            //? if neoforge {
            // Only advertise the Block & Brush replies. A full mock handshake also enables NeoForge
            // config sync, but this embedded player never ran its configuration phase.
            net.neoforged.neoforge.network.registration.NetworkRegistry.onMinecraftRegister(
                    fixture.player().connection.getConnection(), java.util.Set.of(Ghost.TYPE.id(), Result.TYPE.id()));
            //?}
            var test = new ChiselTests(helper, fixture);
            test.branch();
            test.trail();
            test.form();
            test.creativeForm();
            test.thinBranch(8, Blocks.SPRUCE_FENCE);
            test.thinBranch(10, Blocks.MUD_BRICK_WALL);
            test.taperedBranchAndPaint();
            test.woolCluster();
            test.paneClusterMix();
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
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(BuiltInRegistries.ITEM.getOptional(id).orElseThrow()));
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
        // Failed history must leave the displayed revision and the pinned start actionable.
        helper.assertTrue(ToolItem.history(player, "undo") == 0, "Empty Undo succeeded");
        untouched(false);
        act(3, Action.BUILD);
        act(3, Action.BUILD);
        for (var pos : ROW) assertState(pos,
                Blocks.OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X));
        count(Items.OAK_LOG, 2);
        var history = BuildService.journal(helper.getLevel()).load().timelines().get(player.getUUID());
        helper.assertTrue(history != null && history.undo().size() == 1 && history.redo().isEmpty()
                        && history.top(false).plan().operation().equals("branch"),
                "Expected one branch transaction, got " + history);
        // Reopen the saved timeline and replay with a different tool, beyond reach in the same chunk.
        var chisel = player.getMainHandItem();
        var brush = Identifier.fromNamespaceAndPath(ToolItem.MOD_ID, "paintbrush");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(BuiltInRegistries.ITEM.getOptional(brush).orElseThrow()));
        ToolItem.tick(player);
        var stand = player.position();
        player.setPos(stand.x, stand.y + 40, stand.z);
        for (var pos : ROW) {
            var hit = helper.absolutePos(pos);
            helper.assertTrue(helper.getLevel().hasChunkAt(hit) && !ToolTarget.nearby(player, hit),
                    "Expected a loaded branch beyond reach");
        }
        BuildService.unloadForTest(helper.getLevel());
        undo();
        for (var pos : ROW) helper.assertBlockPresent(Blocks.AIR, pos);
        count(Items.OAK_LOG, 5);
        helper.assertTrue(ToolItem.history(player, "redo") == 1, "Remote branch Redo with a brush failed");
        for (var pos : ROW) assertState(pos,
                Blocks.OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X));
        count(Items.OAK_LOG, 2);
        undo();
        for (var pos : ROW) helper.assertBlockPresent(Blocks.AIR, pos);
        count(Items.OAK_LOG, 5);
        helper.assertTrue(ItemStack.matches(reserve, player.getInventory().getItem(9)), "Spent the named log");
        player.setPos(stand.x, stand.y, stand.z);
        player.setItemInHand(InteractionHand.MAIN_HAND, chisel);
    }

    private void untouched(boolean obstructed) {
        helper.assertBlockPresent(Blocks.AIR, CENTER.west());
        helper.assertBlockPresent(Blocks.AIR, CENTER.east());
        helper.assertBlockPresent(obstructed ? Blocks.STONE : Blocks.AIR, CENTER);
        for (var pos : ROW) helper.assertBlockPresent(Blocks.STONE, pos.north());
        count(Items.OAK_LOG, 5);
        helper.assertTrue(!BuildService.journal(helper.getLevel()).load().timelines().containsKey(player.getUUID()),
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

        // The ground can change without changing any placement, pin, endpoint or payment.
        var above = settings.adjust("trail", 1);
        display(18, START, above);
        act(18, Action.POINT);
        var raised = display(19, END, above);
        var strip = List.of(START.above(), START.east().above(), END.above());
        helper.assertTrue(raised.footprint().equals(strip.stream().map(helper::absolutePos).toList())
                        && raised.costs().equals(Map.of("minecraft:dirt", 3)),
                "Expected a three-block raised trail, got " + raised);
        var journal = BuildService.journal(helper.getLevel());
        var before = journal.load();
        helper.setBlock(START.east(), Blocks.DIRT);
        var ray = ChiselService.pick(player);
        helper.assertTrue(ray.getBlockPos().equals(helper.absolutePos(END)) && ray.getDirection() == Direction.SOUTH,
                "Changing the middle support moved the endpoint");
        act(19, Action.BUILD);
        for (var pos : strip) helper.assertBlockPresent(Blocks.AIR, pos);
        count(Items.DIRT, 3);
        helper.assertTrue(before.equals(journal.load()), "Stale raised trail wrote history");
        var retry = display(20, END, above);
        helper.assertTrue(retry.placements().equals(raised.placements()) && retry.costs().equals(raised.costs()),
                "The new support should permit the same raised trail");
        act(20, Action.BUILD);
        act(20, Action.BUILD);
        for (var pos : strip) helper.assertBlockPresent(Blocks.DIRT_PATH, pos);
        count(Items.DIRT, 0);
        undo();
        count(Items.DIRT, 3);
        for (var pos : strip) helper.assertBlockPresent(Blocks.AIR, pos);
        helper.assertBlockPresent(Blocks.DIRT, START.east());
        helper.setBlock(START.east(), Blocks.STONE);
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

    private void creativeForm() {
        // Diameter five contains 81 cells. The clicked support occupies one of them.
        var support = CENTER.above(2);
        var center = support.south();
        helper.setBlock(support, Blocks.COBBLESTONE);
        player.setGameMode(GameType.CREATIVE);
        var settings = ChiselSettings.defaults(ChiselSettings.Mode.FORM).adjust("width", 1);
        var sphere = display(21, support, settings);
        helper.assertTrue(sphere.creative() && sphere.footprint().size() == 80
                        && sphere.costs().equals(Map.of("minecraft:stone", 80)),
                "Basic Creative Chisel should exceed the Survival limit of 64: " + sphere);
        act(21, Action.BUILD);
        for (var pos : BlockPos.betweenClosed(center.offset(-2, -2, -2), center.offset(2, 2, 2))) {
            if (pos.equals(support)) helper.assertBlockPresent(Blocks.COBBLESTONE, pos);
            else if (pos.distSqr(center) <= 6) helper.assertBlockPresent(Blocks.STONE, pos);
        }
        count(Items.STONE, 1);
        undo();
        for (var pos : BlockPos.betweenClosed(center.offset(-2, -2, -2), center.offset(2, 2, 2))) {
            if (pos.equals(support)) helper.assertBlockPresent(Blocks.COBBLESTONE, pos);
            else if (pos.distSqr(center) <= 6) helper.assertBlockPresent(Blocks.AIR, pos);
        }
        count(Items.STONE, 1);
        creativeFormMix(support, settings, sphere.footprint());
        player.setGameMode(GameType.SURVIVAL);
        helper.setBlock(support, Blocks.AIR);
    }

    private void creativeFormMix(BlockPos support, ChiselSettings settings, List<BlockPos> footprint) {
        var wool = new ItemStack(WorkshopStates.decode("minecraft:white_wool").getBlock().asItem());
        player.setItemInHand(InteractionHand.OFF_HAND, wool.copy());
        // GameTest can move the plot. Use a seed that exercises both material groups at these coordinates.
        var points = footprint.stream().map(pos -> new Point(pos.getX(), pos.getY(), pos.getZ())).toList();
        int seed = IntStream.range(0, 32).filter(candidate -> {
            long accents = points.stream().filter(point -> Noise.field(point, candidate, 2) > .65).count();
            return accents >= 5 && points.size() - accents >= 5;
        }).findFirst().orElseThrow();
        var mixed = settings.adjust("mix", 1).adjust("seed", seed);
        display(22, support, mixed);
        act(22, Action.POINT);
        var preview = display(23, support, mixed);
        helper.assertTrue(preview.chisel().mix() && preview.footprint().equals(footprint)
                        && preview.vertices().size() == 1 && preview.placements().size() == points.size(),
                "Expected the pinned mixed Form to retain all 80 cells");
        var materials = preview.placements().values().stream().map(Plan::item).distinct().toList();
        helper.assertTrue(materials.size() > 1 && materials.contains("minecraft:white_wool")
                        && materials.stream().allMatch(id -> lightNeutral(id, helper.absolutePos(support))),
                "Expected white wool and a light neutral accent in the mixed Form, got " + materials);
        for (var pos : footprint)
            helper.assertTrue(helper.getLevel().getBlockState(pos).isAir(), "Form preview changed " + pos);
        act(23, Action.BUILD);
        for (var pos : footprint) {
            var point = new Point(pos.getX(), pos.getY(), pos.getZ());
            var expected = preview.placements().get(point);
            helper.assertTrue(expected != null && helper.getLevel().getBlockState(pos) == WorkshopStates.decode(expected),
                    "Mixed Form disagreed with the preview at " + pos);
        }
        helper.assertTrue(ItemStack.matches(wool, player.getOffhandItem()), "Creative Form spent the wool sample");
        undo();
        for (var pos : footprint)
            helper.assertTrue(helper.getLevel().getBlockState(pos).isAir(), "Mixed Form Undo left a block at " + pos);
        helper.assertBlockPresent(Blocks.COBBLESTONE, support);
        helper.assertTrue(ItemStack.matches(wool, player.getOffhandItem()), "Creative Form Undo changed the wool sample");
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
    }

    private boolean lightNeutral(String id, BlockPos absolutePos) {
        int rgb = Pigments.paintable(id, true) ? Pigments.rgb(id)
                : WorkshopStates.block(id).defaultBlockState().getMapColor(helper.getLevel(), absolutePos).col;
        int red = rgb >> 16 & 255, green = rgb >> 8 & 255, blue = rgb & 255;
        int darkest = Math.min(red, Math.min(green, blue));
        int lightest = Math.max(red, Math.max(green, blue));
        return darkest >= 185 && lightest - darkest <= 30;
    }

    private void thinBranch(long id, Block block) {
        ToolItem.setMode(player, "branch");
        var item = block.asItem();
        String key = BuiltInRegistries.ITEM.getKey(item).toString();
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(item, 3));
        var settings = block == Blocks.MUD_BRICK_WALL ? ChiselSettings.DEFAULT.adjust("curvature",-15) : STRAIGHT;
        display(id, START, settings);
        act(id, Action.POINT);
        var preview = display(id + 1, END, settings);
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

    private void assertState(BlockPos pos, BlockState expected) {
        var actual = helper.getBlockState(pos);
        helper.assertTrue(actual == expected, "Expected " + expected + " at " + pos + ", got " + actual);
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
            assertState(pos, branchState(block, pos, covered));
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

    private void taperedBranchAndPaint() {
        var tip = CENTER.east(2);
        var leaf = CENTER.west(2);
        helper.setBlock(tip.north(), Blocks.STONE);
        player.getInventory().setItem(18, new ItemStack(Items.OAK_FENCE));
        ToolItem.setMode(player, "branch");
        var settings = STRAIGHT.adjust("profile", 3);
        display(14, START, settings);
        act(14, Action.POINT);
        var preview = display(15, tip.north(), settings);
        var log = Blocks.OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X);
        var wall = branchState(Blocks.MUD_BRICK_WALL, CENTER, false);
        var fence = Blocks.OAK_FENCE.defaultBlockState().setValue(BlockStateProperties.NORTH, true)
                .setValue(BlockStateProperties.WEST, true);
        // A wall and a wooden fence do not link directly. The second log bridges the join.
        var branch = new LinkedHashMap<BlockPos, BlockState>();
        branch.put(CENTER.west(), log);
        branch.put(CENTER, wall);
        branch.put(CENTER.east(), log);
        branch.put(tip, fence);
        helper.assertTrue(preview.costs().equals(Map.of("minecraft:oak_log", 2, "minecraft:mud_brick_wall", 1,
                        "minecraft:oak_fence", 1)) && preview.placements().size() == branch.size(),
                "Unexpected tapered branch quote " + preview);
        branch.forEach((pos, state) -> previewState(preview, pos, state));
        act(15, Action.BUILD);
        branch.forEach(this::assertState);
        count(Items.OAK_LOG, 3); // Includes the reserved log.
        count(Items.MUD_BRICK_WALL, 2);
        count(Items.OAK_FENCE, 0);

        var chisel = player.getMainHandItem();
        var brush = Identifier.fromNamespaceAndPath(ToolItem.MOD_ID, "paintbrush");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(BuiltInRegistries.ITEM.getOptional(brush).orElseThrow()));
        ToolItem.setMode(player, "paint");
        var leaves = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        helper.setBlock(leaf, leaves);
        var selection = new LinkedHashMap<>(branch);
        selection.put(leaf, leaves);
        recolor(selection, 0, Map.of(tip, Blocks.BIRCH_FENCE.defaultBlockState()
                .setValue(BlockStateProperties.NORTH, true).setValue(BlockStateProperties.WEST, true)));
        recolor(selection, 2, Map.of(CENTER, branchState(Blocks.COBBLESTONE_WALL, CENTER, false)));
        var spruce = Blocks.SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X);
        recolor(selection, 3, Map.of(CENTER.west(), spruce, CENTER.east(), spruce));
        recolor(selection, 2, Map.of(leaf, Blocks.SPRUCE_LEAVES.defaultBlockState()
                .setValue(LeavesBlock.PERSISTENT, true)));

        player.setItemInHand(InteractionHand.MAIN_HAND, chisel);
        undo();
        for (var pos : branch.keySet()) helper.assertBlockPresent(Blocks.AIR, pos);
        assertState(leaf, leaves);
        count(Items.OAK_LOG, 5);
        count(Items.MUD_BRICK_WALL, 3);
        count(Items.OAK_FENCE, 1);
    }

    private void recolor(Map<BlockPos, BlockState> selection, int originalCount,
                         Map<BlockPos, BlockState> replacements) {
        var pos = replacements.keySet().iterator().next();
        var original = selection.get(pos).getBlock().asItem();
        var replacement = replacements.get(pos).getBlock().asItem();
        var from = BuiltInRegistries.ITEM.getKey(original).toString();
        var to = BuiltInRegistries.ITEM.getKey(replacement).toString();
        int amount = replacements.size();
        var stock = new ItemStack(replacement, amount);
        helper.assertTrue(player.getOffhandItem().isEmpty(), "Expected an empty offhand before supplying " + to);
        player.setItemInHand(InteractionHand.OFF_HAND, stock);
        // Select just the branch members to repaint. The two logs straddle an unchanged wall.
        long id = 0, ticket = 1;
        for (var member : replacements.keySet()) {
            var target = helper.absolutePos(member);
            BrushService.dispatch(player, new Request("box_start", id, null, target, Direction.SOUTH, ticket));
            id = BrushService.dispatch(player, new Request("box_finish", ticket, null, target, Direction.SOUTH, ticket + 1)).id();
            ticket += 2;
        }
        helper.assertTrue(java.util.Set.copyOf(BrushService.outline(player)).equals(
                replacements.keySet().stream().map(helper::absolutePos).collect(java.util.stream.Collectors.toSet())),
                "Incomplete branch selection");
        var settings = BrushSettings.defaults("paint", List.of(to), 29);
        var preview = BrushService.dispatch(player, new Request("update", id, settings, null, null));
        helper.assertTrue(preview.message().isEmpty() && preview.blocks().size() == amount
                        && preview.costs().equals(Map.of(from, -amount, to, amount)),
                "Unexpected " + to + " quote " + preview);
        replacements.forEach((member, state) -> {
            var hit = helper.absolutePos(member);
            var encoded = preview.blocks().get(new Point(hit.getX(), hit.getY(), hit.getZ()));
            helper.assertTrue(encoded != null && WorkshopStates.decode(encoded) == state,
                    "Incorrect preview at " + member + ": " + encoded);
        });
        selection.forEach(this::assertState);
        count(original, originalCount);
        count(replacement, amount);
        long applyId = preview.id();
        if (replacement == Items.BIRCH_FENCE) {
            var journal = BuildService.journal(helper.getLevel());
            var before = journal.load();
            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            var retry = BrushService.respond(player, new Request("apply", applyId, null, null, null));
            helper.assertTrue(retry != null && retry.open() && retry.id() > applyId && retry.settings().equals(settings)
                            && retry.message().equals("Missing 1 " + to) && retry.blocks().equals(preview.blocks()),
                    "Missing fence should reopen the Paint draft: " + retry);
            selection.forEach(this::assertState);
            count(original, originalCount);
            count(replacement, 0);
            helper.assertTrue(before.equals(journal.load()), "Failed payment changed history");
            player.setItemInHand(InteractionHand.OFF_HAND, stock);
            applyId = retry.id();
        }
        helper.assertTrue(BrushService.respond(player, new Request("apply", applyId, null, null, null)) == null,
                "Paintbrush did not apply " + to);
        selection.forEach((member, state) -> assertState(member, replacements.getOrDefault(member, state)));
        count(original, originalCount + amount);
        count(replacement, 0);
        if (replacement == Items.BIRCH_FENCE) {
            // Unlike the original branch, this single-cell Paint used to require a nearby changed block.
            var brush = player.getMainHandItem();
            var mallet = Identifier.fromNamespaceAndPath(ToolItem.MOD_ID, "mallet");
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(BuiltInRegistries.ITEM.getOptional(mallet).orElseThrow()));
            ToolItem.tick(player);
            var stand = player.position();
            player.setPos(stand.x, stand.y + 40, stand.z);
            var hit = helper.absolutePos(pos);
            helper.assertTrue(helper.getLevel().hasChunkAt(hit) && !ToolTarget.nearby(player, hit),
                    "Expected the painted fence loaded and beyond reach");
            undo();
            player.setPos(stand.x, stand.y, stand.z);
            player.setItemInHand(InteractionHand.MAIN_HAND, brush);
        } else undo();
        selection.forEach(this::assertState);
        count(original, originalCount);
        count(replacement, amount);
    }

    private void woolCluster() {
        ToolItem.setMode(player, "cluster");
        helper.setBlock(CENTER, Blocks.OAK_LOG);
        var wool = BuiltInRegistries.BLOCK.getOptional(Identifier.withDefaultNamespace("white_wool")).orElseThrow();
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(wool.asItem(), 2));
        var preview = display(16, CENTER, DENSE.adjust("width", -2).adjust("height", -2));
        helper.assertTrue(preview.placements().size() == 2 && preview.costs().equals(Map.of("minecraft:white_wool", 2))
                        && preview.stock().equals(Map.of("minecraft:white_wool", 2)),
                "Expected a two-wool Cluster around the log, got " + preview);
        var sides = List.of(CENTER.west(), CENTER.east());
        for (var side : sides) {
            previewState(preview, side, wool.defaultBlockState());
            helper.assertBlockPresent(Blocks.AIR, side);
        }
        count(wool.asItem(), 2);
        act(16, Action.BUILD);
        helper.assertBlockPresent(Blocks.OAK_LOG, CENTER);
        for (var side : sides) helper.assertBlockPresent(wool, side);
        count(wool.asItem(), 0);
        count(Items.OAK_LEAVES, 2);
        undo();
        helper.assertBlockPresent(Blocks.OAK_LOG, CENTER);
        for (var side : sides) helper.assertBlockPresent(Blocks.AIR, side);
        count(wool.asItem(), 2);
        count(Items.OAK_LEAVES, 2);
        helper.assertTrue(player.getOffhandItem().isEmpty(), "Expected an empty offhand for the leaf control");
    }

    private void paneClusterMix() {
        var settings = ChiselSettings.defaults(ChiselSettings.Mode.FOLIAGE).adjust("mix", 1);
        for (String id : List.of("minecraft:iron_bars", "minecraft:glass_pane")) {
            var sample = WorkshopStates.block(id).defaultBlockState();
            player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(sample.getBlock().asItem()));
            var mix = ChiselMaterials.of(player, settings);
            helper.assertTrue(Plan.item(mix.base()).equals(id) && !Plan.item(mix.accent()).equals(id),
                    "Expected a distinct Cluster accent for " + id + ", got " + mix);
            var base = WorkshopStates.decode(mix.base());
            var accent = WorkshopStates.decode(mix.accent());
            helper.assertTrue(base.getBlock() == sample.getBlock() && accent.getBlock() instanceof IronBarsBlock
                            && WorkshopStates.encode(base).equals(mix.base())
                            && WorkshopStates.encode(accent).equals(mix.accent()),
                    "Cluster mix did not resolve two registered pane states: " + mix);
        }
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
    }

    private void foliage() {
        ToolItem.setMode(player, "foliage");
        display(17, CENTER, DENSE.adjust("width", -2).adjust("height", -2));
        act(17, Action.BUILD);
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
        //? if >=26.1 {
        throw helper.assertionException("No chisel preview " + id);
        //?} else {
        /*throw new net.minecraft.gametest.framework.GameTestAssertException("No chisel preview " + id);
        *///?}
    }

    private void act(long id, Action action) {
        ChiselService.packet(player, new Seen(id, action));
    }

    private void count(Item item, int expected) {
        int actual = player.getInventory().countItem(item);
        helper.assertTrue(actual == expected, "Expected " + expected + " " + item + ", got " + actual);
        helper.assertEntityNotPresent(BuiltInRegistries.ENTITY_TYPE.getOptional(Identifier.withDefaultNamespace("item")).orElseThrow());
    }

    private void undo() {
        String result = BuildService.replay(player, false);
        helper.assertTrue("OK".equals(result), "Chisel undo failed: " + result);
    }
}
