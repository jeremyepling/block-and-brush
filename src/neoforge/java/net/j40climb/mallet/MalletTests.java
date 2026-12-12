package net.j40climb.mallet;

import net.neoforged.bus.api.IEventBus;
//? if >=26.1.2 {
import com.mojang.authlib.GameProfile;
import com.mojang.serialization.MapCodec;
import io.netty.channel.embedded.EmbeddedChannel;
import net.j40climb.mallet.BrushPackets.Request;
import net.j40climb.mallet.brush.BrushPreview;
import net.j40climb.mallet.brush.BrushSettings;
import net.j40climb.mallet.brush.Pigments;
import net.j40climb.mallet.edit.Plan.Point;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInstance;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.block.state.properties.WallSide;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;
//?}

public final class MalletTests {
    private MalletTests() {}

    public static void register(IEventBus bus) {
        //? if >=26.1.2 {
        String[] namespaces = System.getProperty("neoforge.enabledGameTestNamespaces", "").split(",");
        if (Arrays.asList(namespaces).contains(ToolItem.MOD_ID)) {
            bus.addListener(MalletTests::registerTests);
        }
        //?}
    }

    //? if >=26.1.2 {
    private static final BlockPos WALL = new BlockPos(4, 1, 6);
    private static final BlockPos ROOF = new BlockPos(4, 5, 6);
    private static final BlockPos BREAK = WALL.above();
    private static final BlockPos PLAYER = new BlockPos(4, 1, 8);
    private static final Block WHITE_WOOL = BuiltInRegistries.BLOCK.getValue(Identifier.parse("minecraft:white_wool"));
    private static final Block RED_WOOL = BuiltInRegistries.BLOCK.getValue(Identifier.parse("minecraft:red_wool"));

    private static void registerTests(RegisterGameTestsEvent event) {
        var environment = event.registerEnvironment(id("default"), new TestEnvironmentDefinition.AllOf());
        event.registerTest(id("survival_structure_history"),
                new SurvivalTest(new TestData<>(environment, id("edit_plot"), 100, 0, true),
                        "workshop-builder", MalletTests::exerciseHistory));
        event.registerTest(id("survival_mallet_edit"),
                new SurvivalTest(new TestData<>(environment, id("edit_plot"), 100, 0, true),
                        "workshop-editor", MalletTests::exerciseEdit));
        event.registerTest(id("survival_brush_studio"),
                new SurvivalTest(new TestData<>(environment, id("edit_plot"), 100, 0, true),
                        "workshop-painter", MalletTests::exerciseBrush));
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(ToolItem.MOD_ID, path);
    }

    private static final class SurvivalTest extends GameTestInstance {
        private final String name;
        private final BiConsumer<GameTestHelper, ServerPlayer> scenario;

        private SurvivalTest(TestData<Holder<TestEnvironmentDefinition<?>>> testData,
                             String name, BiConsumer<GameTestHelper, ServerPlayer> scenario) {
            super(testData);
            this.name = name;
            this.scenario = scenario;
        }

        @Override
        public void run(GameTestHelper helper) {
            // The vanilla mock hard-codes Creative even after setGameMode(SURVIVAL).
            var level = helper.getLevel();
            var players = level.getServer().getPlayerList();
            var profile = new GameProfile(UUID.randomUUID(), name);
            var cookie = CommonListenerCookie.createInitial(profile, false);
            var player = new ServerPlayer(level.getServer(), level, profile, cookie.clientInformation());
            var connection = new Connection(PacketFlow.SERVERBOUND);
            var channel = new EmbeddedChannel(connection);
            try {
                players.placeNewPlayer(connection, player, cookie);
                player.setGameMode(GameType.SURVIVAL);
                helper.assertTrue(!player.isCreative() && !player.isSpectator(), "Expected a Survival player");
                player.getInventory().clearContent();
                helper.setBlock(PLAYER.below(), Blocks.STONE);
                player.snapTo(helper.absolutePos(PLAYER), 180, 0);
                scenario.accept(helper, player);
            } finally {
                players.remove(player);
                channel.finishAndReleaseAll();
            }
            helper.succeed();
        }

        @Override
        public MapCodec<? extends GameTestInstance> codec() {
            return MapCodec.unit(this);
        }

        @Override
        protected MutableComponent typeDescription() {
            return Component.literal(name);
        }
    }

