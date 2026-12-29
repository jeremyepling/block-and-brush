package net.j40climb.mallet;

import net.neoforged.bus.api.IEventBus;
//? if >=26.1.2 {
import com.mojang.serialization.MapCodec;
import net.j40climb.mallet.BrushPackets.Request;
import net.j40climb.mallet.brush.BrushPreset;
import net.j40climb.mallet.brush.BrushPreview;
import net.j40climb.mallet.brush.BrushSettings;
import net.j40climb.mallet.brush.Pigments;
import net.j40climb.mallet.edit.Journal;
import net.j40climb.mallet.edit.Plan.Piece;
import net.j40climb.mallet.edit.Plan.Point;
import net.j40climb.mallet.edit.Plan.Role;
import net.j40climb.mallet.edit.Roof;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInstance;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.block.state.properties.WallSide;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
//?}
import java.util.Arrays;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;

public final class MalletTests {
    private MalletTests() {}

    public static void register(IEventBus bus) {
        String[] namespaces = System.getProperty("neoforge.enabledGameTestNamespaces", "").split(",");
        if (Arrays.asList(namespaces).contains(ToolItem.MOD_ID)) {
            //? if >=26.1.2 {
            bus.addListener(MalletTests::registerTests);
            //?} else {
            /*bus.addListener((RegisterGameTestsEvent event) -> event.register(LegacyGameTests.class));
            *///?}
        }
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
        StorageCases.tests().forEach((name, run) -> event.registerTest(id(name),
                new SurvivalTest(new TestData<>(environment, id("edit_plot"), 200, 0, true), name, run)));
        event.registerTest(id("survival_barrel_viewers"),
                new SurvivalTest(new TestData<>(environment, id("edit_plot"), 100, 0, true),
                        "barrel-viewers", BarrelViewerTests::run));
        event.registerTest(id("survival_chisel"),
                new SurvivalTest(new TestData<>(environment, id("edit_plot"), 100, 0, true),
                        "workshop-chisel", ChiselTests::run));
        event.registerTest(id("survival_creative_tools"),
                new SurvivalTest(new TestData<>(environment, id("edit_plot"), 100, 0, true),
                        "creative-tools", CreativeToolTests::run));
        event.registerTest(id("survival_material_freedom"),
                new SurvivalTest(new TestData<>(environment, id("edit_plot"), 100, 0, true),
                        "workshop-mixed", MaterialFreedomTests::run));
        event.registerTest(id("survival_structure_history"),
                new SurvivalTest(new TestData<>(environment, id("edit_plot"), 100, 0, true),
                        "workshop-builder", MalletTests::exerciseHistory));
        event.registerTest(id("survival_mallet_edit"),
                new SurvivalTest(new TestData<>(environment, id("edit_plot"), 100, 0, true),
                        "workshop-editor", MalletTests::exerciseEdit));
        event.registerTest(id("survival_mallet_fill"),
                new SurvivalTest(new TestData<>(environment, id("edit_plot"), 100, 0, true),
                        "workshop-fill", MalletTests::exerciseFill) {
                    // A normal test's barrier ceiling would give the open column a stopping block.
                    @Override public boolean skyAccess() { return true; }
                });
        event.registerTest(id("survival_mallet_move"),
                new SurvivalTest(new TestData<>(environment, id("edit_plot"), 100, 0, true),
                        "workshop-mover", MalletTests::exerciseMove));
        event.registerTest(id("survival_mallet_multiplayer"),
                new SurvivalTest(new TestData<>(environment, id("edit_plot"), 100, 0, true),
                        "workshop-alice", (helper, alice) -> SurvivalTest.withPlayer(helper, "workshop-bob",
                                PLAYER.east(2), (plot, bob) -> exerciseMultiplayer(plot, alice, bob))));
        event.registerTest(id("survival_brush_studio"),
                new SurvivalTest(new TestData<>(environment, id("edit_plot"), 100, 0, true),
                        "workshop-painter", MalletTests::exerciseBrush));
        event.registerTest(id("survival_brush_samples"),
                new SurvivalTest(new TestData<>(environment, id("edit_plot"), 100, 0, true),
                        "workshop-sample", MalletTests::exerciseSamples));
        event.registerTest(id("survival_mallet_neighbors"),
                new SurvivalTest(new TestData<>(environment, id("edit_plot"), 100, 0, true),
                        "workshop-cave", MalletTests::exerciseNeighbors));
        event.registerTest(id("survival_mallet_distance"),
                new SurvivalTest(new TestData<>(environment, id("edit_plot"), 100, 0, true),
                        "workshop-floor", MalletTests::exerciseDistance));
        event.registerTest(id("survival_mallet_confirm"),
                new SurvivalTest(new TestData<>(environment, id("edit_plot"), 100, 0, true),
                        "workshop-confirm", MalletTests::exerciseConfirmation));
        event.registerTest(id("survival_brush_refund"),
                new SurvivalTest(new TestData<>(environment, id("edit_plot"), 100, 0, true),
                        "workshop-refund", MalletTests::exerciseRefund));
        event.registerTest(id("survival_brush_upgrades"),
                new SurvivalTest(new TestData<>(environment, id("edit_plot"), 100, 0, true),
                        "workshop-craft", MalletTests::exerciseUpgrades));
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(ToolItem.MOD_ID, path);
    }

    private static class SurvivalTest extends GameTestInstance {
        private final String name;
        private final Consumer<GameTestHelper> scenario;

        private SurvivalTest(TestData<Holder<TestEnvironmentDefinition<?>>> testData,
                             String name, BiConsumer<GameTestHelper, ServerPlayer> scenario) {
            this(testData, name, helper -> {
                withPlayer(helper, name, PLAYER, scenario);
                helper.succeed();
            });
        }

        private SurvivalTest(TestData<Holder<TestEnvironmentDefinition<?>>> testData,
                             String name, Consumer<GameTestHelper> scenario) {
            super(testData);
            this.name = name;
            this.scenario = scenario;
        }

        @Override
        public void run(GameTestHelper helper) {
            scenario.accept(helper);
        }

        private static void withPlayer(GameTestHelper helper, String name, BlockPos stand,
                                       BiConsumer<GameTestHelper, ServerPlayer> scenario) {
            try (var fixture = SurvivalPlayer.join(helper, name, stand)) {
                scenario.accept(helper, fixture.player());
            }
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
        String refusal = BuildService.replay(player, false);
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
        // The embedded player has no client to receive a mode-switch preview.
        ToolItem.rememberMode(player, Tool.BRUSH, "paint");
        ItemStack red = player.getInventory().getItem(9);
        player.getInventory().setItem(9, player.getOffhandItem());
        player.setItemInHand(InteractionHand.OFF_HAND, red);
        // The inner wall is exposed, but the same-material gable has a roof row behind it.
        var preview = BrushService.dispatch(player, new Request("toggle", 0, null,
                helper.absolutePos(WALL), Direction.NORTH));
        helper.assertTrue(preview.settings().mode().equals("paint") && preview.settings().intensity() == 100
                        && preview.settings().mix().equals(List.of("minecraft:white_wool")) && preview.blocks().isEmpty(),
                "The connected face should sample the white wall despite red wool in the offhand: " + preview.settings());
        preview = BrushService.dispatch(player, new Request("update", preview.id(),
                BrushSettings.defaults("paint", List.of(RED), 17), null, null));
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
        selectFixtureMode(player, "edit");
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
        selectFixtureMode(player, "edit");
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

    private static void exerciseMultiplayer(GameTestHelper helper, ServerPlayer alice, ServerPlayer bob) {
        var level = helper.getLevel();
        helper.assertTrue(!alice.getUUID().equals(bob.getUUID()) && alice.getInventory() != bob.getInventory(),
                "Expected two independent players");
        equip(helper, alice, "mallet");
        equip(helper, bob, "mallet");
        alice.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(WHITE_WOOL.asItem(), 20));
        var reserved = new ItemStack(RED_WOOL.asItem(), 3);
        reserved.set(DataComponents.CUSTOM_NAME, Component.literal("Bob's reserve"));
        bob.getInventory().setItem(9, reserved.copy());
        helper.setBlock(WALL.below(), Blocks.STONE);
        malletClick(helper, alice, "wall", WALL.below(), Direction.UP, "hover", 0);
        var origin = helper.absolutePos(WALL);
        var piece = BuildService.engine(level).read(new BuildService.World(level, alice),
                new Point(origin.getX(), origin.getY(), origin.getZ())).piece();
        helper.assertTrue(piece != null && piece.role() == Role.WALL, "Expected a remembered wall");
        var wall = new SharedWall(helper, alice, bob, piece, reserved);
        wall.check("build", WALL, false);

        malletClick(helper, alice, "break", WALL, Direction.SOUTH, "hover", 0);
        wall.check("cut", WALL, true);
        malletClick(helper, bob, "edit", WALL.east(2), Direction.SOUTH, "forward", 1);
        wall.check("move", WALL.north(), true);

        // Keep the level and both players live, but discard the dimension's in-memory history and index.
        var file = BuildService.journal(level);
        var saved = file.load();
        wall.history(saved.timelines().get(alice.getUUID()), List.of("wall", "break"), List.of(), "Alice");
        wall.history(saved.timelines().get(bob.getUUID()), List.of("edit"), List.of(), "Bob");
        var before = BuildService.engine(level);
        BuildService.unloadForTest(level);
        helper.assertTrue(BuildService.engine(level) != before, "Block & Brush did not reopen the journal");
        wall.check("reload", WALL.north(), true);
        wall.undo(alice, 0);
        wall.check("Alice's refused undo", WALL.north(), true);
        helper.assertTrue(saved.equals(file.load()), "Refused undo changed the saved journal");
        wall.undo(bob, 1);
        wall.check("Bob's undo", WALL, true);
        wall.undo(alice, 1);
        wall.check("Alice's retry", WALL, false);
        var restored = file.load().timelines();
        wall.history(restored.get(alice.getUUID()), List.of("wall"), List.of("break"), "Alice");
        wall.history(restored.get(bob.getUUID()), List.of(), List.of("edit"), "Bob");
        wall.undo(alice, 1);
        exerciseRoofRace(helper, alice, bob);
    }

