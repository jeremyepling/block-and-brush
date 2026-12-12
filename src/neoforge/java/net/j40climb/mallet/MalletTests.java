package net.j40climb.mallet;

import net.neoforged.bus.api.IEventBus;
//? if >=26.1.2 {
import com.mojang.authlib.GameProfile;
import com.mojang.serialization.MapCodec;
import io.netty.channel.embedded.EmbeddedChannel;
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
import net.neoforged.neoforge.event.RegisterGameTestsEvent;

import java.util.Arrays;
import java.util.UUID;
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
                new SurvivalStructureHistory(new TestData<>(environment, id("edit_plot"), 100, 0, true)));
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(ToolItem.MOD_ID, path);
    }

    private static final class SurvivalStructureHistory extends GameTestInstance {
        private SurvivalStructureHistory(TestData<Holder<TestEnvironmentDefinition<?>>> testData) {
            super(testData);
        }

        @Override
        public void run(GameTestHelper helper) {
            // The vanilla mock hard-codes Creative even after setGameMode(SURVIVAL).
            var level = helper.getLevel();
            var players = level.getServer().getPlayerList();
            var profile = new GameProfile(UUID.randomUUID(), "workshop-builder");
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
                exerciseHistory(helper, player);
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
            return Component.literal("Mallet survival structure history");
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
        edit(helper, player, "paint", WALL);
        assertState(helper, player, RED_WOOL, WHITE_WOOL, false, 39, 44, "paint");
        edit(helper, player, "undo", WALL);
        assertState(helper, player, WHITE_WOOL, WHITE_WOOL, false, 19, 64, "paint undo");
        edit(helper, player, "redo", WALL);
        assertState(helper, player, RED_WOOL, WHITE_WOOL, false, 39, 44, "paint redo");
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