    private static void exerciseHistory(GameTestHelper helper, ServerPlayer player) {
        equip(helper, player, "mallet");
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(WHITE_WOOL.asItem(), 64));
        player.getInventory().setItem(9, new ItemStack(RED_WOOL.asItem(), 64));

        edit(helper, player, "wall", WALL);
        assertState(helper, player, WHITE_WOOL, Blocks.AIR, false, 44, 64, "wall");
        edit(helper, player, "undo", WALL);
        assertState(helper, player, Blocks.AIR, Blocks.AIR, false, 64, 64, "wall undo");
        edit(helper, player, "redo", WALL);
        assertState(helper, player, WHITE_WOOL, Blocks.AIR, false, 44, 64, "wall redo");

        edit(helper, player, "roof", ROOF);
        assertState(helper, player, WHITE_WOOL, WHITE_WOOL, false, 19, 64, "roof");
        edit(helper, player, "undo", ROOF);
        assertState(helper, player, WHITE_WOOL, Blocks.AIR, false, 44, 64, "roof undo");
        edit(helper, player, "redo", ROOF);
        assertState(helper, player, WHITE_WOOL, WHITE_WOOL, false, 19, 64, "roof redo");

        edit(helper, player, "break", BREAK);
        assertState(helper, player, WHITE_WOOL, WHITE_WOOL, true, 20, 64, "break");
        // The returned wool is no longer ordinary stock. Undo must leave the hole,
        // the named stack and the history cursor untouched until we can repay it.
        var wool = player.getOffhandItem();
        helper.assertTrue(wool.is(WHITE_WOOL.asItem()) && wool.getCount() == 20, "Expected refund in offhand");
        wool.set(DataComponents.CUSTOM_NAME, Component.literal("Reserved"));
        var reserved = wool.copy();
        String refusal = BuildService.perform(player, "undo", helper.absolutePos(BREAK), Direction.NORTH);
        helper.assertTrue(refusal.startsWith("Missing 1 minecraft:white_wool"), "Unexpected undo result: " + refusal);
        helper.assertTrue(ItemStack.matches(reserved, player.getOffhandItem()), "Named wool changed during failed undo");
        assertState(helper, player, WHITE_WOOL, WHITE_WOOL, true, 20, 64, "unpaid undo");
        wool.remove(DataComponents.CUSTOM_NAME);
        edit(helper, player, "undo", BREAK);
        assertState(helper, player, WHITE_WOOL, WHITE_WOOL, false, 19, 64, "break undo");
        edit(helper, player, "redo", BREAK);
        assertState(helper, player, WHITE_WOOL, WHITE_WOOL, true, 20, 64, "break redo");
        edit(helper, player, "undo", BREAK);
        assertState(helper, player, WHITE_WOOL, WHITE_WOOL, false, 19, 64, "break restored");

