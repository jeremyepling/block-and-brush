package net.j40climb.mallet;

//? if >=26.1.2 {
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import net.j40climb.mallet.BrushPackets.Action;
import net.j40climb.mallet.BrushPackets.Request;
import net.j40climb.mallet.BrushPackets.Step;
import net.j40climb.mallet.brush.BrushPreview;
import net.j40climb.mallet.brush.BrushSettings;
import net.j40climb.mallet.edit.Plan.Point;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

/** One paid wall, through the server handlers. The off-aim center is never a box corner. */
final class MaterialFreedomTests {
    private static final BlockPos CENTER = new BlockPos(3, 2, 2);
    private static final BlockPos FIRST = CENTER.west().below(), LAST = CENTER.east().above();
    private static final String STONE = "minecraft:stone", ORE = "minecraft:diamond_ore";
    //? if >=26.3 {
    /*private static final String LOG = "minecraft:stripped_poplar_log";
    *///?} else {
    private static final String LOG = "minecraft:stripped_oak_log";
    //?}
    private static final Block TIMBER = BuiltInRegistries.BLOCK.getOptional(Identifier.parse(LOG)).orElseThrow();
    private static final Block CARPET = BuiltInRegistries.BLOCK.getOptional(Identifier.withDefaultNamespace("white_carpet")).orElseThrow();
    private static final BlockState PAINTED = TIMBER.defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.Z);
    private final GameTestHelper helper;
    private final ServerPlayer player;
    private final Set<BlockPos> wall;
    private final ItemStack reserve = new ItemStack(TIMBER.asItem());
    private long id;

    static void run(GameTestHelper helper) {
        var fixture = SurvivalPlayer.join(helper, "workshop-mixed", CENTER.south(4).below());
        try {
            var test = new MaterialFreedomTests(helper, fixture.player());
            test.checkCatalog();
            test.paint();
            test.breakAndReplay();
            test.moveAndExtrude();
            test.protectContainer();
            test.moveCarpet();
            var checkCactus = test.protectCactus();
            helper.runAfterDelay(3, () -> {
                try (fixture) {
                    checkCactus.run();
                    helper.succeed();
                }
            });
        } catch (RuntimeException | Error failure) {
            fixture.close();
            throw failure;
        }
    }

    private void checkCatalog() {
        var materials = WorkshopStates.materials();
        helper.assertTrue(materials.contains("minecraft:oak_trapdoor") && !materials.contains("minecraft:white_carpet"),
                "The building picker should include trapdoors and omit carpet");
        for (var name : List.of("barrier", "light", "structure_void", "command_block", "structure_block", "jigsaw")) {
            var key = Identifier.withDefaultNamespace(name);
            var block = BuiltInRegistries.BLOCK.getOptional(key).orElseThrow();
            helper.assertTrue(!materials.contains(key.toString()) && !WorkshopStates.validSwatch(key.toString())
                            && !WorkshopStates.supported(block.defaultBlockState()),
                    "Operator block exposed as a building material or editable source: " + key);
        }
    }

    private MaterialFreedomTests(GameTestHelper helper, ServerPlayer player) {
        this.helper = helper;
        this.player = player;
        wall = BlockPos.betweenClosedStream(FIRST, LAST).map(BlockPos::immutable)
                .map(helper::absolutePos).collect(Collectors.toSet());
        for (var pos : BlockPos.betweenClosed(FIRST, LAST)) helper.setBlock(pos, Blocks.STONE);
        helper.setBlock(CENTER, Blocks.DIAMOND_ORE);
        reserve.set(DataComponents.CUSTOM_NAME, Component.literal("Reserved beam"));
        var inventory = player.getInventory();
        inventory.setItem(1, reserve.copy());
        inventory.setItem(9, new ItemStack(Blocks.DIAMOND_ORE.asItem(), 8));
        inventory.setItem(10, new ItemStack(Blocks.STONE.asItem(), 8));
        inventory.setItem(11, new ItemStack(TIMBER.asItem(), 2));
    }

    private void equip(String tool) {
        var key = Identifier.fromNamespaceAndPath(ToolItem.MOD_ID, tool);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(BuiltInRegistries.ITEM.getOptional(key).orElseThrow()));
    }

    private BrushPreview select(BlockPos hit) {
        return BrushService.dispatch(player, new Request("toggle", 0, null, helper.absolutePos(hit), Direction.SOUTH));
    }

    private BrushPreview change(BrushPreview offer, String action) {
        return BrushService.dispatch(player, new Request(action, offer.id(), null, null, null));
    }

    private BrushPreview paintWith(BrushPreview offer, String material) {
        var settings = BrushSettings.defaults("paint", List.of(material), 71);
        return BrushService.dispatch(player, new Request("update", offer.id(), settings, null, null));
    }

    private void paint() {
        equip("paintbrush");
        var first = select(FIRST);
        helper.assertTrue(Set.copyOf(BrushService.outline(player)).equals(wall)
                        && first.settings().mix().equals(List.of(STONE, ORE)),
                "Expected eight stone and one ore in the first Texture selection: " + first);
        var quote = paintWith(first, ORE);
        helper.assertTrue(quote.message().isEmpty() && quote.costs().equals(Map.of(ORE, 8, STONE, -8)),
                "Expected a paid ore exchange excluding the unchanged center: " + quote);
        var journal = BuildService.journal(helper.getLevel());
        var before = journal.load();
        // Change only a selected cell that is absent from the planned writes. No hover or new quote.
        helper.setBlock(CENTER, Blocks.COBBLESTONE);
        try {
            change(quote, "apply");
            helper.fail("Stale Apply painted the eight surrounding blocks");
        } catch (IllegalStateException expected) {
            helper.assertTrue(expected.getMessage().startsWith("Surface changed"), "Unexpected refusal: " + expected);
        }
        checkWall(0, Blocks.COBBLESTONE.defaultBlockState());
        balance(8, 8, 2);
        helper.assertTrue(before.equals(journal.load()), "Stale Apply wrote history");
        change(quote, "cancel");
        helper.setBlock(CENTER, Blocks.DIAMOND_ORE);
        var retry = paintWith(select(FIRST), ORE);
        helper.assertTrue(change(retry, "apply") == null, "Fresh ore exchange failed");
        for (var pos : BlockPos.betweenClosed(FIRST, LAST)) helper.assertBlockPresent(Blocks.DIAMOND_ORE, pos);
        balance(16, 0, 2);
        replay(false);
        checkWall(0, Blocks.DIAMOND_ORE.defaultBlockState());
        balance(8, 8, 2);

        // The slab is the only shaped cell. The target filter leaves its eight neighbors in the selection.
        helper.setBlock(CENTER, Blocks.STONE_SLAB);
        var surface = select(CENTER);
        var settings = BrushSettings.defaults("paint", List.of(LOG), 89).withShape(BrushSettings.Shape.SLAB);
        var log = BrushService.dispatch(player, new Request("update", surface.id(), settings, null, null));
        helper.assertTrue(!log.settings().preserveShape() && Set.copyOf(BrushService.outline(player)).equals(wall)
                        && log.message().isEmpty() && log.costs().equals(Map.of(LOG, 1, "minecraft:stone_slab", -1)),
                "Default Paint should replace the center slab with one stripped log: " + log);
        change(log, "apply");
        checkWall(0, PAINTED);
        balance(8, 8, 1);
        helper.assertTrue(player.getInventory().countItem(Blocks.STONE_SLAB.asItem()) == 1, "Slab was not refunded");
        var next = select(CENTER);
        helper.assertTrue(Set.copyOf(BrushService.outline(player)).equals(wall)
                        && next.settings().mix().equals(List.of(LOG)), "New Paint should sample the clicked log and select the entire wall: " + next);
        change(next, "cancel");
        ToolItem.rememberMode(player, Tool.BRUSH, "texture");
        var live = select(CENTER);
        helper.assertTrue(live.settings().mix().equals(List.of(STONE, LOG)), "Expected painted wall palette: " + live);
        change(live, "cancel");
        helper.setBlock(FIRST, Blocks.DIAMOND_ORE);
        var changed = select(CENTER);
        helper.assertTrue(changed.settings().mix().equals(List.of(STONE, LOG, ORE)),
                "Same brush and anchor failed to sample the manual replacement: " + changed);
        change(changed, "cancel");
        helper.setBlock(FIRST, Blocks.STONE);
    }

    private MalletPreview offer(BlockPos target, Step... steps) {
        var hit = helper.absolutePos(target);
        var aim = Vec3.atCenterOf(hit).relative(Direction.SOUTH, .5);
        if (helper.getBlockState(target).is(CARPET)) aim = aim.add(0, -15.0 / 32, 0);
        player.lookAt(Anchor.EYES, aim);
        var ray = ToolTarget.pick(player);
        helper.assertTrue(ray != null && ray.getBlockPos().equals(hit) && ray.getDirection() == Direction.SOUTH,
                "Expected unobstructed south face at " + target);
        var preview = MalletService.offer(player, ++id, hit, Direction.SOUTH, List.of(steps), ray.getLocation());
        helper.assertTrue(MalletService.accept(player, id), "Missing offer " + id);
        return preview;
    }

    private void action(Action action) {
        MalletService.packet(player, new BrushPackets.Seen(id, action));
    }

    private MalletPreview box(String mode) {
        ToolItem.setMode(player, mode);
        offer(FIRST);
        action(Action.POINT);
        var preview = offer(LAST);
        action(Action.ANCHOR);
        return preview;
    }

    private void breakAndReplay() {
        equip("mallet");
        var cut = box("break");
        helper.assertTrue(cut.message().isEmpty() && Set.copyOf(cut.removed()).equals(wall)
                        && cut.costs().equals(Map.of(STONE, -8, LOG, -1)), "Incomplete 3x3 Break: " + cut);
        action(Action.BUILD);
        action(Action.BUILD);
        checkWall(0, null);
        balance(16, 8, 2);
        retryUnpaidUndo();
        checkWall(0, PAINTED);
        balance(8, 8, 1);
        replay(true);
        checkWall(0, null);
        balance(16, 8, 2);
        replay(false);
        checkWall(0, PAINTED);
        balance(8, 8, 1);
    }

    private void retryUnpaidUndo() {
        var inventory = player.getInventory();
        var plain = new ItemStack(TIMBER.asItem());
        var withdrawn = new HashMap<Integer, ItemStack>();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            var stack = inventory.getItem(slot);
            if (!ItemStack.isSameItemSameComponents(stack, plain)) continue;
            withdrawn.put(slot, stack.copy());
            inventory.setItem(slot, ItemStack.EMPTY);
        }
        helper.assertTrue(withdrawn.values().stream().mapToInt(ItemStack::getCount).sum() == 2,
                "Expected to withdraw two ordinary logs");
        balance(16, 8, 0);
        var journal = BuildService.journal(helper.getLevel());
        var before = journal.load();
        var history = before.timelines().get(player.getUUID());
        helper.assertTrue(history.undo().size() == 2 && history.redo().isEmpty()
                        && history.top(false).plan().operation().equals("break"),
                "Expected one paint and one Break before Undo");

        var refusal = BuildService.replay(player, false);
        helper.assertTrue(refusal.equals("Missing 1 " + LOG), "Undo should require an ordinary log: " + refusal);
        checkWall(0, null);
        balance(16, 8, 0);
        helper.assertTrue(before.equals(journal.load()), "Unpaid Undo changed history");

        // Restore only the withdrawn logs. Keep the same player, named stack, Mallet and live timeline.
        withdrawn.forEach((slot, stack) -> {
            helper.assertTrue(inventory.getItem(slot).isEmpty(), "Unpaid Undo filled the withdrawn slot " + slot);
            inventory.setItem(slot, stack);
        });
        replay(false);
        var after = journal.load().timelines().get(player.getUUID());
        helper.assertTrue(after.undo().equals(List.of(history.undo().getFirst()))
                        && after.redo().equals(List.of(history.top(false))),
                "Retry should move exactly the same Break onto Redo");
    }

    private void moveAndExtrude() {
        box("move");
        var move = offer(LAST, new Step("moveZ", -1));
        helper.assertTrue(move.message().isEmpty() && move.costs().isEmpty() && Set.copyOf(move.selected()).equals(wall),
                "Expected a material-neutral Move: " + move);
        action(Action.BUILD);
        checkWall(0, null);
        checkWall(-1, PAINTED);
        balance(8, 8, 1);
        replay(false);
        checkWall(0, PAINTED);
        checkWall(-1, null);

        ToolItem.setMode(player, "extrude");
        var hover = offer(CENTER);
        helper.assertTrue(Set.copyOf(hover.candidate()).equals(wall),
                "Extrude missed part of the mixed face: " + hover);
        action(Action.SELECT);
        var full = offer(CENTER, new Step("height", 1));
        helper.assertTrue(full.message().isEmpty() && Set.copyOf(full.selected()).equals(wall)
                        && full.costs().equals(Map.of(STONE, 8, LOG, 1)), "Incorrect mixed Extrude: " + full);
        var result = MalletService.click(player, helper.absolutePos(CENTER), Direction.SOUTH);
        helper.assertTrue("OK".equals(result), "Extrude failed: " + result);
        checkWall(0, PAINTED);
        checkWall(1, PAINTED);
        balance(0, 8, 0);
        replay(false);
        checkWall(0, PAINTED);
        checkWall(1, null);
        balance(8, 8, 1);
    }

    private void protectContainer() {
        helper.setBlock(CENTER, Blocks.BARREL);
        var original = helper.getBlockState(CENTER);
        var barrel = (Container) helper.getLevel().getBlockEntity(helper.absolutePos(CENTER));
        barrel.setItem(0, reserve.copy());
        var journal = BuildService.journal(helper.getLevel());
        var before = journal.load();
        var cut = box("break");
        helper.assertTrue(!cut.message().isEmpty() && cut.blocked().contains(helper.absolutePos(CENTER)),
                "Break offered a box containing a barrel: " + cut);
        action(Action.BUILD);
        checkWall(0, original);
        helper.assertTrue(barrel == helper.getLevel().getBlockEntity(helper.absolutePos(CENTER))
                        && ItemStack.matches(barrel.getItem(0), reserve) && before.equals(journal.load()),
                "Rejected Break changed the barrel, its contents or history");
        balance(8, 8, 1);
    }

    private void moveCarpet() {
        var from = CENTER.west(2).south(2);
        var to = from.east();
        helper.setBlock(from.below(), Blocks.STONE);
        helper.setBlock(to.below(), Blocks.STONE);
        helper.setBlock(from, CARPET);
        ToolItem.setMode(player, "move");
        offer(from);
        action(Action.POINT);
        offer(from);
        action(Action.ANCHOR);
        var move = offer(from, new Step("moveX", 1));
        helper.assertTrue(move.message().isEmpty() && move.costs().isEmpty(), "Supported carpet Move failed: " + move);
        action(Action.BUILD);
        helper.assertBlockPresent(Blocks.AIR, from);
        helper.assertBlockPresent(CARPET, to);
        ToolItem.setMode(player, "break");
        var cut = offer(to);
        helper.assertTrue(cut.message().isEmpty() && cut.costs().equals(Map.of("minecraft:white_carpet", -1)),
                "Expected a one-carpet Break: " + cut);
        var result = MalletService.click(player, helper.absolutePos(to), Direction.SOUTH);
        helper.assertTrue("OK".equals(result) && player.getInventory().countItem(CARPET.asItem()) == 1,
                "Expected the carpet back in inventory: " + result);
        helper.assertBlockPresent(Blocks.AIR, to);
        replay(false);
        helper.assertBlockPresent(CARPET, to);
        replay(false);
        helper.assertBlockPresent(CARPET, from);
        helper.assertBlockPresent(Blocks.AIR, to);
        helper.assertTrue(player.getInventory().countItem(CARPET.asItem()) == 0, "Undo duplicated the carpet");
        balance(8, 8, 1);
    }

    private Runnable protectCactus() {
        var sand = CENTER.east(2).south(2);
        helper.setBlock(sand.below(), Blocks.STONE);
        helper.setBlock(sand.below().south(), Blocks.STONE); // Hide the support from the south face.
        helper.setBlock(sand, Blocks.SAND);
        equip("paintbrush");
        var control = paintWith(select(sand), STONE);
        helper.assertTrue(control.message().isEmpty() && control.costs().equals(Map.of(STONE, 1, "minecraft:sand", -1)),
                "Expected a funded one-block sand exchange without the cactus: " + control);
        change(control, "cancel");

        helper.setBlock(sand.above(), Blocks.CACTUS);
        var journal = BuildService.journal(helper.getLevel());
        var before = journal.load().timelines().get(player.getUUID());
        var blocked = paintWith(select(sand), STONE);
        var hit = helper.absolutePos(sand);
        helper.assertTrue(BrushService.outline(player).equals(List.of(hit)) && blocked.costs().equals(control.costs())
                        && blocked.blocked().equals(Set.of(new Point(hit.getX(), hit.getY(), hit.getZ())))
                        && blocked.message().contains("supported plant"),
                "Expected the unselected cactus to block repainting its sand: " + blocked);
        try {
            change(blocked, "apply");
            helper.fail("Paint replaced the sand under a cactus");
        } catch (IllegalStateException expected) {
            helper.assertTrue(expected.getMessage().startsWith("Inspect the latest preview"), "Wrong refusal: " + expected);
        }
        // Do not clear, reselect or tear down the player before scheduled neighbor updates can run.
        Runnable intact = () -> {
            helper.assertBlockPresent(Blocks.SAND, sand);
            helper.assertBlockPresent(Blocks.CACTUS, sand.above());
            helper.assertTrue(before.equals(journal.load().timelines().get(player.getUUID()))
                            && player.getInventory().countItem(Blocks.SAND.asItem()) == 0
                            && player.getInventory().countItem(Blocks.CACTUS.asItem()) == 0,
                    "Rejected paint changed history or refunded sand or cactus");
            balance(8, 8, 1);
        };
        intact.run();
        return intact;
    }

    private void replay(boolean redo) {
        var result = BuildService.replay(player, redo);
        helper.assertTrue("OK".equals(result), (redo ? "Redo" : "Undo") + " failed: " + result);
    }

    private void checkWall(int z, BlockState center) {
        for (var pos : BlockPos.betweenClosed(FIRST, LAST)) {
            var expected = center == null ? Blocks.AIR.defaultBlockState()
                    : pos.equals(CENTER) ? center : Blocks.STONE.defaultBlockState();
            var at = pos.offset(0, 0, z);
            helper.assertTrue(helper.getBlockState(at) == expected, "Expected " + expected + " at " + at);
        }
    }

    private void balance(int stone, int ore, int logs) {
        var inventory = player.getInventory();
        helper.assertTrue(inventory.countItem(Blocks.STONE.asItem()) == stone
                        && inventory.countItem(Blocks.DIAMOND_ORE.asItem()) == ore
                        && inventory.countItem(TIMBER.asItem()) == logs + 1 && ItemStack.matches(inventory.getItem(1), reserve),
                "Expected " + stone + " stone, " + ore + " ore, " + logs + " plain logs and one reserved beam");
        helper.assertEntityNotPresent(BuiltInRegistries.ENTITY_TYPE.getOptional(Identifier.parse("minecraft:item")).orElseThrow());
    }
}
//?}