    private static void exerciseRoofRace(GameTestHelper helper, ServerPlayer alice, ServerPlayer bob) {
        var level = helper.getLevel();
        var engine = BuildService.engine(level);
        var world = new BuildService.World(level, alice);
        var hit = helper.absolutePos(BREAK);
        var center = new Point(hit.getX(), hit.getY(), hit.getZ());
        var first = center.offset(-1, -1, 0);
        var last = center.offset(1, -1, 0);
        var flat = new Roof(Roof.Style.FLAT, 0, 0, 0, 0);
        var plan = flat.preview(first, last, "minecraft:white_wool", Tool.Tier.BASIC, world::occupied).requirePlan();
        engine.apply(alice.getUUID(), alice.isCreative(), world,
                net.j40climb.mallet.storage.PlayerMaterials.resolve(alice), plan);
        var roof = engine.roofAt(world, center);
        helper.assertTrue(roof != null && engine.members(world, roof).size() == 3, "Expected a three-block flat roof");
        malletClick(helper, alice, "break", BREAK.east(), Direction.SOUTH, "hover", 0);
        helper.assertBlockPresent(Blocks.AIR, BREAK.east());

        selectFixtureMode(bob, "move");
        lockRoofMove(helper, bob, hit.west(), hit, 10);
        // Alice restores the third member outside Bob's box. Neither corner nor destination changes.
        edit(helper, alice, "undo", BREAK);
        helper.assertTrue(roof.equals(engine.roofAt(world, center.offset(1, 0, 0))), "Undo lost the original roof tag");
        var journal = BuildService.journal(level);
        var restored = journal.load();
        seen(bob, 12, BrushPackets.Action.BUILD);
        helper.assertTrue(restored.equals(journal.load()), "Stale Move split the restored roof");
        for (var pos : List.of(BREAK.west(), BREAK, BREAK.east())) {
            helper.assertBlockPresent(WHITE_WOOL, pos);
            helper.assertBlockPresent(Blocks.AIR, pos.above());
        }

        lockRoofMove(helper, bob, hit.west(), hit.east(), 13);
        seen(bob, 15, BrushPackets.Action.BUILD);
        for (var pos : List.of(BREAK.west(), BREAK, BREAK.east())) {
            helper.assertBlockPresent(Blocks.AIR, pos);
            helper.assertBlockPresent(WHITE_WOOL, pos.above());
        }
        var moved = engine.roofAt(world, center.offset(0, 1, 0));
        helper.assertTrue(moved != null && moved.id().equals(roof.id()) && engine.members(world, moved).size() == 3
                        && moved.roof().first().equals(first.offset(0, 1, 0))
                        && moved.roof().second().equals(last.offset(0, 1, 0)),
                "Retry must move the restored roof and both saved corners together");
        helper.assertTrue(alice.getInventory().countItem(WHITE_WOOL.asItem()) == 17
                        && bob.getInventory().countItem(WHITE_WOOL.asItem()) == 0, "Move changed either player's wool");
        editPaintedRoof(helper, alice, flat);
    }

    private static void editPaintedRoof(GameTestHelper helper, ServerPlayer player, Roof flat) {
        var middle = BREAK.above();
        var hit = helper.absolutePos(middle);
        var bamboo = "minecraft:bamboo_block";
        var horizontal = bamboo + "[axis=x]";
        var inventory = player.getInventory();
        var mallet = player.getMainHandItem();
        equip(helper, player, "paintbrush");
        inventory.setItem(10, new ItemStack(block(bamboo).asItem(), 6));
        player.lookAt(Anchor.EYES, Vec3.atCenterOf(hit).relative(Direction.SOUTH, .5));
        var stroke = BrushService.dispatch(player, new Request("click", 0, null, hit, Direction.SOUTH));
        var paint = BrushService.dispatch(player, new Request("update", stroke.id(),
                BrushSettings.defaults("paint", List.of(horizontal), 711), null, null));
        helper.assertTrue(paint.message().isEmpty() && paint.costs().equals(Map.of(bamboo, 3, "minecraft:white_wool", -3)),
                "Expected three horizontal bamboo blocks on the saved roof: " + paint);
        BrushService.dispatch(player, new Request("apply", paint.id(), null, null, null));
        helper.assertTrue(inventory.countItem(block(bamboo).asItem()) == 3 && inventory.countItem(WHITE_WOOL.asItem()) == 20,
                "Paint must spend three bamboo and refund three wool");

        player.setItemInHand(InteractionHand.MAIN_HAND, mallet);
        ToolItem.setMode(player, "roof");
        var ray = ToolTarget.pick(player);
        helper.assertTrue(ray != null && ray.getBlockPos().equals(hit) && ray.getDirection() == Direction.SOUTH,
                "Expected a clear ray to the painted roof");
        var hover = MalletService.offer(player, 20, hit, Direction.SOUTH, List.of(), ray.getLocation());
        helper.assertTrue(hover.mode().equals("edit") && flat.equals(hover.roof())
                        && Set.copyOf(hover.footprint()).equals(Set.of(hit.west(), hit, hit.east())),
                "Roof mode failed to recognize the painted roof: " + hover);
        seen(player, 20, BrushPackets.Action.DISPLAY);
        seen(player, 20, BrushPackets.Action.ANCHOR);
        var raised = MalletService.offer(player, 21, hit, Direction.SOUTH,
                List.of(new BrushPackets.Step("rise", 1)), ray.getLocation());
        helper.assertTrue(raised.message().isEmpty() && raised.costs().equals(Map.of(bamboo, 3))
                        && raised.placements().size() == 3 && raised.placements().values().stream().allMatch(horizontal::equals),
                "Expected a paid second layer of horizontal bamboo: " + raised);
        seen(player, 21, BrushPackets.Action.DISPLAY);
        seen(player, 21, BrushPackets.Action.BUILD);
        for (var pos : List.of(middle.west(), middle, middle.east())) {
            helper.assertTrue(helper.getBlockState(pos) == WorkshopStates.decode(horizontal)
                            && helper.getBlockState(pos.above()) == WorkshopStates.decode(horizontal),
                    "Roof edit lost horizontal bamboo at " + pos);
        }
        helper.assertTrue(inventory.countItem(block(bamboo).asItem()) == 0 && inventory.countItem(WHITE_WOOL.asItem()) == 20,
                "Roof edit must spend the remaining three bamboo");
    }

    private static void lockRoofMove(GameTestHelper helper, ServerPlayer player, BlockPos first, BlockPos last, long id) {
        for (var corner : List.of(first, last)) {
            player.lookAt(Anchor.EYES, Vec3.atCenterOf(corner).relative(Direction.SOUTH, .5));
            var ray = ToolTarget.pick(player);
            helper.assertTrue(ray != null && ray.getBlockPos().equals(corner) && ray.getDirection() == Direction.SOUTH,
                    "Expected a clear ray to roof corner " + corner);
            MalletService.offer(player, id, corner, Direction.SOUTH, List.of(), ray.getLocation());
            helper.assertTrue(MalletService.accept(player, id), "Missing Move corner " + corner);
            seen(player, id, corner.equals(first) ? BrushPackets.Action.POINT : BrushPackets.Action.ANCHOR);
            id++;
        }
        var preview = MalletService.offer(player, id, last, Direction.SOUTH, List.of(new BrushPackets.Step("moveY", 1)),
                Vec3.atCenterOf(last).relative(Direction.SOUTH, .5));
        helper.assertTrue(preview.message().isEmpty() && preview.selected().size() == last.getX() - first.getX() + 1
                        && preview.footprint().contains(last.above()) && preview.costs().isEmpty()
                        && MalletService.accept(player, id), "Invalid upward Move: " + preview);
    }

    private static void malletClick(GameTestHelper helper, ServerPlayer player, String mode, BlockPos target,
                                    Direction face, String axis, int steps) {
        selectFixtureMode(player, mode);
        var hit = helper.absolutePos(target);
        player.lookAt(Anchor.EYES, Vec3.atCenterOf(hit).relative(face, 0.5));
        var preview = MalletService.preview(player, hit, face, axis, steps);
        helper.assertTrue(preview.message().isEmpty(), mode + " preview failed: " + preview.message());
        var result = MalletService.click(player, hit, face);
        helper.assertTrue("OK".equals(result), mode + " click failed: " + result);
    }