        equip(helper, player, "paintbrush");
        ItemStack red = player.getInventory().getItem(9);
        player.getInventory().setItem(9, player.getOffhandItem());
        player.setItemInHand(InteractionHand.OFF_HAND, red);
        var preview = BrushService.dispatch(player,new Request("click",0,null,helper.absolutePos(WALL),Direction.SOUTH));
        helper.assertTrue(preview.blocks().size() == 20,"Paint preview should include exactly the wall");
        BrushService.dispatch(player,new Request("apply",preview.id(),null,null,null));
        assertState(helper, player, RED_WOOL, WHITE_WOOL, false, 39, 44, "paint");
        edit(helper, player, "undo", WALL);
        assertState(helper, player, WHITE_WOOL, WHITE_WOOL, false, 19, 64, "paint undo");
        edit(helper, player, "redo", WALL);
        assertState(helper, player, RED_WOOL, WHITE_WOOL, false, 39, 44, "paint redo");
    }

    private static void exerciseEdit(GameTestHelper helper, ServerPlayer player) {
        equip(helper, player, "mallet");
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(WHITE_WOOL.asItem(), 20));
        edit(helper, player, "wall", WALL);
        assertState(helper, player, WHITE_WOOL, Blocks.AIR, false, 0, 0, "edit setup");

        // The top row would return five wool. Only three fit, even though the named stack has space.
        var inventory = player.getInventory();
        var reserved = new ItemStack(WHITE_WOOL.asItem(), 5);
        reserved.set(DataComponents.CUSTOM_NAME, Component.literal("Reserved for the roof"));
        inventory.setItem(1, reserved.copy());
        for (int slot = 2; slot < 36; slot++) inventory.setItem(slot, new ItemStack(RED_WOOL.asItem(), 64));
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(WHITE_WOOL.asItem(), 61));
        var hit = helper.absolutePos(BREAK);
        ToolItem.setMode(player, "edit");
        var blocked = MalletService.preview(player, hit, Direction.SOUTH, "height", -1);
        helper.assertTrue(blocked.message().startsWith("No storage space for 2 minecraft:white_wool")
                        && blocked.stock().getOrDefault("minecraft:white_wool", 0) == 61,
                "Expected a two-item shortage without counting reserved wool: " + blocked);
        assertEditedWall(helper, player, reserved, 4, 34);
        var refusal = MalletService.use(player, hit, Direction.SOUTH);
        helper.assertTrue(refusal.equals(blocked.message()),
                "Expected refusal before a partial refund, got " + refusal);
        assertEditedWall(helper, player, reserved, 4, 34);
        helper.assertTrue(player.getOffhandItem().getCount() == 61, "Partial refund changed the offhand");

        inventory.setItem(9, ItemStack.EMPTY);
        ToolItem.setMode(player, "edit");
        var preview = MalletService.preview(player, hit, Direction.SOUTH, "height", -1);
        helper.assertTrue(preview.message().isBlank() && preview.removed().size() == 5
                        && preview.costs().equals(Map.of("minecraft:white_wool", -5)),
                "Wrong wall refund preview " + preview);
        for (int x = -2; x <= 2; x++)
            helper.assertTrue(preview.removed().contains(helper.absolutePos(WALL.offset(x, 3, 0))),
                    "Missing top row cell at offset " + x);
        assertEditedWall(helper, player, reserved, 4, 33);
        var result = MalletService.use(player, hit, Direction.SOUTH);
        helper.assertTrue("OK".equals(result), "Wall edit failed: " + result);
        assertEditedWall(helper, player, reserved, 3, 33);
        edit(helper, player, "undo", BREAK);
        assertEditedWall(helper, player, reserved, 4, 33);
        edit(helper, player, "redo", BREAK);
        assertEditedWall(helper, player, reserved, 3, 33);
    }

    private static void assertEditedWall(GameTestHelper helper, ServerPlayer player, ItemStack reserved,
                                         int height, int redStacks) {
        for (int x = -2; x <= 2; x++) for (int y = 0; y < 4; y++)
            helper.assertBlockPresent(y < height ? WHITE_WOOL : Blocks.AIR, WALL.offset(x, y, 0));
        var inventory = player.getInventory();
        helper.assertTrue(ItemStack.matches(reserved, inventory.getItem(1)), "Edit changed reserved wool");
        helper.assertTrue(inventory.countItem(WHITE_WOOL.asItem()) == 61 + reserved.getCount() + (4 - height) * 5
                        && inventory.countItem(RED_WOOL.asItem()) == redStacks * 64,
                "Wrong wool balance at wall height " + height);
        helper.assertEntityNotPresent(BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse("minecraft:item")));
    }

    private static final String COBBLE = "minecraft:cobblestone";
    private static final String STAIRS = COBBLE + "_stairs";
    private static final String SLAB = COBBLE + "_slab";
    private static final String POST = COBBLE + "_wall";
    private static final String RED = "minecraft:red_wool";

    private static Block block(String id) {
        return BuiltInRegistries.BLOCK.getValue(Identifier.parse(id));
    }

    private static BrushSettings depth(int mask) {
        return new BrushSettings("depth", "patches", List.of(COBBLE), false, 100, 3, 4, 42,
                100, mask, false, "", "", "");
    }

    private static void exerciseBrush(GameTestHelper helper, ServerPlayer player) {
        equip(helper, player, "mallet");
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(block(COBBLE).asItem(), 64));
        edit(helper, player, "wall", WALL);
        edit(helper, player, "roof", ROOF);
        equip(helper, player, "paintbrush");
        var inventory = player.getInventory();
        var reserved = new ItemStack(block(STAIRS).asItem(), 2);
        reserved.set(DataComponents.CUSTOM_NAME, Component.literal("Reserved for the porch"));
        inventory.setItem(1, reserved.copy());
        inventory.setItem(9, new ItemStack(block(STAIRS).asItem(), 11));
        inventory.setItem(10, new ItemStack(RED_WOOL.asItem(), 45));
        inventory.setItem(11, new ItemStack(block(SLAB).asItem()));
        inventory.setItem(12, new ItemStack(block(POST).asItem()));
        var test = new BrushCase(helper, player, reserved);
        var stock = Map.of(COBBLE, 19, STAIRS, 11, RED, 45, SLAB, 1, POST, 1);
        var eave = new BlockPos(2, 5, 6);
        var both = new HashMap<BlockPos, BlockState>();
        var pitch = new HashMap<BlockPos, BlockState>();
        for (int x = 2; x <= 6; x++) {
            for (int y = 1; y <= 4; y++) both.put(new BlockPos(x, y, 6), RED_WOOL.defaultBlockState());
            for (int z = 2; z <= 6; z++) {
                var pos = new BlockPos(x, 7 - Math.abs(x - 4), z);
                both.put(pos, RED_WOOL.defaultBlockState());
                // The ridge and exposed gable tips stay solid. Each slope faces uphill.
                if (x != 4 && z > 2 && z < 6) {
                    pitch.put(pos, block(STAIRS).defaultBlockState().setValue(StairBlock.HALF, Half.BOTTOM)
                            .setValue(StairBlock.FACING, x < 4 ? Direction.EAST : Direction.WEST));
                }
            }
        }
        var wall = test.aim("click", WALL, Direction.SOUTH);
        helper.assertTrue(wall.open() && !wall.creative(), "Expected a Survival editor on first click");
        test.checkCatalog(wall);
        var painted = test.change("update", wall, BrushSettings.defaults("paint", List.of(RED), 17));
        helper.assertTrue(painted.costs().equals(Map.of(RED, 20, COBBLE, -20)), "Selection leaked into the roof");
        var multiple = test.aim("add", eave, Direction.UP);
        test.refuse(painted, "Inspect the latest preview");
        test.roundTrip(multiple, both, stock, Map.of(RED, 45, COBBLE, -45));
        edit(helper, player, "undo", WALL);

        var roof = test.aim("click", eave, Direction.UP);
        var kept = test.change("keep", roof, depth(1));
        helper.assertTrue(kept.stock().equals(stock), "Named stairs counted as stock: " + kept.stock());
        test.refuse(kept, "Missing 1 " + STAIRS);
        test.checkStock(stock, "unpaid roof");
        for (var pos : both.keySet()) helper.assertBlockPresent(block(COBBLE), pos);

        // An intervening world edit must invalidate the preview, even outside its changed cells.
        inventory.setItem(9, new ItemStack(block(STAIRS).asItem(), 12));
        helper.setBlock(eave, RED_WOOL);
        test.refuse(kept, "Surface changed");
        helper.assertBlockPresent(RED_WOOL, eave);
        helper.setBlock(eave, block(COBBLE));
        test.change("cancel", kept, null);
        player.setItemInHand(InteractionHand.MAIN_HAND, player.getMainHandItem().copy());
        var restored = test.aim("click", eave, Direction.UP);
        helper.assertTrue(depth(1).equals(restored.settings()), "Copied brush lost the saved settings");
        test.roundTrip(restored, pitch, Map.of(COBBLE, 19, STAIRS, 12, RED, 45, SLAB, 1, POST, 1),
                Map.of(STAIRS, 12, COBBLE, -12));
        for (var pos : both.keySet()) if (!pitch.containsKey(pos)) helper.assertBlockPresent(block(COBBLE), pos);
        equip(helper, player, "paintbrush");
        var sampled = test.aim("sample", eave, Direction.UP);
        helper.assertTrue(depth(1).equals(sampled.settings()), "New brush failed to sample the redone piece");
        test.change("cancel", sampled, null);

        var slab = new BlockPos(7, 2, 2);
        helper.setBlock(slab, block(COBBLE));
        var floor = test.change("update", test.aim("click", slab, Direction.UP), depth(4));
        test.roundTrip(floor, Map.of(slab, block(SLAB).defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM)),
                Map.of(COBBLE, 31, RED, 45, SLAB, 1, POST, 1), Map.of(SLAB, 1, COBBLE, -1));

        var post = new BlockPos(1, 2, 2);
        helper.setBlock(post, block(COBBLE));
        helper.setBlock(post.north(), Blocks.STONE);
        var backed = test.change("update", test.aim("click", post, Direction.SOUTH), depth(2));
        var connected = block(POST).defaultBlockState().setValue(WallBlock.NORTH, WallSide.LOW)
                .setValue(WallBlock.UP, true);
        test.roundTrip(backed, Map.of(post, connected), Map.of(COBBLE, 32, RED, 45, POST, 1),
                Map.of(POST, 1, COBBLE, -1));
        helper.assertBlockPresent(Blocks.STONE, post.north());

        // Pressing J before aiming at the next surface returns to the original editable selection.
        var detail = new BlockPos(4, 2, 3);
        helper.setBlock(detail, block(COBBLE));
        var color = test.change("update", test.aim("click", detail, Direction.SOUTH),
                BrushSettings.defaults("paint", List.of(RED), 23));
        var pending = test.change("add", color, null);
        var reopened = test.change("edit", pending, null);
        helper.assertTrue(!pending.open() && reopened.open() && reopened.settings().equals(color.settings()),
                "Reopening the editor while adding a surface lost the original stroke");
        test.roundTrip(reopened, Map.of(detail, RED_WOOL.defaultBlockState()),
                Map.of(COBBLE, 33, RED, 45), Map.of(RED, 1, COBBLE, -1));

        // Cobblestone is available but replacing the soil would uproot the sapling.
        var soil = new BlockPos(6, 2, 4);
        var sapling = block("minecraft:oak_sapling");
        helper.setBlock(soil, Blocks.DIRT);
        helper.setBlock(soil.above(), sapling);
        BrushService.dispatch(player, new Request("single", 0, null, null, null));
        var refused = test.change("update", test.aim("click", soil, Direction.SOUTH),
                BrushSettings.defaults("single", List.of(COBBLE), 24));
        helper.assertTrue(refused.message().contains("supported plant"), "Expected support warning: " + refused.message());
        test.refuse(refused, "Inspect the latest preview");
        helper.assertBlockPresent(Blocks.DIRT, soil);
        helper.assertBlockPresent(sapling, soil.above());
        helper.assertTrue(inventory.countItem(Blocks.DIRT.asItem()) == 0 && inventory.countItem(sapling.asItem()) == 0,
                "Refused stroke returned the sapling or its soil");
        test.checkStock(Map.of(COBBLE, 34, RED, 44), "protected soil");
        test.change("cancel", refused, null);
    }

    private record BrushCase(GameTestHelper helper, ServerPlayer player, ItemStack reserved) {
        void checkCatalog(BrushPreview wall) {
            helper.assertTrue(Pigments.creativeOnly("minecraft:oak_log"), "Expected Creative-only oak logs");
            for (String id : Pigments.catalog(true)) {
                var material = block(id);
                var upright = WorkshopStates.decode(id);
                helper.assertTrue(upright == material.defaultBlockState() && WorkshopStates.encode(upright).equals(id),
                        "Incorrect default pigment state for " + id);
                // All axes of logs and other pillars must survive the same encoding used for history.
                for (var state : material.getStateDefinition().getPossibleStates()) {
                    helper.assertTrue(WorkshopStates.decode(WorkshopStates.encode(state)) == state,
                            "Lost orientation for " + state);
                }
                if (!Pigments.creativeOnly(id)) continue;
                try {
                    change("update", wall, BrushSettings.defaults("paint", List.of(id), 16));
                } catch (IllegalStateException expected) {
                    helper.assertTrue(("Unsupported material " + id).equals(expected.getMessage()),
                            "Unexpected Survival refusal for " + id + ": " + expected);
                    continue;
                }
                helper.fail("Survival accepted Creative-only paint " + id);
            }
        }

        BrushPreview aim(String action, BlockPos pos, Direction face) {
            return BrushService.dispatch(player, new Request(action, 0, null, helper.absolutePos(pos), face));
        }

        BrushPreview change(String action, BrushPreview preview, BrushSettings settings) {
            return BrushService.dispatch(player, new Request(action, preview.id(), settings, null, null));
        }

        void refuse(BrushPreview preview, String reason) {
            try {
                change("apply", preview, null);
            } catch (IllegalStateException expected) {
                helper.assertTrue(expected.getMessage().startsWith(reason), "Unexpected refusal: " + expected);
                return;
            }
            helper.fail("Expected refusal: " + reason);
        }

        void roundTrip(BrushPreview preview, Map<BlockPos, BlockState> changes,
                       Map<String, Integer> before, Map<String, Integer> costs) {
            helper.assertTrue(preview.message().isEmpty(), "Invalid preview: " + preview.message());
            helper.assertTrue(preview.costs().equals(costs), "Expected " + costs + ", got " + preview.costs());
            helper.assertTrue(preview.blocks().size() == changes.size(), "Wrong footprint: " + preview.blocks());
            changes.forEach((pos, state) -> {
                var p = helper.absolutePos(pos);
                var encoded = preview.blocks().get(new Point(p.getX(), p.getY(), p.getZ()));
                helper.assertTrue(encoded != null && WorkshopStates.decode(encoded) == state,
                        "Expected " + state + " at " + pos + ", got " + encoded);
                helper.assertBlockPresent(block(COBBLE), pos);
            });
            var after = new HashMap<>(before);
            costs.forEach((id, count) -> after.merge(id, -count, Integer::sum));
            checkStock(before, "preview");
            helper.assertTrue(change("apply", preview, null) == null, "Apply did not close the preview");
            checkWorld(changes, after, "apply");
            edit(helper, player, "undo", WALL);
            for (var pos : changes.keySet()) helper.assertBlockPresent(block(COBBLE), pos);
            checkStock(before, "undo");
            edit(helper, player, "redo", WALL);
            checkWorld(changes, after, "redo");
        }

        void checkWorld(Map<BlockPos, BlockState> changes, Map<String, Integer> stock, String step) {
            changes.forEach((pos, expected) -> {
                var actual = helper.getLevel().getBlockState(helper.absolutePos(pos));
                helper.assertTrue(actual == expected, step + " at " + pos + ": expected " + expected + ", got " + actual);
            });
            checkStock(stock, step);
        }

        void checkStock(Map<String, Integer> stock, String step) {
            var inventory = player.getInventory();
            helper.assertTrue(ItemStack.matches(reserved, inventory.getItem(1)), step + " changed reserved stairs");
            for (var id : List.of(COBBLE, STAIRS, SLAB, POST, RED)) {
                int expected = stock.getOrDefault(id, 0) + (id.equals(STAIRS) ? reserved.getCount() : 0);
                int actual = inventory.countItem(block(id).asItem());
                helper.assertTrue(actual == expected, step + " expected " + expected + " " + id + ", got " + actual);
            }
            helper.assertEntityNotPresent(BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse("minecraft:item")));
        }
    }

    private static void equip(GameTestHelper helper, ServerPlayer player, String tool) {
        var item = BuiltInRegistries.ITEM.getValue(id(tool));
        helper.assertTrue(item != null && item != Items.AIR, "Expected registered tool " + tool);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item));
    }

    private static void edit(GameTestHelper helper, ServerPlayer player, String action, BlockPos origin) {
        String result = BuildService.perform(player, action, helper.absolutePos(origin), Direction.NORTH);
        helper.assertTrue("OK".equals(result), action + " failed: " + result);
    }

    private static void assertState(GameTestHelper helper, ServerPlayer player, Block wall, Block roof,
                                    boolean wallHasHole, int whiteWool, int redWool, String operation) {
        for (int x = 1; x <= 7; x++) {
            for (int y = 1; y <= 8; y++) {
                for (int z = 1; z <= 7; z++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    boolean inWidth = x >= 2 && x <= 6;
                    Block expected = Blocks.AIR;
                    if (inWidth && y <= 4 && z == 6 && !(wallHasHole && pos.equals(BREAK))) {
                        expected = wall;
                    }
                    if (inWidth && y == 7 - Math.abs(x - 4) && z >= 2 && z <= 6) {
                        expected = roof;
                    }
                    helper.assertBlockPresent(expected, pos);
                }
            }
        }
        var inventory = player.getInventory();
        int actualWhite = inventory.countItem(WHITE_WOOL.asItem());
        int actualRed = inventory.countItem(RED_WOOL.asItem());
        helper.assertTrue(actualWhite == whiteWool && actualRed == redWool,
                operation + " should leave " + whiteWool + " white and " + redWool
                        + " red wool, got " + actualWhite + " white and " + actualRed + " red");
        helper.assertEntityNotPresent(BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse("minecraft:item")));
    }
    //?}
}