    private record SharedWall(GameTestHelper helper, ServerPlayer alice, ServerPlayer bob,
                              Piece piece, ItemStack reserved) {
        void undo(ServerPlayer player, int expected) {
            var results = new ArrayList<Integer>();
            var source = player.createCommandSourceStack().withCallback((success, value) ->
                    results.add(success ? value : -1));
            helper.getLevel().getServer().getCommands().performPrefixedCommand(source, "mallet undo");
            helper.assertTrue(results.equals(List.of(expected)),
                    player.getName().getString() + " expected /mallet undo result " + expected + ", got " + results);
        }

        void check(String step, BlockPos base, boolean cut) {
            var expected = new HashSet<Point>();
            for (int x = 1; x <= 7; x++) for (int y = 1; y <= 5; y++) for (int z = 1; z <= 7; z++) {
                var pos = new BlockPos(x, y, z);
                int dx = Math.abs(x - base.getX());
                boolean present = z == base.getZ() && dx <= 2 && y <= 4 && !(cut && dx == 0 && y == base.getY());
                helper.assertBlockPresent(present ? WHITE_WOOL : Blocks.AIR, pos);
                if (present) {
                    var p = helper.absolutePos(pos);
                    expected.add(new Point(p.getX(), p.getY(), p.getZ()));
                }
            }
            var level = helper.getLevel();
            for (var player : List.of(alice, bob)) {
                var world = new BuildService.World(level, player);
                var members = BuildService.engine(level).members(world, piece);
                helper.assertTrue(Set.copyOf(members).equals(expected),
                        step + " wrong wall for " + player.getName().getString() + ": " + members);
            }
            var journal = BuildService.journal(level).load();
            var saved = journal.members().stream().filter(m -> piece.equals(m.cell().piece()))
                    .map(Journal.Member::point).toList();
            helper.assertTrue(saved.size() == expected.size() && Set.copyOf(saved).equals(expected),
                    step + " wrong saved piece: " + saved);
            int a = alice.getInventory().countItem(WHITE_WOOL.asItem());
            int b = bob.getInventory().countItem(WHITE_WOOL.asItem());
            helper.assertTrue(a == (cut ? 1 : 0) && b == 0, step + " white wool: Alice " + a + ", Bob " + b);
            helper.assertTrue(ItemStack.matches(reserved, bob.getInventory().getItem(9))
                            && bob.getInventory().countItem(RED_WOOL.asItem()) == reserved.getCount()
                            && alice.getInventory().countItem(RED_WOOL.asItem()) == 0,
                    step + " changed Bob's reserved wool");
            helper.assertEntityNotPresent(BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse("minecraft:item")));
        }

        void history(Journal.Timeline actual, List<String> undo, List<String> redo, String owner) {
            helper.assertTrue(actual != null
                            && actual.undo().stream().map(e -> e.plan().operation()).toList().equals(undo)
                            && actual.redo().stream().map(e -> e.plan().operation()).toList().equals(redo),
                    owner + " has incorrect saved history: " + actual);
        }
    }

    private static void exerciseNeighbors(GameTestHelper helper, ServerPlayer player) {
        equip(helper, player, "mallet");
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(WHITE_WOOL.asItem(), 2));
        helper.setBlock(WALL.below(), Blocks.STONE);
        helper.setBlock(WALL, Blocks.SAND);
        helper.setBlock(BREAK.east(), Blocks.GLASS);
        helper.setBlock(BREAK, Blocks.CAVE_AIR);
        helper.assertBlockPresent(Blocks.CAVE_AIR, BREAK);
        selectFixtureMode(player, "floor");
        var support = helper.absolutePos(BREAK.below());
        MalletService.preview(player, support, Direction.UP, "width", -4);
        var floor = MalletService.preview(player, support, Direction.UP, "height", -4);
        var cell = helper.absolutePos(BREAK);
        helper.assertTrue(floor.message().isEmpty() && floor.footprint().equals(List.of(cell)),
                "Expected a one-cell Floor: " + floor);
        helper.assertTrue("OK".equals(MalletService.use(player, support, Direction.UP)), "Could not fill cave air");
        for (var action : List.of("place", "undo", "redo")) {
            if (!action.equals("place")) edit(helper, player, action, BREAK);
            boolean empty = action.equals("undo");
            helper.assertBlockPresent(empty ? Blocks.AIR : WHITE_WOOL, BREAK);
            helper.assertBlockPresent(Blocks.SAND, WALL);
            helper.assertBlockPresent(Blocks.GLASS, BREAK.east());
            helper.assertTrue(player.getInventory().countItem(WHITE_WOOL.asItem()) == (empty ? 2 : 1),
                    "Wrong wool balance after " + action);
        }
        helper.setBlock(BREAK.above(), Blocks.SAND);
        ToolItem.setMode(player, "break");
        var hit = helper.absolutePos(BREAK);
        var blocked = MalletService.preview(player, hit, Direction.SOUTH, "hover", 0);
        helper.assertTrue(!blocked.message().isEmpty() && blocked.blocked().contains(hit)
                        && blocked.message().equals(MalletService.use(player, hit, Direction.SOUTH)),
                "Breaking the support under sand should be blocked: " + blocked);
        helper.assertBlockPresent(Blocks.SAND, BREAK.above());
        helper.assertBlockPresent(WHITE_WOOL, BREAK);
        helper.assertTrue(player.getInventory().countItem(WHITE_WOOL.asItem()) == 1, "Refunded a protected support");
        helper.assertEntityNotPresent(BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse("minecraft:item")));
    }

    private static void exerciseDistance(GameTestHelper helper, ServerPlayer player) {
        equip(helper, player, "mallet");
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(WHITE_WOOL.asItem(), 25));
        helper.setBlock(WALL.below(), Blocks.STONE);
        var anchor = helper.absolutePos(WALL);
        var stand = anchor.south(29);
        helper.getLevel().getChunkAt(stand);
        player.snapTo(stand, 180, 0);
        helper.assertTrue(ToolTarget.nearby(player, anchor) && !ToolTarget.nearby(player, anchor.north(4)),
                "Fifth row needs to lie outside the per-block distance check");
        selectFixtureMode(player, "floor");
        var floor = MalletService.preview(player, anchor.below(), Direction.UP, "height", -1);
        helper.assertTrue(floor.message().isEmpty() && floor.footprint().size() == 20
                        && "OK".equals(MalletService.use(player, anchor.below(), Direction.UP)),
                "Could not place a four-row floor: " + floor);
        checkFloor(helper, player, 4);
        selectFixtureMode(player, "edit");
        var extension = MalletService.preview(player, anchor, Direction.SOUTH, "height", 1);
        helper.assertTrue(extension.message().isEmpty() && extension.footprint().size() == 25
                        && extension.costs().equals(Map.of("minecraft:white_wool", 5)),
                "Unreachable new row on reachable floor: " + extension);
        checkFloor(helper, player, 4);
        String result = MalletService.use(player, anchor, Direction.SOUTH);
        helper.assertTrue("OK".equals(result), "Distant extension failed: " + result);
        checkFloor(helper, player, 5);
        player.snapTo(stand.above(40), 180, 0);
        helper.assertTrue(!ToolTarget.nearby(player, anchor) && helper.getLevel().hasChunkAt(anchor),
                "Replay needs a loaded floor with even its nearest row out of reach");
        edit(helper, player, "undo", WALL);
        checkFloor(helper, player, 4);
        edit(helper, player, "redo", WALL);
        checkFloor(helper, player, 5);
    }

    private static void checkFloor(GameTestHelper helper, ServerPlayer player, int depth) {
        for (int x = -2; x <= 2; x++) for (int z = 0; z <= 5; z++)
            helper.assertBlockPresent(z < depth ? WHITE_WOOL : Blocks.AIR, WALL.offset(x, 0, -z));
        helper.assertTrue(player.getInventory().countItem(WHITE_WOOL.asItem()) == 25 - 5 * depth,
                "Wrong wool balance for floor depth " + depth);
        helper.assertEntityNotPresent(BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse("minecraft:item")));
    }

    private static void exerciseFill(GameTestHelper helper, ServerPlayer player) {
        equip(helper, player, "mallet");
        selectFixtureMode(player, "extrude");
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(WHITE_WOOL.asItem(), 5));
        var reserve = new ItemStack(WHITE_WOOL.asItem(), 2);
        reserve.set(DataComponents.CUSTOM_NAME, Component.literal("Reserved"));
        player.getInventory().setItem(9, reserve.copy());

        for (var source : List.of(WALL.west(), WALL, WALL.east())) helper.setBlock(source, WHITE_WOOL);
        helper.setBlock(WALL.above(2), Blocks.GLASS);
        var stop = WALL.west().above(3);
        helper.setBlock(stop, Blocks.STONE);
        var hit = helper.absolutePos(WALL);
        player.lookAt(Anchor.EYES, Vec3.atCenterOf(hit).relative(Direction.UP, .5));
        selectFill(helper, player, hit, 1);
        checkFill(helper, player, reserve, false, Blocks.STONE);

        // Only the off-aim stop changes. Neither the clicked support nor any planned write has changed.
        helper.setBlock(stop, Blocks.AIR);
        var refusal = MalletService.click(player, hit, Direction.UP);
        helper.assertTrue(refusal.startsWith("Fill boundary changed"), "Expected stale obstacle, got " + refusal);
        checkFill(helper, player, reserve, false, Blocks.AIR);
        var journal = BuildService.journal(helper.getLevel());
        helper.assertTrue(!journal.load().timelines().containsKey(player.getUUID()), "Refused extrusion wrote history");

        helper.setBlock(stop, Blocks.STONE);
        selectFill(helper, player, hit, 3);
        var result = MalletService.click(player, hit, Direction.UP);
        helper.assertTrue("OK".equals(result), "Obstacle retry failed: " + result);
        checkFill(helper, player, reserve, true, Blocks.STONE);
        var timeline = journal.load().timelines().get(player.getUUID());
        helper.assertTrue(timeline != null && timeline.undo().size() == 1 && timeline.redo().isEmpty()
                        && timeline.top(false).plan().operation().equals("extrude")
                        && timeline.top(false).plan().changes().size() == 3,
                "Expected one three-block extrusion, got " + timeline);
        edit(helper, player, "undo", WALL);
        checkFill(helper, player, reserve, false, Blocks.STONE);
        edit(helper, player, "redo", WALL);
        checkFill(helper, player, reserve, true, Blocks.STONE);
        edit(helper, player, "undo", WALL);
        checkFill(helper, player, reserve, false, Blocks.STONE);
        extrudeIntoSky(helper, player, reserve, hit);
    }

    private static void extrudeIntoSky(GameTestHelper helper, ServerPlayer player, ItemStack reserve, BlockPos hit) {
        net.neoforged.neoforge.network.registration.NetworkRegistry.onMinecraftRegister(
                player.connection.getConnection(), Set.of(BrushPackets.Ghost.TYPE.id()));
        var ray = ToolTarget.pick(player);
        helper.assertTrue(ray != null && ray.getBlockPos().equals(hit) && ray.getDirection() == Direction.UP,
                "Expected the original wool face before looking away");
        MalletService.offer(player, 5, hit, Direction.UP, List.of(), ray.getLocation());
        helper.assertTrue(MalletService.accept(player, 5), "Missing Extrude selection");
        seen(player, 5, BrushPackets.Action.SELECT);
        player.lookAt(Anchor.EYES, player.getEyePosition().add(0, 10, 0));
        helper.assertTrue(ToolTarget.pick(player) == null, "Expected unobstructed sky");
        MalletService.packet(player, new BrushPackets.Adjust(6, hit, Direction.UP,
                List.of(new BrushPackets.Step("stop", ExtrudeStop.MANUAL.choice()), new BrushPackets.Step("height", 1)), 5));
        helper.assertTrue(MalletService.accept(player, 6), "No fixed Extrude preview in open sky");
        checkFill(helper, player, reserve, false, Blocks.STONE);

        // Change the offhand after DISPLAY. Do not ask for another preview or aim back at the face.
        var inventory = player.getInventory();
        var white = player.getOffhandItem();
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(RED_WOOL.asItem(), 3));
        inventory.setItem(10, white);
        ToolItem.tick(player);
        seen(player, 6, BrushPackets.Action.BUILD);
        seen(player, 6, BrushPackets.Action.BUILD);
        for (var source : List.of(WALL.west(), WALL, WALL.east())) helper.assertBlockPresent(WHITE_WOOL, source.above());
        helper.assertBlockPresent(Blocks.AIR, WALL.west().above(2));
        helper.assertTrue(inventory.countItem(WHITE_WOOL.asItem()) == 2 + reserve.getCount()
                        && ItemStack.matches(reserve, inventory.getItem(9))
                        && ItemStack.matches(new ItemStack(RED_WOOL.asItem(), 3), player.getOffhandItem()),
                "Fixed Extrude should spend exactly three ordinary white wool");
        edit(helper, player, "undo", WALL);
        for (var source : List.of(WALL.west(), WALL, WALL.east())) {
            helper.assertBlockPresent(WHITE_WOOL, source);
            helper.assertBlockPresent(Blocks.AIR, source.above());
        }
        helper.assertTrue(inventory.countItem(WHITE_WOOL.asItem()) == 5 + reserve.getCount()
                        && ItemStack.matches(reserve, inventory.getItem(9))
                        && ItemStack.matches(new ItemStack(RED_WOOL.asItem(), 3), player.getOffhandItem()),
                "Undo did not restore the white wool while preserving the new offhand");
        helper.assertEntityNotPresent(BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse("minecraft:item")));
    }

    private static void selectFill(GameTestHelper helper, ServerPlayer player, BlockPos hit, long id) {
        var ray = ToolTarget.pick(player);
        helper.assertTrue(ray != null && ray.getBlockPos().equals(hit) && ray.getDirection() == Direction.UP,
                "Expected the top face of the middle wool block");
        // Supply the server ray directly. The embedded player has no client to receive a ghost packet.
        var hover = MalletService.offer(player, id, hit, Direction.UP, List.of(), ray.getLocation());
        var sources = Set.of(hit.west(), hit, hit.east());
        helper.assertTrue(hover.stop() == ExtrudeStop.OBSTACLE && hover.selected().isEmpty() && Set.copyOf(hover.candidate()).equals(sources)
                        && MalletService.accept(player, id), "Expected a fresh Extrude selection: " + hover);
        MalletService.packet(player, new BrushPackets.Seen(id, BrushPackets.Action.SELECT));
        var preview = MalletService.preview(player, hit, Direction.UP, "stop", 2);
        helper.assertTrue(preview.mode().equals("extrude") && preview.stop() == ExtrudeStop.OBSTACLE
                        && preview.message().isEmpty()
                        && Set.copyOf(preview.selected()).equals(sources)
                        && preview.arrows().equals(Map.of(hit, Direction.UP))
                        && preview.extension().equals(List.of(hit.east()))
                        && Set.copyOf(preview.footprint()).equals(Set.of(hit.above(), hit.west().above(), hit.west().above(2)))
                        && preview.costs().equals(Map.of("minecraft:white_wool", 3))
                        && preview.stock().equals(Map.of("minecraft:white_wool", 5)),
                "Expected Obstacle to fill one short gap and one long gap and skip the open column: " + preview);
    }

    private static void checkFill(GameTestHelper helper, ServerPlayer player, ItemStack reserve,
                                  boolean filled, Block westStop) {
        for (var source : List.of(WALL.west(), WALL, WALL.east())) helper.assertBlockPresent(WHITE_WOOL, source);
        var gap = filled ? WHITE_WOOL : Blocks.AIR;
        helper.assertBlockPresent(gap, WALL.above());
        helper.assertBlockPresent(gap, WALL.west().above());
        helper.assertBlockPresent(gap, WALL.west().above(2));
        helper.assertBlockPresent(Blocks.GLASS, WALL.above(2));
        helper.assertBlockPresent(westStop, WALL.west().above(3));
        helper.assertBlockPresent(Blocks.AIR, WALL.above(3));
        helper.assertBlockPresent(Blocks.AIR, WALL.west().above(4));
        for (int y = 1; y <= 7; y++) helper.assertBlockPresent(Blocks.AIR, WALL.east().above(y));
        int ordinary = filled ? 2 : 5;
        helper.assertTrue(ItemStack.matches(reserve, player.getInventory().getItem(9))
                        && ItemStack.matches(new ItemStack(WHITE_WOOL.asItem(), ordinary), player.getOffhandItem())
                        && player.getInventory().countItem(WHITE_WOOL.asItem()) == ordinary + reserve.getCount(),
                "Expected " + ordinary + " ordinary wool and the intact named reserve");
        helper.assertEntityNotPresent(BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse("minecraft:item")));
    }

    private static void exerciseMove(GameTestHelper helper, ServerPlayer player) {
        equip(helper, player, "mallet");
        selectFixtureMode(player, "wall");
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(WHITE_WOOL.asItem(), 20));
        helper.setBlock(WALL.below(), Blocks.STONE);
        var hit = helper.absolutePos(WALL.below());
        player.lookAt(Anchor.EYES, Vec3.atCenterOf(hit).relative(Direction.UP, .5));
        // Facing north, +1 moves the entire preview away from the player, leaving the anchor empty.
        var preview = MalletService.preview(player, hit, Direction.UP, "forward", 1);
        var wool = Map.of("minecraft:white_wool", 20);
        helper.assertTrue(preview.message().isEmpty() && preview.moveZ() == -1 && preview.footprint().size() == 20
                        && preview.costs().equals(wool) && preview.stock().equals(wool), "Wrong moved wall: " + preview);
        for (int x = -2; x <= 2; x++) for (int y = 0; y < 4; y++) {
            var destination = helper.absolutePos(WALL.offset(x, y, -1));
            helper.assertTrue(preview.footprint().contains(destination), "Moved preview missed " + destination);
        }
        assertState(helper, player, Blocks.AIR, Blocks.AIR, false, 20, 0, "move preview");

        // Change a destination cell after confirmation without changing the ray or refreshing the plan.
        var obstacle = WALL.north().east(2).above(3);
        helper.setBlock(obstacle, Blocks.STONE);
        var refusal = MalletService.click(player, hit, Direction.UP);
        helper.assertTrue(refusal.startsWith("Block or structure changed"), "Expected stale destination: " + refusal);
        helper.assertBlockPresent(Blocks.STONE, obstacle);
        helper.setBlock(obstacle, Blocks.AIR);
        assertState(helper, player, Blocks.AIR, Blocks.AIR, false, 20, 0, "refused move");

        var retry = MalletService.preview(player, hit, Direction.UP, "hover", 0);
        helper.assertTrue(retry.message().isEmpty() && retry.footprint().size() == 20
                        && retry.footprint().containsAll(preview.footprint())
                        && retry.costs().equals(wool), "Lost the shifted draft: " + retry);
        var result = MalletService.click(player, hit, Direction.UP);
        helper.assertTrue("OK".equals(result), "Shifted placement failed: " + result);
        for (int x = -2; x <= 2; x++) for (int y = 0; y < 4; y++) {
            helper.assertBlockPresent(Blocks.AIR, WALL.offset(x, y, 0));
            helper.assertBlockPresent(WHITE_WOOL, WALL.offset(x, y, -1));
        }
        helper.assertTrue(player.getInventory().countItem(WHITE_WOOL.asItem()) == 0, "Expected a 20-wool debit");
        helper.assertEntityNotPresent(BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse("minecraft:item")));
        edit(helper, player, "undo", WALL);
        assertState(helper, player, Blocks.AIR, Blocks.AIR, false, 20, 0, "undo moved wall");
    }

    private static void exerciseConfirmation(GameTestHelper helper, ServerPlayer player) {
        equip(helper, player, "mallet");
        selectFixtureMode(player, "wall");
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(WHITE_WOOL.asItem(), 40));
        helper.setBlock(WALL.below(), Blocks.STONE);
        helper.setBlock(WALL.north(3).below(), Blocks.STONE);
        var a = helper.absolutePos(WALL.below());
        var b = a.north(3);
        var up = Direction.UP;
        MalletService.offer(player, 1, a, up, List.of());
        MalletService.offer(player, 2, b, up, List.of());
        helper.assertTrue(!MalletService.accept(player, 1) && !"OK".equals(MalletService.use(player, b, up)),
                "Stale acknowledgement authorized an unseen wall");
        MalletService.offer(player, 3, a, up, List.of());
        helper.assertTrue(MalletService.accept(player, 3) && !"OK".equals(MalletService.use(player, b, up))
                        && !"OK".equals(MalletService.use(player, a, up)),
                "Clicking the other wall must discard the accepted preview");
        var full = MalletService.offer(player, 4, b, up, List.of());
        helper.assertTrue(full.footprint().size() == 20 && MalletService.accept(player, 4), "Missing full wall");
        MalletService.offer(player, 5, b, up, List.of(new BrushPackets.Step("width", -2)));
        helper.assertTrue(!"OK".equals(MalletService.use(player, b, up)), "An adjustment reused a stale preview");
        assertState(helper, player, Blocks.AIR, Blocks.AIR, false, 40, 0, "stale clicks");
        var narrow = MalletService.offer(player, 6, b, up, List.of());
        // Same ID, position and face, but delivered after leaving the originating level.
        var other = Identifier.parse("minecraft:the_nether");
        BrushNetwork.receive(player, new BrushPackets.Scoped<>(BrushPackets.Seen.TYPE, other, new BrushPackets.Seen(6)));
        helper.assertTrue(narrow.footprint().size() == 12 && MalletService.accept(player, 6),
                "A foreign acknowledgement consumed our offer");
        BrushNetwork.receive(player, new BrushPackets.Scoped<>(BrushPackets.Seen.TYPE, other, new BrushPackets.Seen(0)));
        BrushNetwork.receive(player, new BrushPackets.Scoped<>(BrushPackets.Adjust.TYPE, other,
                new BrushPackets.Adjust(7, b, up, List.of(new BrushPackets.Step("width", 2)))));
        helper.assertTrue("OK".equals(MalletService.use(player, b, up)) && !MalletService.accept(player, 6),
                "Expected one accepted three-column wall: " + narrow);
        for (int x = -2; x <= 2; x++) for (int y = 0; y < 4; y++) {
            helper.assertBlockPresent(Blocks.AIR, WALL.offset(x, y, 0));
            helper.assertBlockPresent(Math.abs(x) <= 1 ? WHITE_WOOL : Blocks.AIR, WALL.offset(x, y, -3));
        }
        helper.assertTrue(player.getInventory().countItem(WHITE_WOOL.asItem()) == 28, "Charged for the wrong wall");

        // The mock connection needs only the server's preview payload for real Adjust routing.
        net.neoforged.neoforge.network.registration.NetworkRegistry.onMinecraftRegister(
                player.connection.getConnection(), Set.of(BrushPackets.Ghost.TYPE.id()));
        selectFixtureMode(player, "circle");
        var mallet = player.getMainHandItem();
        lockSmallCircle(helper, player, a, 8);
        equip(helper, player, "sculptors_chisel");
        MalletService.tick(player);
        player.setItemInHand(InteractionHand.MAIN_HAND, mallet);
        // No release, mode change or reset. An old anchor silently swallows the next unanchored Adjust.
        helper.setBlock(WALL.east(2).below(), Blocks.STONE);
        lockSmallCircle(helper, player, a.east(2), 10);
        seen(player, 11, BrushPackets.Action.BUILD);
        for (var pos : List.of(WALL.east(), WALL.east(3), WALL.east(2).north(), WALL.east(2).south()))
            helper.assertBlockPresent(WHITE_WOOL, pos);
        helper.assertBlockPresent(Blocks.AIR, WALL.west());
        helper.assertTrue(player.getInventory().countItem(WHITE_WOOL.asItem()) == 24,
                "Expected only the new four-block circle to charge");
    }

    private static void seen(ServerPlayer player, long id, BrushPackets.Action action) {
        BrushNetwork.receive(player, BrushPackets.in(player.level(), BrushPackets.Seen.TYPE, new BrushPackets.Seen(id, action)));
    }

    private static void lockSmallCircle(GameTestHelper helper, ServerPlayer player, BlockPos hit, long id) {
        player.lookAt(Anchor.EYES, Vec3.atCenterOf(hit).relative(Direction.UP, .5));
        BrushNetwork.receive(player, BrushPackets.in(player.level(), BrushPackets.Adjust.TYPE,
                new BrushPackets.Adjust(id, hit, Direction.UP, List.of())));
        helper.assertTrue(MalletService.accept(player, id), "Missing fresh Circle offer at " + hit);
        seen(player, id, BrushPackets.Action.ANCHOR);
        BrushNetwork.receive(player, BrushPackets.in(player.level(), BrushPackets.Adjust.TYPE,
                new BrushPackets.Adjust(id + 1, hit, Direction.UP, List.of(new BrushPackets.Step("radius", -1)), id)));
        helper.assertTrue(MalletService.accept(player, id + 1), "Expected a locked Circle at " + hit);
    }

    private static final String COBBLE = "minecraft:cobblestone";
    private static final String STAIRS = COBBLE + "_stairs";
    private static final String SLAB = COBBLE + "_slab";
    private static final String POST = COBBLE + "_wall";
    private static final String RED = "minecraft:red_wool";

    private static Block block(String id) {
        return BuiltInRegistries.BLOCK.getValue(Identifier.parse(id));
    }

    private static void exerciseSamples(GameTestHelper helper, ServerPlayer player) {
        equip(helper, player, "paintbrush");
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(RED_WOOL.asItem()));
        var test = new BrushCase(helper, player, ItemStack.EMPTY);
        var white = "minecraft:white_wool";
        var blue = "minecraft:blue_wool";
        var column = BREAK.west(2);
        var stone = BREAK.east(2);
        helper.setBlock(BREAK, WHITE_WOOL);
        helper.setBlock(BREAK.above(), WHITE_WOOL);
        helper.setBlock(column, block(blue));
        helper.setBlock(stone, block(COBBLE));

        var preset = BrushSettings.defaults("texture", List.of("minecraft:oak_planks"), 937);
        BrushMemory.save(player.getMainHandItem(), preset);
        var first = test.aim("toggle", BREAK, Direction.SOUTH);
        helper.assertTrue(first.settings().mix().size() == 5 && first.settings().mix().getFirst().equals(white),
                "New stroke used the saved oak or red offhand: " + first);
        // Keep the painted red endpoint on top so both the side and top face can be sampled later.
        var gradient = new BrushSettings("gradient", "vertical", List.of(white, RED), false, 100, 3, 4, 348,
                new BrushSettings.Tuning(70, 1, 1, true));
        var paint = test.change("update", first, gradient);
        helper.assertTrue(paint.costs().equals(Map.of(RED, 1, white, -1)), "Expected one red endpoint: " + paint);
        test.change("apply", paint, null);
        helper.assertBlockPresent(WHITE_WOOL, BREAK);
        helper.assertBlockPresent(RED_WOOL, BREAK.above());

        var other = test.aim("toggle", column, Direction.SOUTH);
        helper.assertTrue(other.settings().mix().getFirst().equals(blue), "Carried the last mix to blue: " + other);
        var added = test.aim("toggle", stone, Direction.SOUTH);
        helper.assertTrue(BrushService.outline(player).size() == 2 && other.settings().equals(added.settings()),
                "Adding cobblestone changed the blue sample: " + added);
        var removed = test.aim("toggle", column, Direction.SOUTH);
        helper.assertTrue(BrushService.outline(player).equals(List.of(helper.absolutePos(stone)))
                        && other.settings().equals(removed.settings()), "Removing the original surface resampled");
        test.change("cancel", removed, null);

        // Keep the painted red endpoint as evidence of the author's gradient across the manual edit.
        var endpoint = BREAK.above();
        helper.setBlock(BREAK, block(blue));
        helper.assertTrue(player.getOffhandItem().isEmpty(), "Expected the gradient to consume the only red wool");
        var recovered = test.aim("toggle", endpoint, Direction.SOUTH);
        helper.assertTrue(recovered.settings().equals(gradient) && !recovered.open()
                        && recovered.blocks().isEmpty() && recovered.costs().isEmpty() && recovered.message().isEmpty()
                        && Set.copyOf(BrushService.outline(player)).equals(Set.of(helper.absolutePos(endpoint), helper.absolutePos(BREAK))),
                "Expected the author's original gradient to reopen without repainting blue: " + recovered);
        test.refuse(recovered, "Inspect the latest preview");
        helper.assertBlockPresent(block(blue), BREAK);
        helper.assertBlockPresent(RED_WOOL, endpoint);
        var loaded = test.change("load", recovered, preset);
        helper.assertTrue(loaded.settings().equals(preset), "Explicit Load lost the saved oak mix: " + loaded);
        test.change("cancel", loaded, null);
        var fresh = test.aim("toggle", stone, Direction.UP);
        helper.assertTrue(fresh.settings().mix().size() == 5 && fresh.settings().mix().getFirst().equals(COBBLE)
                        && BrushMemory.mixes(player.getMainHandItem()).equals(List.of(preset)),
                "A previous selection or saved palette overrode the live cobblestone sample: " + fresh);
        test.change("cancel", fresh, null);

        var top = test.aim("toggle", endpoint, Direction.UP);
        helper.assertTrue(top.settings().mix().getFirst().equals(RED), "Gradient leaked to the top face: " + top);
        test.change("cancel", top, null);
        SurvivalTest.withPlayer(helper, "workshop-guest", PLAYER.east(2), (plot, guest) -> {
            equip(plot, guest, "paintbrush");
            var visitor = new BrushCase(plot, guest, ItemStack.EMPTY);
            var shared = visitor.aim("toggle", endpoint, Direction.SOUTH);
            plot.assertTrue(shared.settings().wheelMode().equals("texture") && shared.settings().mix().equals(List.of(RED, blue))
                            && shared.source().equals(RED) && !shared.open()
                            && shared.loaded() != null && shared.loaded().controls().pinned(0),
                    "Guest did not freshly sample the live red and blue palette: " + shared);
            visitor.change("cancel", shared, null);
        });

        // The white wool refunded by the gradient can pay for this edit in Survival.
        var file = BuildService.journal(helper.getLevel());
        var saved = file.load();
        var inventory = player.getInventory();
        var solid = BrushSettings.defaults("paint", List.of(white), 906);
        var costs = Map.of(white, 1, COBBLE, -1);
        player.setGameMode(GameType.CREATIVE);
        var offer = test.change("update", test.aim("toggle", stone, Direction.SOUTH), solid);
        helper.assertTrue(offer.creative() && offer.message().isEmpty() && offer.costs().equals(costs),
                "Expected a valid Creative offer: " + offer);
        player.setGameMode(GameType.SURVIVAL);
        test.refuse(offer, "Select the surface again");
        helper.assertTrue(BrushService.outline(player).isEmpty(), "The pre-tick guard retained the Creative selection");
        helper.assertBlockPresent(block(COBBLE), stone);
        helper.assertTrue(inventory.countItem(WHITE_WOOL.asItem()) == 1 && inventory.countItem(block(COBBLE).asItem()) == 0
                        && saved.equals(file.load()), "Rejected Creative offer changed stock or history");

        test.change("cancel", offer, null);
        var retry = test.change("update", test.aim("toggle", stone, Direction.SOUTH), solid);
        helper.assertTrue(!retry.creative() && retry.message().isEmpty() && retry.costs().equals(costs),
                "Expected a funded Survival retry: " + retry);
        test.change("apply", retry, null);
        helper.assertBlockPresent(WHITE_WOOL, stone);
        var history = file.load().timelines().get(player.getUUID());
        helper.assertTrue(inventory.countItem(WHITE_WOOL.asItem()) == 0 && inventory.countItem(block(COBBLE).asItem()) == 1
                        && history.undo().size() == 2 && !history.top(false).creative() && history.redo().isEmpty(),
                "Survival retry must pay once, refund one cobblestone and add one undo");
        helper.assertEntityNotPresent(BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse("minecraft:item")));
    }

    private static void exerciseRefund(GameTestHelper helper, ServerPlayer player) {
        equip(helper, player, "paintbrush");
        var inventory = player.getInventory();
        var reserved = new ItemStack(block(COBBLE).asItem(), 5);
        reserved.set(DataComponents.CUSTOM_NAME, Component.literal("Reserved for the path"));
        inventory.setItem(1, reserved.copy());
        var test = new BrushCase(helper, player, reserved);
        test.bambooReplay();

        helper.setBlock(BREAK, block(COBBLE));
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(RED_WOOL.asItem(), 2));
        for (int slot = 2; slot < 36; slot++) inventory.setItem(slot, new ItemStack(Items.STICK, 64));
        var surface = test.aim("click", BREAK, Direction.SOUTH);
        var settings = BrushSettings.defaults("paint", List.of(RED), 709);
        var preview = test.change("update", surface, settings);
        helper.assertTrue(preview.costs().equals(Map.of(RED, 1, COBBLE, -1))
                        && preview.message().startsWith("No storage space for 1 " + COBBLE),
                "Brush failed to warn about refund space: " + preview);
        var retry = BrushService.respond(player, new Request("apply", preview.id(), null, null, null));
        helper.assertTrue(retry != null && retry.open() && retry.id() > preview.id()
                        && retry.settings().equals(settings) && retry.blocks().equals(preview.blocks())
                        && retry.message().equals(preview.message()),
                "Failed Apply lost the draft or warning: " + retry);
        helper.assertBlockPresent(block(COBBLE), BREAK);
        helper.assertTrue(inventory.countItem(RED_WOOL.asItem()) == 2 && inventory.countItem(block(COBBLE).asItem()) == 5
                        && ItemStack.matches(reserved, inventory.getItem(1)), "Failed Apply changed player stock");
        inventory.setItem(9, ItemStack.EMPTY);
        helper.assertTrue(BrushService.respond(player, new Request("apply", retry.id(), null, null, null)) == null,
                "Retry did not close the editor");
        helper.assertBlockPresent(RED_WOOL, BREAK);
        helper.assertTrue(inventory.countItem(RED_WOOL.asItem()) == 1 && inventory.countItem(block(COBBLE).asItem()) == 6
                        && ItemStack.matches(reserved, inventory.getItem(1))
                        && ItemStack.matches(new ItemStack(block(COBBLE).asItem()), inventory.getItem(9)),
                "Retry must refund one plain cobblestone and consume one wool");
        edit(helper, player, "undo", BREAK);
        helper.assertBlockPresent(block(COBBLE), BREAK);
        // The singleton is the only way to make room. Debiting the earlier stack would strand the refund.
        inventory.setItem(2, new ItemStack(WHITE_WOOL.asItem(), 64));
        inventory.setItem(9, new ItemStack(WHITE_WOOL.asItem()));
        var white = "minecraft:white_wool";
        var quote = test.change("update", test.aim("click", BREAK, Direction.SOUTH),
                BrushSettings.defaults("paint", List.of(white), 710));
        helper.assertTrue(quote.message().isEmpty() && quote.costs().equals(Map.of(white, 1, COBBLE, -1)),
                "Missed the refund slot freed by the single wool: " + quote);
        helper.assertTrue(test.change("apply", quote, null) == null, "Single-wool payment did not apply");
        helper.assertBlockPresent(WHITE_WOOL, BREAK);
        helper.assertTrue(ItemStack.matches(reserved, inventory.getItem(1))
                        && ItemStack.matches(new ItemStack(WHITE_WOOL.asItem(), 64), inventory.getItem(2))
                        && ItemStack.matches(new ItemStack(block(COBBLE).asItem()), inventory.getItem(9))
                        && ItemStack.matches(new ItemStack(RED_WOOL.asItem(), 2), player.getOffhandItem())
                        && inventory.countItem(WHITE_WOOL.asItem()) == 64 && inventory.countItem(block(COBBLE).asItem()) == 6,
                "Expected one plain cobblestone in the freed slot and both reserves intact");
        helper.assertEntityNotPresent(BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse("minecraft:item")));
    }

    private static void exerciseUpgrades(GameTestHelper helper, ServerPlayer player) {
        equip(helper, player, "paintbrush");
        helper.setBlock(BREAK, block(COBBLE));
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(RED_WOOL.asItem(), 2));
        var test = new BrushCase(helper, player, ItemStack.EMPTY);
        var settings = BrushSettings.defaults("paint", List.of(RED), 91827);
        var texture = BrushSettings.defaults("gradient", List.of(RED, COBBLE), 25);
        BrushMemory.save(player.getMainHandItem(), texture);
        var kept = test.change("keep", test.aim("click", BREAK, Direction.SOUTH), settings);
        helper.assertTrue(kept.blocks().size() == 1 && kept.message().isEmpty(), "Missing saved stroke: " + kept);
        var other = Identifier.parse("minecraft:the_nether");
        for (String action : List.of("apply", "cancel")) {
            BrushNetwork.receive(player, new BrushPackets.Scoped<>(Request.TYPE, other,
                    new Request(action, kept.id(), null, null, null)));
            helper.assertTrue(!BrushService.outline(player).isEmpty(), "Foreign " + action + " consumed the lock");
            helper.assertBlockPresent(block(COBBLE), BREAK);
        }
        // Exercise the registered dimension hooks without generating a second test world.
        NeoForge.EVENT_BUS.post(new PlayerChangedDimensionEvent(player, Level.OVERWORLD, Level.NETHER));
        NeoForge.EVENT_BUS.post(new PlayerChangedDimensionEvent(player, Level.NETHER, Level.OVERWORLD));
        helper.assertTrue(BrushService.outline(player).isEmpty(), "Nether round trip retained the outline");
        test.refuse(kept, "Select the surface again");
        helper.assertBlockPresent(block(COBBLE), BREAK);
        helper.assertTrue(player.getOffhandItem().getCount() == 2, "Expired selection spent wool");

        var red = new BrushPreset(settings);
        var unsaved = BrushPreset.sampled(settings); // Same treatment, but Keep did not save these pins.
        var library = List.of(red, new BrushPreset(texture));
        for (Item material : List.of(Items.GOLD_INGOT, Items.DIAMOND)) {
            var output = id(material == Items.GOLD_INGOT ? "reinforced_paintbrush" : "masterwork_paintbrush");
            var source = player.getMainHandItem();
            var before = source.copy();
            var grid = CraftingInput.of(3, 3, List.of(
                    ItemStack.EMPTY, new ItemStack(material), ItemStack.EMPTY,
                    new ItemStack(material), source, new ItemStack(material),
                    ItemStack.EMPTY, new ItemStack(material), ItemStack.EMPTY));
            var recipe = helper.getLevel().getServer().getRecipeManager()
                    .getRecipeFor(RecipeType.CRAFTING, grid, helper.getLevel()).orElseThrow().value();
            var upgraded = recipe.assemble(grid);
            helper.assertTrue(upgraded.is(BuiltInRegistries.ITEM.getValue(output)) && upgraded.getCount() == 1
                            && settings.equals(BrushMemory.read(upgraded)) && ItemStack.matches(before, source)
                            && texture.equals(BrushMemory.read(upgraded, "texture"))
                            && BrushMemory.entries(upgraded).equals(library)
                            && recipe.getRemainingItems(grid).stream().allMatch(ItemStack::isEmpty),
                    "Wrong output, source, preset or remainder crafting " + output);
            player.setItemInHand(InteractionHand.MAIN_HAND, upgraded);
            var crafted = upgraded.copy();
            Runnable unchanged = () -> {
                helper.assertBlockPresent(block(COBBLE), BREAK);
                helper.assertTrue(player.getMainHandItem() == upgraded && ItemStack.matches(crafted, upgraded)
                                && ItemStack.matches(new ItemStack(RED_WOOL.asItem(), 2), player.getOffhandItem()),
                        "Preview changed the upgraded brush or wool: " + output);
            };
            var fresh = test.aim("click", BREAK, Direction.SOUTH);
            helper.assertTrue(fresh.source().equals(COBBLE) && fresh.settings().mode().equals("paint")
                            && fresh.settings().mix().equals(List.of(COBBLE))
                            && BrushPreset.sampled(fresh.settings()).equals(fresh.loaded())
                            && fresh.blocks().isEmpty() && fresh.costs().isEmpty()
                            && BrushService.outline(player).equals(List.of(helper.absolutePos(BREAK))),
                    "Upgraded brush did not sample the cobblestone: " + output + " " + fresh);
            unchanged.run();
            var rejected = BrushService.dispatch(player, new Request("load", fresh.id(), unsaved.settings(),
                    null, null, 0, unsaved.controls()));
            helper.assertTrue(rejected.id() > fresh.id() && rejected.loaded() == null
                            && rejected.settings().equals(fresh.settings()) && rejected.blocks().isEmpty() && rejected.costs().isEmpty(),
                    "Upgraded brush accepted an unsaved pin mask: " + output + " " + rejected);
            unchanged.run();
            var restored = test.change("load", rejected, settings);
            helper.assertTrue(red.equals(restored.loaded()) && restored.settings().equals(settings)
                            && restored.blocks().equals(kept.blocks()) && restored.costs().equals(kept.costs())
                            && restored.message().isEmpty(),
                    "Upgraded brush did not load its saved stroke: " + output + " " + restored);
            unchanged.run();
            test.change("cancel", restored, null);
            unchanged.run();
        }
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
        inventory.setItem(9, new ItemStack(block(STAIRS).asItem(), 24));
        inventory.setItem(10, new ItemStack(RED_WOOL.asItem(), 45));
        inventory.setItem(11, new ItemStack(block(SLAB).asItem()));
        inventory.setItem(12, new ItemStack(block(POST).asItem()));
        var test = new BrushCase(helper, player, reserved);
        var stock = Map.of(COBBLE, 19, STAIRS, 24, RED, 45, SLAB, 1, POST, 1);
        var eave = new BlockPos(2, 5, 6);
        var both = new HashMap<BlockPos, BlockState>();
        var pitch = new HashMap<BlockPos, BlockState>();
        for (int x = 2; x <= 6; x++) {
            for (int y = 1; y <= 4; y++) both.put(new BlockPos(x, y, 6), RED_WOOL.defaultBlockState());
            for (int z = 2; z <= 6; z++) {
                var pos = new BlockPos(x, 7 - Math.abs(x - 4), z);
                both.put(pos, RED_WOOL.defaultBlockState());
                pitch.put(pos, block(STAIRS).defaultBlockState());
            }
        }
        var surface = test.aim("open", WALL, Direction.SOUTH);
        var front = new HashSet<BlockPos>();
        // The gable climbs diagonally from both ends of the wall. The rest of the roof is off-plane.
        for (var pos : both.keySet()) if (pos.getZ() == 6) front.add(helper.absolutePos(pos));
        helper.assertTrue(surface.open() && !surface.creative() && surface.label().startsWith("Surface")
                        && new HashSet<>(BrushService.outline(player)).equals(front),
                "J should select the exposed face across the wall and roof");
        var fresh = surface.settings();
        helper.assertTrue(fresh.mode().equals("texture") && fresh.pattern().equals("blend")
                        && fresh.intensity() == 100 && fresh.tuning().weight() == 70
                        && fresh.mix().size() == 5 && fresh.mix().getFirst().equals(COBBLE),
                "Fresh brush should start with Blend and 70% base weight: " + fresh);
        test.change("cancel", surface, null);
        var roofOnly = test.toggleRoofRows(2);
        helper.assertTrue(!roofOnly.open() && BrushService.outline(player).size() == 25
                && BrushService.outline(player).contains(helper.absolutePos(new BlockPos(4, 7, 3))),
                "Five exposed rows should select the whole roof");
        roofOnly = test.checkCatalog(roofOnly);
        var painted = test.change("update", roofOnly, BrushSettings.defaults("paint", List.of(RED), 17));
        helper.assertTrue(painted.costs().equals(Map.of(RED, 25, COBBLE, -25)), "Roof selection leaked into the wall");
        // The exposed wall includes the gable. Those five cells already belong to the roof stroke.
        var selected = test.aim("toggle", WALL, Direction.SOUTH);
        helper.assertTrue(!selected.open() && selected.blocks().size() == 45
                && selected.costs().equals(Map.of(RED, 45, COBBLE, -45)) && BrushService.outline(player).size() == 45,
                "Left click must preview the whole selection without opening the editor");
        test.refuse(painted, "Inspect the latest preview");
        test.checkStock(stock, "unconfirmed preview");
        for (var pos : both.keySet()) helper.assertBlockPresent(block(COBBLE), pos);
        // Remove each row using a different member from its original click.
        test.toggleRoofRows(3);
        helper.assertTrue(BrushService.outline(player).size() == 20, "Removing the roof rows lost the wall");
        var sample = test.aim("sample", eave, Direction.UP);
        helper.assertTrue(!sample.open() && sample.settings().mix().getFirst().equals(COBBLE)
                && BrushService.outline(player).size() == 20
                && BrushService.outline(player).contains(helper.absolutePos(WALL)), "Sampling changed the wall selection");
        helper.assertTrue(test.aim("toggle", WALL, Direction.SOUTH) == null && BrushService.outline(player).isEmpty(),
                "Deselecting the last surface retained a lock");
        test.checkStock(stock, "select, sample and deselect");
        // Both toggles were sent before the deselection reply reached the player.
        var next = BrushService.dispatch(player, new Request("toggle", sample.id(), null,
                helper.absolutePos(eave), Direction.UP));
        helper.assertTrue(!next.open() && BrushService.outline(player).size() == 5
                && !BrushService.outline(player).contains(helper.absolutePos(WALL)), "Lost the queued eave selection");
        for (int x = 3; x <= 6; x++)
            test.aim("toggle", new BlockPos(x, 7 - Math.abs(x - 4), 2), Direction.UP);
        test.refuse(sample, "Inspect the latest preview");
        var combined = test.aim("toggle", WALL, Direction.SOUTH);
        var outline = Set.copyOf(BrushService.outline(player));
        var stale = test.aim("open", WALL, Direction.SOUTH);
        helper.assertTrue(stale.equals(combined) && !stale.open() && Set.copyOf(BrushService.outline(player)).equals(outline),
                "Stale targeted J changed the active preview or selection");
        var editor = test.aim("open", combined.id(), WALL, Direction.SOUTH);
        helper.assertTrue(editor.open() && BrushService.outline(player).size() == 45, "J replaced the selection");
        var multiple = test.change("update", editor, painted.settings());
        test.roundTrip(multiple, both, stock, Map.of(RED, 45, COBBLE, -45));
        edit(helper, player, "undo", WALL);

        var roof = test.toggleRoofRows(2);
        var chosen = BrushSettings.defaults("paint", List.of(STAIRS), 42);
        var adjusted = test.change("update", roof, chosen);
        var kept = test.change("keep", adjusted, null);
        helper.assertTrue(kept.stock().equals(stock), "Named stairs counted as stock: " + kept.stock());
        helper.assertTrue(kept.settings().equals(chosen) && kept.costs().equals(Map.of(STAIRS,25,COBBLE,-25))
                        && kept.message().equals("Missing 1 " + STAIRS),
                "Expected all 25 chosen stairs, one short: " + kept);
        var retry = BrushService.respond(player, new Request("apply", kept.id(), null, null, null));
        helper.assertTrue(retry != null && retry.open() && retry.id() > kept.id()
                        && retry.blocks().equals(kept.blocks()) && retry.message().equals(kept.message()),
                "A shortage should reopen the same roof on a fresh revision: " + retry);
        test.refuse(kept, "Inspect the latest preview");
        test.checkStock(stock, "unpaid roof");
        for (var pos : both.keySet()) helper.assertBlockPresent(block(COBBLE), pos);

        // An intervening world edit must invalidate the preview.
        inventory.setItem(9, new ItemStack(block(STAIRS).asItem(), 25));
        helper.setBlock(eave, RED_WOOL);
        test.refuse(retry, "Surface changed");
        helper.assertBlockPresent(RED_WOOL, eave);
        helper.setBlock(eave, block(COBBLE));
        test.change("cancel", retry, null);
        player.setItemInHand(InteractionHand.MAIN_HAND, player.getMainHandItem().copy());
        var restored = test.change("load", test.toggleRoofRows(2), chosen);
        helper.assertTrue(chosen.equals(restored.settings()), "Copied brush lost the saved settings");
        test.roundTrip(restored, pitch, Map.of(COBBLE, 19, STAIRS, 25, RED, 45, SLAB, 1, POST, 1),
                Map.of(STAIRS, 25, COBBLE, -25));
        for (var pos : both.keySet()) if (!pitch.containsKey(pos)) helper.assertBlockPresent(block(COBBLE), pos);
        equip(helper, player, "paintbrush");
        var sampled = test.aim("sample", eave, Direction.UP);
        helper.assertTrue(chosen.equals(sampled.settings()), "New brush failed to sample the redone piece");
        test.change("cancel", sampled, null);

        var slab = new BlockPos(7, 2, 2);
        helper.setBlock(slab, block(COBBLE));
        var floor = test.change("update", test.aim("click", slab, Direction.UP),
                BrushSettings.defaults("paint", List.of(SLAB), 43));
        test.roundTrip(floor, Map.of(slab, block(SLAB).defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM)),
                Map.of(COBBLE, 44, RED, 45, SLAB, 1, POST, 1), Map.of(SLAB, 1, COBBLE, -1));

        var post = new BlockPos(1, 2, 2);
        helper.setBlock(post, block(COBBLE));
        helper.setBlock(post.north(), Blocks.STONE);
        var backed = test.change("update", test.aim("click", post, Direction.SOUTH),
                BrushSettings.defaults("paint", List.of(POST), 44));
        var connected = block(POST).defaultBlockState().setValue(WallBlock.NORTH, WallSide.LOW)
                .setValue(WallBlock.UP, true);
        test.roundTrip(backed, Map.of(post, connected), Map.of(COBBLE, 45, RED, 45, POST, 1),
                Map.of(POST, 1, COBBLE, -1));
        helper.assertBlockPresent(Blocks.STONE, post.north());

        // Opening the sidebar must preserve the existing stroke.
        var detail = new BlockPos(4, 2, 3);
        helper.setBlock(detail, block(COBBLE));
        var color = test.change("update", test.aim("click", detail, Direction.SOUTH),
                BrushSettings.defaults("paint", List.of(RED), 23));
        var reopened = test.change("edit", color, null);
        helper.assertTrue(!color.open() && reopened.open() && reopened.settings().equals(color.settings()),
                "Reopening the editor lost the original stroke");
        test.roundTrip(reopened, Map.of(detail, RED_WOOL.defaultBlockState()),
                Map.of(COBBLE, 46, RED, 45), Map.of(RED, 1, COBBLE, -1));

        // Cobblestone is available but replacing the soil would uproot the sapling.
        var soil = new BlockPos(6, 2, 4);
        var sapling = block("minecraft:oak_sapling");
        helper.setBlock(soil, Blocks.DIRT);
        helper.setBlock(soil.above(), sapling);
        var refused = test.change("update", test.aim("click", soil, Direction.SOUTH),
                BrushSettings.defaults("paint", List.of(COBBLE), 24));
        var at = helper.absolutePos(soil);
        helper.assertTrue(refused.message().contains("supported plant")
                        && refused.blocked().equals(Set.of(new Point(at.getX(), at.getY(), at.getZ()))),
                "Expected the protected soil to be marked as blocked: " + refused);
        test.refuse(refused, "Inspect the latest preview");
        helper.assertBlockPresent(Blocks.DIRT, soil);
        helper.assertBlockPresent(sapling, soil.above());
        helper.assertTrue(inventory.countItem(Blocks.DIRT.asItem()) == 0 && inventory.countItem(sapling.asItem()) == 0,
                "Refused stroke returned the sapling or its soil");
        test.checkStock(Map.of(COBBLE, 47, RED, 44), "protected soil");
        test.change("cancel", refused, null);
    }

    private record BrushCase(GameTestHelper helper, ServerPlayer player, ItemStack reserved) {
        BrushPreview checkCatalog(BrushPreview roof) {
            var survival = WorkshopStates.materials();
            for (var path : List.of("bamboo_block", "stripped_bamboo_block", "oak_log", "stripped_birch_wood",
                    "crimson_stem", "warped_hyphae", "diamond_block", "diamond_ore", "amethyst_block", "quartz_pillar")) {
                var id = "minecraft:" + path;
                helper.assertTrue(survival.contains(id) && WorkshopStates.validSwatch(id), "Expected Survival paint for " + id);
                roof = change("update", roof, BrushSettings.defaults("paint", List.of(id), 16));
                helper.assertTrue(roof.blocks().size() == 25 && roof.costs().equals(Map.of(id, 25, COBBLE, -25))
                                && roof.message().equals("Missing 25 " + id),
                        "Expected a legal but unfunded Survival paint preview for " + id + ": " + roof);
            }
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
            }
            return roof;
        }

        void bambooReplay() {
            var bamboo = "minecraft:bamboo_block";
            helper.setBlock(BREAK, Blocks.STONE);
            player.getInventory().setItem(2, new ItemStack(block(bamboo).asItem()));
            player.lookAt(Anchor.EYES, Vec3.atCenterOf(helper.absolutePos(BREAK)).relative(Direction.SOUTH, .5));
            var quote = change("update", aim("click", BREAK, Direction.SOUTH),
                    BrushSettings.defaults("paint", List.of(bamboo), 708));
            helper.assertTrue(quote.message().isEmpty() && quote.costs().equals(Map.of(bamboo, 1, "minecraft:stone", -1)),
                    "Expected Survival stone to bamboo: " + quote);
            helper.assertTrue(change("apply", quote, null) == null, "Bamboo paint did not apply");
            var painted = helper.getBlockState(BREAK);
            helper.assertBlockPresent(block(bamboo), BREAK);
            checkBambooStock(0, 1);
            edit(helper, player, "undo", BREAK);
            helper.assertBlockPresent(Blocks.STONE, BREAK);
            checkBambooStock(1, 0);
            edit(helper, player, "redo", BREAK);
            helper.assertTrue(helper.getBlockState(BREAK) == painted, "Redo lost the painted bamboo state");
            checkBambooStock(0, 1);
        }

        void checkBambooStock(int bamboo, int stone) {
            var inventory = player.getInventory();
            helper.assertTrue(!player.isCreative() && ItemStack.matches(reserved, inventory.getItem(1))
                            && inventory.countItem(block("minecraft:bamboo_block").asItem()) == bamboo
                            && inventory.countItem(Blocks.STONE.asItem()) == stone,
                    "Expected " + bamboo + " bamboo and " + stone + " stone in Survival");
            helper.assertEntityNotPresent(BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse("minecraft:item")));
        }

        BrushPreview toggleRoofRows(int z) {
            var last = aim("toggle", new BlockPos(2, 5, z), Direction.UP);
            for (int x = 3; x <= 6; x++)
                last = aim("toggle", new BlockPos(x, 7 - Math.abs(x - 4), z), Direction.UP);
            return last;
        }

        BrushPreview aim(String action, BlockPos pos, Direction face) {
            return aim(action, 0, pos, face);
        }

        BrushPreview aim(String action, long revision, BlockPos pos, Direction face) {
            return BrushService.dispatch(player, new Request(action, revision, null, helper.absolutePos(pos), face));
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

    private static void selectFixtureMode(ServerPlayer player, String mode) {
        // Use the old geometry to establish fixtures with the existing wall history and member metadata.
        if (List.of("wall", "floor", "edit").contains(mode)) ToolItem.rememberMode(player, Tool.MALLET, mode);
        else ToolItem.setMode(player, mode);
    }

    private static void edit(GameTestHelper helper, ServerPlayer player, String action, BlockPos origin) {
        String result;
        if (action.equals("undo") || action.equals("redo")) {
            result = BuildService.replay(player, action.equals("redo"));
        } else if (action.equals("roof")) {
            // Seed the same five-wide roof for brush/history tests through the new planner.
            var first = helper.absolutePos(origin.below().west(1).north(1));
            var last = helper.absolutePos(origin.below().east(1).north(3));
            var a = new Point(first.getX(),first.getY(),first.getZ());
            var b = new Point(last.getX(),last.getY(),last.getZ());
            var world = new BuildService.World(helper.getLevel(),player);
            var block = (net.minecraft.world.item.BlockItem)player.getOffhandItem().getItem();
            var plan = net.j40climb.mallet.edit.Roof.defaults(a,b,0)
                    .preview(a,b,BuildService.material(block.getBlock()),Tool.Tier.BASIC,world::occupied).requirePlan();
            BuildService.engine(helper.getLevel()).apply(player.getUUID(),player.isCreative(),world,
                    net.j40climb.mallet.storage.PlayerMaterials.resolve(player),plan);
            result = "OK";
        } else {
            selectFixtureMode(player, action);
            boolean breaking = action.equals("break");
            var hit = helper.absolutePos(breaking ? origin : origin.below());
            var face = breaking ? Direction.SOUTH : Direction.UP;
            var preview = MalletService.preview(player, hit, face, "hover", 0);
            helper.assertTrue(preview.message().isEmpty(), action + " preview failed: " + preview.message());
            result = MalletService.use(player, hit, face);
        }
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
