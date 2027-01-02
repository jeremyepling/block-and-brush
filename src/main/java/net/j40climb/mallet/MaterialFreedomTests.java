package net.j40climb.mallet;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;
import net.j40climb.mallet.BrushPackets.Action;
import net.j40climb.mallet.BrushPackets.Request;
import net.j40climb.mallet.BrushPackets.Step;
import net.j40climb.mallet.brush.BrushPreview;
import net.j40climb.mallet.brush.BrushSettings;
import net.j40climb.mallet.edit.Plan;
import net.j40climb.mallet.edit.Plan.Cell;
import net.j40climb.mallet.edit.Plan.Point;
import net.j40climb.mallet.edit.Planner;
import net.j40climb.mallet.storage.PlayerMaterials;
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
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChiseledBookShelfBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

//? if >=26.3 {
/*import static net.minecraft.world.entity.EntityTypes.SHEEP;
import static net.minecraft.world.entity.EntityTypes.WOLF;
*///?} else {
import static net.minecraft.world.entity.EntityType.SHEEP;
import static net.minecraft.world.entity.EntityType.WOLF;
//?}

/** One paid wall, through the server handlers. The off-aim center is never a box corner. */
final class MaterialFreedomTests {
    private static final BlockPos CENTER = new BlockPos(3, 2, 2);
    private static final BlockPos FIRST = CENTER.west().below(), LAST = CENTER.east().above();
    private static final BlockPos FRONT = CENTER.east().south();
    private static final Set<BlockPos> BOX = Set.of(FIRST, CENTER.below(), CENTER.east().below(),
            CENTER.west(), CENTER, CENTER.east(), FRONT);
    private static final String STONE = "minecraft:stone", ORE = "minecraft:diamond_ore";
    private static final String BRICKS = "minecraft:bricks";
    private static final String BROWN_MUSHROOM = "minecraft:brown_mushroom_block";
    private static final int PAYMENT_BOX_SLOT = 12, PAYMENT_MAIN_SLOT = 35, PAYMENT_HOTBAR_SLOT = 4;
    //? if >=26.3 {
    /*private static final String LOG = "minecraft:stripped_poplar_log";
    *///?} else {
    private static final String LOG = "minecraft:stripped_oak_log";
    //?}
    private static final Block TIMBER = BuiltInRegistries.BLOCK.getOptional(Identifier.parse(LOG)).orElseThrow();
    private static final Block CARPET = BuiltInRegistries.BLOCK.getOptional(Identifier.withDefaultNamespace("white_carpet")).orElseThrow();
    private static final BlockState PAINTED = TIMBER.defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.Z);
    private final GameTestHelper helper;
    private final SurvivalPlayer fixture;
    private final ServerPlayer player;
    private final Set<BlockPos> wall;
    private final ItemStack reserve = new ItemStack(TIMBER.asItem());
    private long id;

    static void checkCommands(GameTestHelper helper, boolean network) {
        var server = helper.getLevel().getServer();
        //? if >=26.4 {
        /*var source = net.minecraft.commands.ParseContext.of(server.createCommandSourceStack(helper.getLevel()));
        var box = server.getCommands().parseBox();
        var children = box.getSmartUsage(box.parse("mallet", source), source).keySet();
        *///?} else {
        var source = server.createCommandSourceStack();
        var children = server.getCommands().getDispatcher().getRoot().getChild("mallet").getChildren();
        //?}
        var recover = children.stream().filter(node -> node.getName().equals("recover")).findFirst().orElse(null);
        helper.assertTrue(recover != null && recover.canUse(source) && recover.getCommand() != null,
                "/mallet recover must always be available");
        var unlink = children.stream().filter(node -> node.getName().equals("unlink")).findFirst().orElse(null);
        helper.assertTrue(network ? unlink != null && unlink.canUse(source) && unlink.getCommand() != null : unlink == null,
                network ? "Missing /mallet unlink with network storage" : "/mallet unlink visible without network storage");
    }

    static void run(GameTestHelper helper) {
        // This control can also be selected manually in a server with providers installed.
        boolean network = false;
        //? if neoforge {
        network = net.neoforged.fml.ModList.get().isLoaded("ae2");
        //?}
        //? if <=26.1.2 {
        //? if neoforge {
        network |= net.neoforged.fml.ModList.get().isLoaded("refinedstorage");
        //?} else {
        /*network = net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("refinedstorage");
        *///?}
        //?}
        checkCommands(helper, network);
        var fixture = SurvivalPlayer.join(helper, "workshop-mixed", CENTER.south(4).below());
        try {
            //? if neoforge {
            net.neoforged.neoforge.network.registration.NetworkRegistry.onMinecraftRegister(
                    fixture.player().connection.getConnection(), Set.of(BrushPackets.Ghost.TYPE.id(), BrushPackets.Result.TYPE.id()));
            //?}
            var test = new MaterialFreedomTests(helper, fixture);
            test.checkCatalog();
            test.paint();
            test.breakAndReplay();
            test.moveAndExtrude();
            test.outlineBox();
            test.boxSelections();
            test.shulkerPayment();
            test.protectContainer();
            test.moveCarpet();
            test.protectPlannedBlossom();
            var checkShelf = test.rotateBookshelf();
            test.protectProjectedTnt();
            var checkAttachments = test.protectAttachments();
            var checkCactus = test.protectCactus();
            helper.runAfterDelay(3, () -> {
                try {
                    checkShelf.run();
                    checkCactus.run();
                    checkAttachments.run();
                    var checkRaisedGround = test.extrudeThroughVegetation();
                    var checkMushrooms = test.repaintConnectedMushrooms();
                    helper.runAfterDelay(1, () -> {
                        try {
                            checkRaisedGround.run();
                            checkMushrooms.run();
                            test.buildThroughClearance();
                            test.buildAroundTrappedAnimal();
                            test.moveWallBesideAnimal();
                            var checkRootsAndVine = test.protectRootsAndVine();
                            helper.runAfterDelay(1, () -> {
                                try (fixture) {
                                    checkRootsAndVine.run();
                                    helper.succeed();
                                }
                            });
                        } catch (RuntimeException | Error failure) {
                            fixture.close();
                            throw failure;
                        }
                    });
                } catch (RuntimeException | Error failure) {
                    fixture.close();
                    throw failure;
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
        for (var name : List.of("barrel", "furnace", "dispenser", "dropper", "tnt", "redstone_block")) {
            var key = Identifier.withDefaultNamespace(name);
            var block = BuiltInRegistries.BLOCK.getOptional(key).orElseThrow();
            helper.assertTrue(materials.contains(key.toString()) && WorkshopStates.validSwatch(key.toString())
                            && WorkshopStates.supported(block.defaultBlockState()), "Missing usable cube: " + key);
        }
        for (var name : List.of("barrier", "light", "structure_void", "command_block", "structure_block", "jigsaw",
                "bedrock", "spawner", "trial_spawner", "vault", "suspicious_gravel", "suspicious_sand")) {
            var key = Identifier.withDefaultNamespace(name);
            var block = BuiltInRegistries.BLOCK.getOptional(key).orElseThrow();
            helper.assertTrue(!materials.contains(key.toString()) && !WorkshopStates.validSwatch(key.toString())
                            && !WorkshopStates.supported(block.defaultBlockState()),
                    "Protected block exposed as a building material or editable source: " + key);
        }
    }

    private MaterialFreedomTests(GameTestHelper helper, SurvivalPlayer fixture) {
        this.helper = helper;
        this.fixture = fixture;
        this.player = fixture.player();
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

        // Paint just the center slab with a one-block box.
        helper.setBlock(CENTER, Blocks.STONE_SLAB);
        var center = helper.absolutePos(CENTER);
        long ticket = ++id;
        BrushService.dispatch(player, new Request("box_start", 0, null, center, Direction.SOUTH, ticket));
        var surface = BrushService.dispatch(player, new Request("box_finish", ticket, null, center, Direction.SOUTH, ++id));
        var log = paintWith(surface, LOG);
        helper.assertTrue(Set.copyOf(BrushService.outline(player)).equals(Set.of(center))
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
        return offer(target, Direction.SOUTH, false, steps);
    }

    private Vec3 aim(BlockPos target, Direction face) {
        var hit = helper.absolutePos(target);
        var aim = Vec3.atCenterOf(hit).relative(face, .5);
        if (helper.getBlockState(target).is(CARPET)) aim = aim.add(0, -15.0 / 32, 0);
        player.lookAt(Anchor.EYES, aim);
        var ray = ToolTarget.pick(player);
        helper.assertTrue(ray != null && ray.getBlockPos().equals(hit) && ray.getDirection() == face,
                "Expected unobstructed " + face + " face at " + target);
        return ray.getLocation();
    }

    private MalletPreview offer(BlockPos target, Direction face, boolean alternate, Step... steps) {
        var preview = MalletService.offer(player, ++id, helper.absolutePos(target), face, List.of(steps),
                aim(target, face), alternate);
        action(Action.DISPLAY);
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
        helper.assertTrue(hover.stop() == ExtrudeStop.OBSTACLE && Set.copyOf(hover.candidate()).equals(wall),
                "Expected a fresh Obstacle Extrude over the mixed face: " + hover);
        action(Action.SELECT);
        var full = offer(CENTER, new Step("stop", ExtrudeStop.MANUAL.choice()), new Step("height", 1));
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

    private void outlineBox() {
        ToolItem.setMode(player, "outline");
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Blocks.COBBLESTONE.asItem(), 20));
        var support = LAST.east().south(3);
        helper.setBlock(support, Blocks.STONE);
        var journal = BuildService.journal(helper.getLevel());
        var before = journal.load();
        for (boolean cancel : List.of(true, false)) {
            var start = offer(FIRST, Direction.SOUTH, true);
            helper.assertTrue(start.vertices().isEmpty(), "Outline retained its cancelled first corner");
            action(Action.POINT);
            var frame = offer(support, Direction.WEST, true);
            helper.assertTrue(frame.message().isEmpty() && frame.costs().equals(Map.of("minecraft:cobblestone", 20)),
                    "Expected twelve edges of a 3x3x3 frame: " + frame);
            action(Action.ANCHOR);
            if (cancel) action(Action.CANCEL);
            action(Action.BUILD);
            action(Action.BUILD);
            checkFrame(!cancel);
            if (cancel) helper.assertTrue(before.equals(journal.load()), "Cancelled Outline wrote history");
        }
        replay(false);
        checkFrame(false);
        helper.assertBlockPresent(Blocks.STONE, support);
        helper.setBlock(support, Blocks.AIR);
    }

    private void checkFrame(boolean built) {
        // Two open 3x3 rings and four single-block struts between them.
        for (var p : BlockPos.betweenClosed(FIRST.south(), LAST.south(3))) {
            boolean x = p.getX() != CENTER.getX(), y = p.getY() != CENTER.getY();
            boolean edge = p.getZ() == CENTER.getZ() + 2 ? x && y : x || y;
            helper.assertBlockPresent(built && edge ? Blocks.COBBLESTONE : Blocks.AIR, p);
        }
        helper.assertTrue(player.getInventory().countItem(Blocks.COBBLESTONE.asItem()) == (built ? 0 : 20),
                "Outline payment or refund changed");
        checkWall(0, PAINTED);
        balance(8, 8, 1);
    }

    private void boxSelections() {
        // A 3x2x2 volume. The protruding stone hides one of the six wall blocks. Five cells are air.
        helper.setBlock(FRONT, Blocks.STONE);
        var cells = BOX.stream().map(helper::absolutePos).collect(Collectors.toSet());
        extrudeBox();
        brushBoxes(cells);
        helper.setBlock(FRONT, Blocks.AIR);
        equip("mallet");
    }

    private void extrudeBox() {
        ToolItem.setMode(player, "extrude");
        offer(FIRST, Direction.SOUTH, true);
        action(Action.POINT);
        var end = offer(FRONT, Direction.WEST, true);
        var outer = BOX.stream().filter(p -> !p.equals(CENTER.east())).map(helper::absolutePos).collect(Collectors.toSet());
        helper.assertTrue(end.stop() == ExtrudeStop.OBSTACLE && Set.copyOf(end.candidate()).equals(outer),
                "Expected a fresh Obstacle Box over the outer six blocks: " + end);
        action(Action.SELECT);
        player.lookAt(Anchor.EYES, player.getEyePosition().add(0, 10, 0));
        // The shared GameTest plot has a barrier ceiling. Open only the block above the player.
        var cap = ToolTarget.pick(player);
        var level = helper.getLevel();
        var ceiling = cap == null ? null : level.getBlockState(cap.getBlockPos());
        if (cap != null) {
            helper.assertTrue(ceiling.is(Blocks.BARRIER), "Unexpected block overhead: " + ceiling);
            level.setBlock(cap.getBlockPos(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }
        try {
            helper.assertTrue(ToolTarget.pick(player) == null, "Expected sky after second corner");
            long pin = id;
            MalletService.packet(player, new BrushPackets.Adjust(++id, helper.absolutePos(FRONT), Direction.WEST,
                    List.of(new Step("stop", ExtrudeStop.MANUAL.choice()), new Step("height", 1)), pin, true));
            action(Action.DISPLAY);
            action(Action.BUILD);
        } finally {
            if (cap != null) level.setBlock(cap.getBlockPos(), ceiling, Block.UPDATE_ALL);
        }
        // SOUTH from the first face, including the run that starts a block further out.
        checkWall(0, PAINTED);
        for (var p : BlockPos.betweenClosed(FIRST, LAST)) {
            var expected = p.getY() == LAST.getY() ? Blocks.AIR.defaultBlockState()
                    : p.equals(CENTER) ? PAINTED : Blocks.STONE.defaultBlockState();
            helper.assertTrue(helper.getBlockState(p.south()) == expected, "Wrong Extrude layer at " + p.south());
            helper.assertBlockPresent(p.south().equals(FRONT) ? Blocks.STONE : Blocks.AIR, p.south(2));
        }
        balance(3, 8, 0);
        replay(false);
        checkBoxRestored();
        checkWall(2, null);
    }

    private void checkBoxRestored() {
        checkWall(0, PAINTED);
        for (var p : BlockPos.betweenClosed(FIRST.south(), LAST.south()))
            helper.assertBlockPresent(p.equals(FRONT) ? Blocks.STONE : Blocks.AIR, p);
        balance(8, 8, 1);
    }

    private Runnable extrudeThroughVegetation() {
        var dirt = CENTER.south(4).above(2);
        var coarseDirt = dirt.east();
        var step = coarseDirt.east().below();
        var capped = dirt.west();
        var tallGround = coarseDirt.north();
        helper.setBlock(dirt, Blocks.DIRT);
        helper.setBlock(dirt.above(), Blocks.SHORT_GRASS);
        helper.setBlock(coarseDirt, Blocks.COARSE_DIRT);
        helper.setBlock(coarseDirt.above(), Blocks.FERN);
        helper.setBlock(step, Blocks.DIRT);
        helper.setBlock(step.above(), Blocks.SHORT_GRASS);
        helper.setBlock(capped, Blocks.DIRT);
        helper.setBlock(capped.above(), Blocks.STONE);
        helper.setBlock(tallGround, Blocks.DIRT);
        var tallGrass = Blocks.TALL_GRASS.defaultBlockState();
        helper.setBlock(tallGround.above(), tallGrass.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER));
        helper.setBlock(tallGround.above(2), tallGrass.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER));

        var inventory = player.getInventory();
        helper.assertTrue(inventory.add(new ItemStack(Items.DIRT, 2))
                        && inventory.add(new ItemStack(Items.COARSE_DIRT, 1)), "Could not fund the terrain extrusion");
        equip("mallet");
        ToolItem.setMode(player, "extrude");
        checkPartialSurfaceBridge();
        var level = helper.getLevel();
        var journal = BuildService.journal(level);
        var before = journal.load().timelines().get(player.getUUID());
        var target = helper.absolutePos(dirt);
        var other = helper.absolutePos(coarseDirt);
        var third = helper.absolutePos(tallGround);
        var sheep = helper.spawn(SHEEP, tallGround.above());
        var sheepStart = Vec3.atBottomCenterOf(third.above());
        sheep.setPos(sheepStart.x, sheepStart.y, sheepStart.z);
        sheep.setNoAi(true);
        var dog = helper.spawn(WOLF, coarseDirt.above());
        var dogStart = Vec3.atBottomCenterOf(other.above());
        dog.setPos(dogStart.x, dogStart.y, dogStart.z);
        dog.tame(player);
        dog.setNoAi(true);
        dog.setOrderedToSit(true);
        dog.setInSittingPose(true);
        float sheepHealth = sheep.getHealth();
        float dogHealth = dog.getHealth();
        Runnable animalsStayed = () -> helper.assertTrue(sheep.position().equals(sheepStart)
                        && dog.position().equals(dogStart) && dog.isOrderedToSit() && dog.isInSittingPose(),
                "Preview or refused Extrude moved an animal or stood up the dog");
        Runnable animalsLifted = () -> helper.assertTrue(sheep.position().distanceTo(sheepStart.add(0, 1, 0)) < .01
                        && dog.position().distanceTo(dogStart.add(0, 1, 0)) < .01 && dog.isOrderedToSit() && dog.isInSittingPose()
                        && sheep.getHealth() == sheepHealth && dog.getHealth() == dogHealth,
                "Extrude should leave both animals safely on top and keep the dog sitting");
        var home = player.position();
        player.setPos(target.getX() + .5, target.getY() + 2, target.getZ() + .5);
        try {
            var aim = Vec3.atCenterOf(target);
            player.lookAt(Anchor.EYES, aim);
            var vanilla = level.clip(new ClipContext(player.getEyePosition(), aim,
                    ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
            helper.assertTrue(vanilla.getBlockPos().equals(target.above()), "The test ray should hit short grass first");
            var ray = ToolTarget.pick(player);
            helper.assertTrue(ray != null && ray.getBlockPos().equals(target) && ray.getDirection() == Direction.UP,
                    "Extrude should aim through short grass to the dirt's top face");

            offerRaisedGround(target, other, third, ray.getLocation(), ExtrudeStop.MANUAL);
            animalsStayed.run();
            helper.setBlock(coarseDirt.above(), Blocks.STONE);
            // Keep the exact displayed offer. A fresh preview would hide the stale destination.
            action(Action.BUILD);
            animalsStayed.run();
            checkRaisedGround(dirt, coarseDirt, step, capped, Blocks.SHORT_GRASS, Blocks.STONE, 1);
            checkTallGrass(tallGround, false);
            helper.assertTrue(before.equals(journal.load().timelines().get(player.getUUID())),
                    "Refusing the changed Extrude destination altered history");

            helper.setBlock(coarseDirt.above(), Blocks.FERN);
            offerRaisedGround(target, other, third, ray.getLocation(), ExtrudeStop.PLAYER);
            animalsStayed.run();
            action(Action.BUILD);
            animalsLifted.run();
            checkRaisedGround(dirt, coarseDirt, step, capped, Blocks.DIRT, Blocks.COARSE_DIRT, 0);
            checkTallGrass(tallGround, true);
            replay(false);
            checkRaisedGround(dirt, coarseDirt, step, capped, Blocks.SHORT_GRASS, Blocks.FERN, 1);
            checkTallGrass(tallGround, false);
            replay(true);
            checkRaisedGround(dirt, coarseDirt, step, capped, Blocks.DIRT, Blocks.COARSE_DIRT, 0);
            checkTallGrass(tallGround, true);
        } finally {
            player.setPos(home.x, home.y, home.z);
        }
        return () -> {
            animalsLifted.run();
            checkRaisedGround(dirt, coarseDirt, step, capped, Blocks.DIRT, Blocks.COARSE_DIRT, 0);
            checkTallGrass(tallGround, true);
            sheep.discard();
            dog.discard();
        };
    }

    private void checkPartialSurfaceBridge() {
        var start = CENTER.north().above(3);
        var bridge = start.east();
        var end = bridge.east();
        helper.setBlock(start, Blocks.STONE);
        helper.setBlock(bridge, Blocks.STONE_SLAB);
        helper.setBlock(end, Blocks.ANDESITE);
        var at = helper.absolutePos(start);
        var first = new Point(at.getX(), at.getY(), at.getZ());
        var slab = first.offset(1, 0, 0);
        var last = first.offset(2, 0, 0);
        var up = new Point(0, 1, 0);
        var world = new BuildService.World(helper.getLevel(), player);
        helper.assertTrue(SurfaceFinder.scan(world, first, up).keySet().equals(Set.of(first)),
                "A bottom slab connected two exposed full blocks during Extrude surface selection");
        helper.assertTrue(SurfaceFinder.scan(world, slab, up).keySet().equals(Set.of(slab)),
                "An explicit slab selection should select exactly the slab");
        helper.assertTrue(SurfaceFinder.scan(world, last, up).keySet().equals(Set.of(last)),
                "The full block beyond the slab should be exposed and individually selectable");

        helper.setBlock(bridge.below(), Blocks.DIRT);
        helper.setBlock(bridge, Blocks.SHORT_GRASS);
        helper.assertBlockPresent(Blocks.SHORT_GRASS, bridge);
        helper.assertTrue(SurfaceFinder.scan(world, first, up).keySet().equals(Set.of(first)),
                "Short grass in the source plane connected two exposed full blocks during Extrude surface selection");

        var fenceRow = start.south(2);
        helper.setBlock(fenceRow.east(2), Blocks.STONE_SLAB);
        helper.setBlock(fenceRow.south(), Blocks.STONE);
        helper.setBlock(fenceRow, Blocks.OAK_FENCE.defaultBlockState()
                .setValue(BlockStateProperties.EAST, true).setValue(BlockStateProperties.SOUTH, true));
        helper.setBlock(fenceRow.east(), Blocks.SPRUCE_FENCE.defaultBlockState().setValue(BlockStateProperties.WEST, true));
        helper.assertTrue(helper.getBlockState(fenceRow).getValue(BlockStateProperties.EAST)
                        && helper.getBlockState(fenceRow.east()).getValue(BlockStateProperties.WEST),
                "The oak and spruce fence posts should connect in the fixture");
        var oak = first.offset(0, 0, 2);
        var spruce = oak.offset(1, 0, 0);
        var fences = Set.of(oak, spruce);
        helper.assertTrue(SurfaceFinder.scan(world, oak, up).keySet().equals(fences)
                        && SurfaceFinder.scan(world, spruce, up).keySet().equals(fences),
                "A fence seed should select both fence materials without including the adjacent slab or full block");
    }

    private void offerRaisedGround(BlockPos first, BlockPos second, BlockPos third, Vec3 hit, ExtrudeStop stop) {
        var selection = Set.of(first, second, third);
        // Delayed server tests cannot read the mock client's outbound queue synchronously.
        var hover = MalletService.offer(player, ++id, first, Direction.UP, List.of(), hit);
        helper.assertTrue(hover.message().isEmpty() && Set.copyOf(hover.candidate()).equals(selection),
                "Expected only the three exposed ground blocks beneath the vegetation: " + hover);
        long pin = id;
        action(Action.DISPLAY);
        action(Action.SELECT);
        var stopStep = new Step("stop", stop.choice());
        var steps = stop.manualDistance() ? List.of(stopStep, new Step("height", 1)) : List.of(stopStep);
        var preview = MalletService.offer(player, ++id, first, Direction.UP, steps, hit);
        helper.assertTrue(preview.message().isEmpty() && preview.blocked().isEmpty() && !preview.creative()
                        && preview.stop() == stop
                        && Set.copyOf(preview.selected()).equals(selection)
                        && preview.placements().equals(Map.of(
                                new Point(first.getX(), first.getY() + 1, first.getZ()), "minecraft:dirt",
                                new Point(second.getX(), second.getY() + 1, second.getZ()), "minecraft:coarse_dirt",
                                new Point(third.getX(), third.getY() + 1, third.getZ()), "minecraft:dirt"))
                        && preview.costs().equals(Map.of("minecraft:dirt", 2, "minecraft:coarse_dirt", 1)),
                "Expected a paid one-layer Extrude through all three plants: " + preview);
        // Request the same plan through the pin used by BUILD. The close blocker is changed only after DISPLAY.
        MalletService.packet(player, new BrushPackets.Adjust(++id, first, Direction.UP, List.of(), pin));
        helper.assertTrue(MalletService.accept(player, id), "Expected the selected terrain preview to be displayable: " + stop);
    }

    private void checkRaisedGround(BlockPos dirt, BlockPos coarseDirt, BlockPos step, BlockPos capped,
                                   Block dirtTop, Block coarseDirtTop, int stock) {
        helper.assertBlockPresent(dirtTop, dirt.above());
        helper.assertBlockPresent(coarseDirtTop, coarseDirt.above());
        helper.assertBlockPresent(Blocks.DIRT, dirt);
        helper.assertBlockPresent(Blocks.COARSE_DIRT, coarseDirt);
        helper.assertBlockPresent(Blocks.DIRT, step);
        helper.assertBlockPresent(Blocks.SHORT_GRASS, step.above());
        helper.assertBlockPresent(Blocks.AIR, step.above(2));
        helper.assertBlockPresent(Blocks.STONE, capped.above());
        var inventory = player.getInventory();
        helper.assertTrue(inventory.countItem(Items.DIRT) == stock * 2 && inventory.countItem(Items.COARSE_DIRT) == stock
                        && inventory.countItem(Blocks.SHORT_GRASS.asItem()) == 0 && inventory.countItem(Blocks.FERN.asItem()) == 0
                        && inventory.countItem(Blocks.TALL_GRASS.asItem()) == 0,
                "Terrain Extrude or replay charged the wrong materials or refunded a plant");
        helper.assertEntityNotPresent(BuiltInRegistries.ENTITY_TYPE.getOptional(Identifier.parse("minecraft:item")).orElseThrow());
    }

    private void checkTallGrass(BlockPos ground, boolean raised) {
        helper.assertBlockPresent(Blocks.DIRT, ground);
        if (raised) {
            helper.assertBlockPresent(Blocks.DIRT, ground.above());
            helper.assertBlockPresent(Blocks.AIR, ground.above(2));
        } else {
            var tallGrass = Blocks.TALL_GRASS.defaultBlockState();
            helper.assertTrue(helper.getBlockState(ground.above()) == tallGrass.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER)
                            && helper.getBlockState(ground.above(2)) == tallGrass.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER),
                    "Expected both tall grass halves over the original terrain");
        }
    }

    private void buildThroughClearance() {
        var middle = FIRST.east().south(2);
        var left = middle.west();
        var right = middle.east();
        var row = List.of(left, middle, right);
        prepareClearanceLine(row);
        var level = helper.getLevel();
        var itemPos = Vec3.atBottomCenterOf(helper.absolutePos(middle));
        var keepsake = new ItemStack(Items.DIAMOND, 2);
        keepsake.set(DataComponents.CUSTOM_NAME, Component.literal("Left on the ground"));
        var drop = new ItemEntity(level, itemPos.x, itemPos.y, itemPos.z, keepsake.copy());
        drop.setPickUpDelay(200);
        level.addFreshEntity(drop);
        var bounds = new AABB(helper.absolutePos(middle)).inflate(3);
        Runnable checkDrops = () -> helper.assertTrue(level.getEntitiesOfClass(ItemEntity.class, bounds).equals(List.of(drop))
                        && ItemStack.matches(drop.getItem(), keepsake), "Line removed a ground item or created a clearance drop");

        var original = List.of(Blocks.DANDELION.defaultBlockState(), Blocks.PINK_PETALS.defaultBlockState(),
                Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, 2));
        for (int i = 0; i < row.size(); i++) helper.setBlock(row.get(i), original.get(i));
        var inventory = player.getInventory();
        int cobble = inventory.countItem(Items.COBBLESTONE);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.COBBLESTONE, 3));
        var quote = clearanceLine(left, right, "flowers, petals and snow");
        helper.assertTrue(quote.message().isEmpty() && quote.blocked().isEmpty()
                        && quote.costs().equals(Map.of("minecraft:cobblestone", 3)),
                "The line should charge only for the three placed blocks through flowers, petals and snow: " + quote);
        assertClearanceRow(row, original);
        checkDrops.run();
        finishClearanceLine(right);
        var cobbled = List.of(Blocks.COBBLESTONE.defaultBlockState(), Blocks.COBBLESTONE.defaultBlockState(),
                Blocks.COBBLESTONE.defaultBlockState());
        assertClearanceRow(row, cobbled);
        checkDrops.run();
        helper.assertTrue(inventory.countItem(Items.COBBLESTONE) == cobble, "The line should spend exactly three cobblestone");
        replay(false);
        assertClearanceRow(row, original);
        checkDrops.run();
        helper.assertTrue(inventory.countItem(Items.COBBLESTONE) == cobble + 3, "Undo should return exactly three cobblestone");
        replay(true);
        assertClearanceRow(row, cobbled);
        checkDrops.run();
        replay(false);
        drop.discard();

        helper.setBlock(left, Blocks.WATER);
        helper.setBlock(middle, Blocks.WATER);
        helper.setBlock(right.below(), Blocks.FARMLAND);
        // A short crop leaves the support face visible and exercises the same crop protection.
        var wheat = Blocks.WHEAT.defaultBlockState().setValue(BlockStateProperties.AGE_7, 3);
        helper.setBlock(right, wheat);
        var slab = Blocks.COBBLESTONE_SLAB.defaultBlockState();
        var wetSlab = slab.setValue(BlockStateProperties.WATERLOGGED, true);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.COBBLESTONE_SLAB, 3));
        var wetQuote = clearanceLine(left, right, "loose water and wheat");
        helper.assertTrue(wetQuote.blocked().equals(List.of(helper.absolutePos(right)))
                        && wetQuote.costs().equals(Map.of("minecraft:cobblestone_slab", 2)),
                "Placing over loose water should preserve the wheat and charge for two waterlogged slabs: " + wetQuote);
        finishClearanceLine(right);
        assertClearanceRow(row, List.of(wetSlab, wetSlab, wheat));
        replay(false);
        assertClearanceRow(row, List.of(Blocks.WATER.defaultBlockState(), Blocks.WATER.defaultBlockState(), wheat));
        replay(true);
        assertClearanceRow(row, List.of(wetSlab, wetSlab, wheat));

        // Retry the same geometry with a full block. An existing waterlogged slab is a structure.
        helper.setBlock(middle, Blocks.WATER);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.COBBLESTONE, 3));
        var dryQuote = clearanceLine(left, right, "waterlogged slab, loose water and wheat");
        helper.assertTrue(Set.copyOf(dryQuote.blocked()).equals(Set.of(helper.absolutePos(left), helper.absolutePos(right)))
                        && dryQuote.costs().equals(Map.of("minecraft:cobblestone", 1)),
                "A waterlogged slab and wheat should block just their cells: " + dryQuote);
        finishClearanceLine(right);
        assertClearanceRow(row, List.of(wetSlab, Blocks.COBBLESTONE.defaultBlockState(), wheat));
    }

    private void buildAroundTrappedAnimal() {
        var middle = FIRST.east().south(2);
        var left = middle.west();
        var right = middle.east();
        var row = List.of(left, middle, right);
        prepareClearanceLine(row);
        for (var cell : row) helper.setBlock(cell, Blocks.AIR);
        helper.setBlock(middle.south(), Blocks.STONE);
        helper.setBlock(middle.south().above(), Blocks.STONE);
        helper.setBlock(middle.north().above(), Blocks.STONE);
        helper.setBlock(middle.above(), Blocks.AIR);
        for (var cell : row) helper.setBlock(cell.above(2), Blocks.STONE);
        for (var end : List.of(left.west(), right.east())) {
            helper.setBlock(end, Blocks.STONE);
            helper.setBlock(end.above(), Blocks.STONE);
        }
        helper.setBlock(middle.south(2).below(), Blocks.STONE);
        var sheep = helper.spawn(SHEEP, middle);
        var origin = Vec3.atBottomCenterOf(helper.absolutePos(middle));
        sheep.setPos(origin.x, origin.y, origin.z);
        sheep.setNoAi(true);
        helper.assertTrue(sheep.position().equals(origin) && helper.getLevel().noCollision(sheep, sheep.getBoundingBox()),
                "The test sheep must fit in the pen before the future line closes the sides");
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.COBBLESTONE, 3));
        var inventory = player.getInventory();
        int stock = inventory.countItem(Items.COBBLESTONE);
        var level = helper.getLevel();
        var journal = BuildService.journal(level);
        var before = journal.load().timelines().get(player.getUUID());
        try {
            var sealed = clearanceLine(left, right, "sealed sheep pen");
            helper.assertTrue(sealed.message().isEmpty() && sealed.blocked().equals(List.of(helper.absolutePos(middle)))
                            && sealed.costs().equals(Map.of("minecraft:cobblestone", 2)),
                    "The sealed pen should skip the sheep's cell and quote the other two: " + sealed);
            helper.assertTrue(sheep.position().equals(origin), "Preview moved the sheep before confirmation");
            finishClearanceLine(right);
            helper.assertTrue(sheep.position().equals(origin) && sheep.getHealth() == sheep.getMaxHealth(),
                    "The partial line must keep the sheep where it was");
            assertClearanceRow(row, List.of(Blocks.COBBLESTONE.defaultBlockState(), Blocks.AIR.defaultBlockState(),
                    Blocks.COBBLESTONE.defaultBlockState()));
            helper.assertTrue(inventory.countItem(Items.COBBLESTONE) == stock - 2
                            && journal.load().timelines().get(player.getUUID()).undo().size() == before.undo().size() + 1
                            && level.getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(middle)).inflate(3)).isEmpty(),
                    "The partial line must charge its two placements, record one undo and produce no drops");
            replay(false);
            for (var cell : row) helper.assertBlockPresent(Blocks.AIR, cell);
            helper.assertTrue(inventory.countItem(Items.COBBLESTONE) == stock, "Undo must refund both placements");

            helper.setBlock(middle.above(2), Blocks.AIR);
            var open = clearanceLine(left, right, "opened sheep pen");
            helper.assertTrue(open.message().isEmpty() && open.costs().equals(Map.of("minecraft:cobblestone", 3)),
                    "The same line should be confirmable once the sheep has room above: " + open);
            helper.assertTrue(sheep.position().equals(origin), "The recovered preview lifted the sheep before confirmation");
            finishClearanceLine(right);
            for (var cell : row) helper.assertBlockPresent(Blocks.COBBLESTONE, cell);
            helper.assertTrue(sheep.position().distanceTo(origin.add(0, 1, 0)) < .01
                            && sheep.getHealth() == sheep.getMaxHealth() && inventory.countItem(Items.COBBLESTONE) == stock - 3,
                    "Accepted line should lift the same sheep one block and pay for exactly three blocks");
        } finally {
            sheep.discard();
        }
    }

    private void moveWallBesideAnimal() {
        var destination = FIRST.east().south(2);
        var source = destination.west();
        var level = helper.getLevel();
        for (var cell : List.of(source, destination, destination.south())) {
            helper.setBlock(cell.below(), Blocks.DIRT);
            helper.setBlock(cell, Blocks.AIR);
            helper.setBlock(cell.above(), Blocks.AIR);
        }
        helper.setBlock(source, Blocks.STONE);
        helper.setBlock(source.above(), Blocks.STONE);
        helper.setBlock(destination, Blocks.DANDELION);
        prepareSouthApproach(source);
        var sheep = helper.spawn(SHEEP, destination);
        var origin = Vec3.atBottomCenterOf(helper.absolutePos(destination));
        sheep.setPos(origin.x, origin.y, origin.z);
        sheep.setNoAi(true);
        player.setPos(origin.x - 1, origin.y, origin.z + 2);
        try {
            ToolItem.setMode(player, "move");
            offer(source);
            action(Action.POINT);
            offer(source.above());
            action(Action.ANCHOR);
            var preview = offer(source.above(), new Step("moveX", 1));
            helper.assertTrue(preview.message().isEmpty() && preview.blocked().isEmpty() && preview.costs().isEmpty()
                            && sheep.position().equals(origin), "Two-high Move should preview without moving the sheep: " + preview);
            action(Action.BUILD);
            helper.assertBlockPresent(Blocks.AIR, source);
            helper.assertBlockPresent(Blocks.AIR, source.above());
            helper.assertBlockPresent(Blocks.STONE, destination);
            helper.assertBlockPresent(Blocks.STONE, destination.above());
            helper.assertTrue(Math.abs(sheep.getY() - origin.y) < .01 && sheep.position().distanceTo(origin) < 2
                            && !sheep.position().equals(origin) && level.noCollision(sheep, sheep.getBoundingBox())
                            && sheep.getHealth() == sheep.getMaxHealth(), "Moving a two-high wall should nudge the sheep to a clear side");
        } finally {
            sheep.discard();
        }
    }

    private void prepareClearanceLine(List<BlockPos> row) {
        equip("mallet");
        ToolItem.setMode(player, "line");
        for (var cell : row) {
            helper.setBlock(cell, Blocks.AIR);
            helper.setBlock(cell.below(), Blocks.DIRT);
            helper.setBlock(cell.north(), Blocks.STONE);
        }
        prepareSouthApproach(row.getFirst());
        prepareSouthApproach(row.getLast());
    }

    private void prepareSouthApproach(BlockPos target) {
        for (var cell : List.of(target.south(), target.south(2))) {
            helper.setBlock(cell, Blocks.AIR);
            helper.setBlock(cell.above(), Blocks.AIR);
            helper.setBlock(cell.below(), Blocks.STONE);
        }
    }

    private MalletPreview clearanceLine(BlockPos left, BlockPos right, String scenario) {
        clearanceLineEndpoint(left, scenario);
        action(Action.POINT);
        return clearanceLineEndpoint(right, scenario);
    }

    private MalletPreview clearanceLineEndpoint(BlockPos cell, String scenario) {
        var support = helper.absolutePos(cell.north());
        // Use the upper part of the support's south face so the ray passes above the crop and slab.
        player.setPos(support.getX() + .5, support.getY(), support.getZ() + 3.5);
        player.lookAt(Anchor.EYES, Vec3.atCenterOf(support).add(0, .375, .5));
        var ray = ToolTarget.pick(player);
        helper.assertTrue(ray != null && ray.getBlockPos().equals(support) && ray.getDirection() == Direction.SOUTH,
                scenario + ": expected the south face of " + support + " from " + player.getEyePosition()
                        + ", hit " + (ray == null ? "nothing" : ray.getDirection() + " face of " + ray.getBlockPos()
                        + " with " + helper.getLevel().getBlockState(ray.getBlockPos())));
        var preview = MalletService.offer(player, ++id, support, Direction.SOUTH, List.of(), ray.getLocation());
        action(Action.DISPLAY);
        return preview;
    }

    private void finishClearanceLine(BlockPos right) {
        var result = MalletService.click(player, helper.absolutePos(right.north()), Direction.SOUTH);
        helper.assertTrue("OK".equals(result), "Clearance line failed: " + result);
    }

    private void assertClearanceRow(List<BlockPos> row, List<BlockState> expected) {
        for (int i = 0; i < row.size(); i++) {
            var pos = row.get(i);
            helper.assertTrue(helper.getBlockState(pos) == expected.get(i),
                    "Expected exact state " + expected.get(i) + " at " + pos + ", got " + helper.getBlockState(pos));
        }
    }

    private BrushPackets.Result brushCorner(String action, long first, BlockPos at, Direction face) {
        aim(at, face);
        BrushService.packet(player, new Request(action, first, null, helper.absolutePos(at), face, ++id));
        for (Object message : fixture.channel().outboundMessages()) {
            if (message instanceof ClientboundCustomPayloadPacket packet && packet.payload() instanceof BrushPackets.Scoped<?> body
                    && body.body() instanceof BrushPackets.Result reply && reply.ticket() == id) return reply;
        }
        //? if >=26.1 {
        throw helper.assertionException("No Paintbrush reply to " + action + " ticket " + id);
        //?} else {
        /*throw new net.minecraft.gametest.framework.GameTestAssertException("No Paintbrush reply to " + action + " ticket " + id);
        *///?}
    }

    private long startBrushBox(BlockPos at) {
        var start = brushCorner("box_start", 0, at, Direction.SOUTH);
        helper.assertTrue(start.aim() == BrushPackets.BOX_START && start.outline().equals(List.of(helper.absolutePos(at)))
                        && BrushService.outline(player).isEmpty(), "Expected just the first corner: " + start);
        return start.ticket();
    }

    private void rejectFinish(long first, String interruption) {
        var reply = brushCorner("box_finish", first, FRONT, Direction.WEST);
        helper.assertTrue(BrushService.outline(player).isEmpty() && reply.preview() == null && reply.outline().isEmpty(),
                "Accepted a stale second corner after " + interruption + ": " + reply);
    }

    private void brushBoxes(Set<BlockPos> cells) {
        equip("paintbrush");
        ToolItem.setMode(player, "paint");
        var journal = BuildService.journal(helper.getLevel());
        var before = journal.load();
        var cancelled = startBrushBox(FIRST);
        BrushService.packet(player, new Request("box_cancel", cancelled, null, null, null));
        rejectFinish(cancelled, "Escape");

        var changed = startBrushBox(FIRST);
        helper.setBlock(FIRST, Blocks.DIAMOND_ORE);
        rejectFinish(changed, "replacing the first block");
        helper.assertBlockPresent(Blocks.DIAMOND_ORE, FIRST);
        helper.setBlock(FIRST, Blocks.STONE);

        var swapped = startBrushBox(FIRST);
        var original = player.getMainHandItem();
        player.setItemInHand(InteractionHand.MAIN_HAND, original.copy());
        ToolItem.tick(player);
        player.setItemInHand(InteractionHand.MAIN_HAND, original);
        // Finish with the original item before a hover, mode change or fresh click can clear a leaked corner.
        rejectFinish(swapped, "swapping an identical brush into the same slot and back");
        checkBoxRestored();
        helper.assertTrue(before.equals(journal.load()), "Interrupted brush boxes wrote history");

        for (var mode : List.of("paint", "texture")) {
            if (!mode.equals("paint")) ToolItem.setMode(player, mode);
            long first;
            if (mode.equals("texture")) {
                // A would select only the center, its east neighbor and FRONT. B must keep all seven cells.
                var older = startBrushBox(CENTER);
                BrushService.packet(player, new Request("box_cancel", older, null, null, null));
                first = startBrushBox(FIRST);
                rejectFinish(older, "starting a newer Box");
            } else first = startBrushBox(FIRST);
            var result = brushCorner("box_finish", first, FRONT, Direction.WEST);
            var preview = result.preview();
            helper.assertTrue(preview != null && preview.settings().wheelMode().equals(mode)
                            && preview.face() == Direction.SOUTH && Set.copyOf(result.outline()).equals(cells),
                    "Expected the seven non-air cells and the first face in " + mode + ": " + result);
            if (mode.equals("texture")) helper.assertTrue(preview.settings().mix().equals(List.of(STONE, LOG)),
                    "Texture did not sample the mixed Box");
            var settings = BrushSettings.defaults(mode, List.of(ORE), 71);
            var quote = BrushService.dispatch(player, new Request("update", preview.id(), settings, null, null));
            var costs = Map.of(ORE, 7, LOG, -1, STONE, -6);
            helper.assertTrue(quote.message().isEmpty() && quote.costs().equals(costs), "Wrong Box exchange: " + quote);
            BrushService.packet(player, new Request("seen", quote.id(), null, null, null));
            BrushService.packet(player, new Request("confirm", quote.id(), null, null, null));
            helper.assertTrue(BrushService.outline(player).isEmpty(), "Confirmed Box retained a selection");
            for (var p : BlockPos.betweenClosed(FIRST, LAST.south())) {
                var expected = p.getZ() == FRONT.getZ() && !p.equals(FRONT) ? Blocks.AIR : Blocks.STONE;
                if (BOX.contains(p)) expected = Blocks.DIAMOND_ORE;
                helper.assertBlockPresent(expected, p);
            }
            balance(14, 1, 2);
            replay(false);
            checkBoxRestored();
        }
    }

    private void protectContainer() {
        helper.setBlock(CENTER, Blocks.BARREL);
        var original = helper.getBlockState(CENTER);
        var barrel = (RandomizableContainerBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(CENTER));
        barrel.setLootTable(BuiltInLootTables.SIMPLE_DUNGEON);
        barrel.setLootTableSeed(541L);
        var journal = BuildService.journal(helper.getLevel());
        var before = journal.load();
        var cut = box("break");
        helper.assertTrue(!cut.message().isEmpty() && cut.blocked().contains(helper.absolutePos(CENTER)),
                "Break offered a box containing unopened loot: " + cut);
        action(Action.BUILD);
        checkWall(0, original);
        helper.assertTrue(barrel == helper.getLevel().getBlockEntity(helper.absolutePos(CENTER))
                        && BuiltInLootTables.SIMPLE_DUNGEON.equals(barrel.getLootTable())
                        && barrel.getLootTableSeed() == 541L && before.equals(journal.load()),
                "Rejected Break changed the barrel, resolved its loot or changed history");
        balance(8, 8, 1);
        barrel.setLootTable(null); // Keep fixture teardown from generating loot.
    }

    private Runnable rotateBookshelf() {
        var level = helper.getLevel();
        var pos = helper.absolutePos(CENTER.east(2).north().above());
        var north = Blocks.CHISELED_BOOKSHELF.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH);
        var east = north.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST);
        level.setBlock(pos, north, Block.UPDATE_ALL);
        var book = new ItemStack(Items.BOOK);
        book.set(DataComponents.CUSTOM_NAME, Component.literal("Workshop notes"));
        ((Container) level.getBlockEntity(pos)).setItem(0, book.copy());
        checkShelf(pos, Direction.NORTH, book);
        var point = new Point(pos.getX(), pos.getY(), pos.getZ());
        var plan = new Plan("edit", List.of(new Plan.Change(point,
                new Cell(WorkshopStates.encode(north), null), new Cell(WorkshopStates.encode(east), null))));
        helper.assertTrue(plan.costs().isEmpty(), "Turning the shelf should be free");
        BuildService.engine(level).apply(player.getUUID(), player.isCreative(), new BuildService.World(level, player),
                PlayerMaterials.resolve(player), plan);
        checkShelf(pos, Direction.EAST, book);
        replay(false);
        checkShelf(pos, Direction.NORTH, book);
        replay(true);
        checkShelf(pos, Direction.EAST, book);
        return () -> checkShelf(pos, Direction.EAST, book);
    }

    private void checkShelf(BlockPos pos, Direction facing, ItemStack book) {
        var level = helper.getLevel();
        var state = level.getBlockState(pos);
        helper.assertTrue(state.is(Blocks.CHISELED_BOOKSHELF) && state.getValue(BlockStateProperties.HORIZONTAL_FACING) == facing,
                "Expected a bookshelf facing " + facing + ", found " + state);
        var slots = ChiseledBookShelfBlock.SLOT_OCCUPIED_PROPERTIES;
        for (int i = 0; i < slots.size(); i++)
            helper.assertTrue(state.getValue(slots.get(i)) == (i == 0), "Incorrect occupancy at slot " + i + ": " + state);
        var shelf = (Container) level.getBlockEntity(pos);
        for (int i = 0; i < slots.size(); i++)
            helper.assertTrue(ItemStack.matches(i == 0 ? book : ItemStack.EMPTY, shelf.getItem(i)),
                    "Bookshelf contents changed in slot " + i + " facing " + facing);
        helper.assertTrue(level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2)).isEmpty()
                        && player.getInventory().countItem(Items.BOOK) == 0, "Turning the shelf spilled or refunded the book");
    }

    private void protectProjectedTnt() {
        var level = helper.getLevel();
        var pos = helper.absolutePos(CENTER.west().north().above());
        var tnt = new Point(pos.getX(), pos.getY(), pos.getZ());
        var power = tnt.offset(1, 0, 0);
        var plan = new Plan("edit", List.of(
                new Plan.Change(tnt, Plan.EMPTY, new Cell(WorkshopStates.material(Blocks.TNT), null)),
                new Plan.Change(power, Plan.EMPTY, new Cell(WorkshopStates.material(Blocks.REDSTONE_BLOCK), null))));
        var journal = BuildService.journal(level);
        var before = journal.load();
        var stock = PlayerMaterials.resolve(player);
        var balances = stock.stock();
        try {
            BuildService.engine(level).apply(player.getUUID(), player.isCreative(), new BuildService.World(level, player),
                    (costs, edit) -> { throw new AssertionError("Projected TNT reached payment"); }, plan);
            helper.fail("Allowed TNT and its power source in the same edit");
        } catch (PreviewService.BlockedCell blocked) {
            helper.assertTrue(blocked.point.equals(tnt) && blocked.getMessage().contains("TNT and redstone"),
                    "Wrong projected TNT refusal: " + blocked);
        }
        helper.assertTrue(level.getBlockState(pos).isAir() && level.getBlockState(pos.east()).isAir()
                        && level.getEntitiesOfClass(PrimedTnt.class, new AABB(pos).inflate(2)).isEmpty()
                        && before.equals(journal.load()) && balances.equals(PlayerMaterials.resolve(player).stock()),
                "Rejected TNT edit changed the world, history or materials");
    }

    private void shulkerPayment() {
        var inventory = player.getInventory();
        var saved = new ArrayList<ItemStack>();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) saved.add(inventory.getItem(slot));
        try {
            startBrickPayment(9, 0, 0, 0);
            var full = brickQuote(9);
            assertBrickStock(9, 0, 0, 0);
            var journal = BuildService.journal(helper.getLevel());
            var before = journal.load();

            // Move the original box away after preview. Its replacement is one plain brick short.
            var removedBox = inventory.getItem(PAYMENT_BOX_SLOT);
            inventory.setItem(PAYMENT_BOX_SLOT, brickBox(8));
            var retry = applyBrickQuote(full);
            helper.assertTrue(retry != null && retry.open() && retry.id() > full.id()
                            && retry.settings().equals(full.settings()) && retry.blocks().equals(full.blocks())
                            && retry.message().equals("Missing 1 " + BRICKS) && retry.stock().getOrDefault(BRICKS, 0) == 8,
                    "Apply after shulker removal should reopen the same draft with current stock: " + retry);
            checkWall(0, PAINTED);
            assertBrickStock(8, 0, 0, 0);
            helper.assertTrue(ItemStack.matches(removedBox, brickBox(9)), "Unpaid paint mutated the removed shulker");
            helper.assertTrue(before.equals(journal.load()), "Unpaid shulker paint changed history");

            inventory.setItem(PAYMENT_BOX_SLOT, removedBox);
            // Retry the reopened revision on the same brush without selecting or previewing again.
            finishBrickPayment(retry, 0, 0, 0);

            // A nine-brick edit makes a different slot the last payer in each mixed case.
            checkMixedBrickPayment(6, 1, 3, 5);
            checkMixedBrickPayment(3, 0, 1, 5);
            checkMixedBrickPayment(1, 0, 0, 4);
            retryFullRefunds();

            player.setGameMode(GameType.CREATIVE);
            startBrickPayment(1, 0, 0, 0);
            var creative = paintWith(select(FIRST), BRICKS);
            helper.assertTrue(creative.creative() && creative.message().isEmpty(), "Creative paint required materials: " + creative);
            helper.assertTrue(applyBrickQuote(creative) == null, "Creative brick paint failed");
            checkBrickWall();
            assertBrickStock(1, 0, 0, 0);
            helper.assertTrue(inventory.countItem(Blocks.STONE.asItem()) == 0 && inventory.countItem(TIMBER.asItem()) == 0,
                    "Creative paint refunded its replaced blocks");
            replay(false);
            checkWall(0, PAINTED);
            assertBrickStock(1, 0, 0, 0);
            player.setGameMode(GameType.SURVIVAL);
            net.j40climb.mallet.storage.RecoveryTests.run(helper, player);
        } finally {
            if (player.isCreative()) player.setGameMode(GameType.SURVIVAL);
            inventory.clearContent();
            for (int slot = 0; slot < saved.size(); slot++) inventory.setItem(slot, saved.get(slot));
        }
        balance(8, 8, 1);
    }

    private void retryFullRefunds() {
        startBrickPayment(9, 0, 0, 0);
        var quote = brickQuote(9);
        var journal = BuildService.journal(helper.getLevel());
        var before = journal.load();
        var inventory = player.getInventory();
        // Fill after preview. Paying from the box cannot free a loose slot for the eighth stone.
        for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
            if (inventory.getItem(slot).isEmpty()) inventory.setItem(slot, new ItemStack(Items.STICK, 64));
        }
        inventory.setItem(PAYMENT_MAIN_SLOT, new ItemStack(Blocks.STONE.asItem(), 57));
        inventory.setItem(Inventory.SLOT_OFFHAND, new ItemStack(TIMBER.asItem()));
        var retry = applyBrickQuote(quote);
        helper.assertTrue(retry != null && retry.open() && retry.id() > quote.id()
                        && retry.settings().equals(quote.settings()) && retry.blocks().equals(quote.blocks())
                        && retry.message().equals("No storage space for 1 " + STONE),
                "Expected the same draft one stone over capacity: " + retry);
        checkRefundStock(9, 57, 1, 0);
        checkWall(0, PAINTED);
        helper.assertTrue(before.equals(journal.load()), "Blocked refund changed paint history");

        inventory.removeItem(PAYMENT_MAIN_SLOT, 1);
        helper.assertTrue(applyBrickQuote(retry) == null, "Paint failed with exact refund space");
        checkBrickWall();
        checkRefundStock(0, 64, 2, 0);
        var painted = journal.load();
        var history = painted.timelines().get(player.getUUID());
        helper.assertTrue(history.undo().size() == before.timelines().get(player.getUUID()).undo().size() + 1
                        && history.redo().isEmpty(), "Retry should record exactly one paint");

        // Both stacks survive the reverse payment, leaving nowhere to return the nine bricks.
        var refusal = BuildService.replay(player, false);
        helper.assertTrue(refusal.equals("No storage space for 9 " + BRICKS), "Expected blocked Undo: " + refusal);
        checkRefundStock(0, 64, 2, 0);
        checkBrickWall();
        helper.assertTrue(painted.equals(journal.load()), "Blocked refund consumed Undo");

        inventory.setItem(PAYMENT_HOTBAR_SLOT, ItemStack.EMPTY);
        replay(false);
        checkWall(0, PAINTED);
        checkRefundStock(0, 56, 1, 9);
        var restored = journal.load().timelines().get(player.getUUID());
        helper.assertTrue(restored.undo().equals(before.timelines().get(player.getUUID()).undo())
                        && restored.redo().equals(List.of(history.top(false))), "Retry should move only the paint to Redo");
    }

    private void checkRefundStock(int boxed, int stone, int logs, int loose) {
        var inventory = player.getInventory();
        helper.assertTrue(ItemStack.matches(inventory.getItem(PAYMENT_BOX_SLOT), brickBox(boxed)),
                "Expected named shulker with reserve and " + boxed + " ordinary bricks");
        var hotbar = loose == 0 ? new ItemStack(Items.STICK, 64) : brickStack(loose);
        helper.assertTrue(ItemStack.matches(inventory.getItem(PAYMENT_HOTBAR_SLOT), hotbar)
                        && ItemStack.matches(inventory.getItem(PAYMENT_MAIN_SLOT), new ItemStack(Blocks.STONE.asItem(), stone))
                        && ItemStack.matches(inventory.getItem(Inventory.SLOT_OFFHAND), new ItemStack(TIMBER.asItem(), logs))
                        && inventory.countItem(Blocks.BRICKS.asItem()) == loose
                        && inventory.countItem(Blocks.STONE.asItem()) == stone && inventory.countItem(TIMBER.asItem()) == logs,
                "Expected " + loose + " loose bricks, " + stone + " stone and " + logs + " offhand logs");
        var stock = PlayerMaterials.resolve(player).stock();
        helper.assertTrue(stock.getOrDefault(BRICKS, 0) == boxed + loose && stock.getOrDefault(STONE, 0) == stone
                        && stock.getOrDefault(LOG, 0) == logs, "Unexpected spendable stock after refund: " + stock);
        helper.assertEntityNotPresent(BuiltInRegistries.ENTITY_TYPE.getOptional(Identifier.parse("minecraft:item")).orElseThrow());
    }

    private void checkMixedBrickPayment(int box, int mainLeft, int hotbarLeft, int offhandLeft) {
        startBrickPayment(box, 4, 3, 5);
        var quote = brickQuote(box + 12);
        assertBrickStock(box, 4, 3, 5);
        finishBrickPayment(quote, mainLeft, hotbarLeft, offhandLeft);
    }

    private void startBrickPayment(int box, int main, int hotbar, int offhand) {
        var inventory = player.getInventory();
        inventory.clearContent();
        equip("paintbrush");
        ToolItem.setMode(player, "paint");
        inventory.setItem(PAYMENT_BOX_SLOT, brickBox(box));
        inventory.setItem(PAYMENT_MAIN_SLOT, brickStack(main));
        inventory.setItem(PAYMENT_HOTBAR_SLOT, brickStack(hotbar));
        inventory.setItem(Inventory.SLOT_OFFHAND, brickStack(offhand));
    }

    private BrushPreview brickQuote(int stock) {
        var quote = paintWith(select(FIRST), BRICKS);
        helper.assertTrue(quote.message().isEmpty() && quote.blocks().size() == 9
                        && quote.costs().equals(Map.of(BRICKS, 9, STONE, -8, LOG, -1))
                        && quote.stock().getOrDefault(BRICKS, 0) == stock,
                "Expected nine paid bricks and " + stock + " available: " + quote);
        checkWall(0, PAINTED);
        return quote;
    }

    private BrushPreview applyBrickQuote(BrushPreview quote) {
        return BrushService.respond(player, new Request("apply", quote.id(), null, null, null));
    }

    private void finishBrickPayment(BrushPreview quote, int main, int hotbar, int offhand) {
        helper.assertTrue(applyBrickQuote(quote) == null, "Funded brick paint failed");
        checkBrickWall();
        assertBrickStock(0, main, hotbar, offhand);
        var inventory = player.getInventory();
        helper.assertTrue(inventory.countItem(Blocks.STONE.asItem()) == 8 && inventory.countItem(TIMBER.asItem()) == 1,
                "Survival paint should refund eight stone and one log as loose items");
        replay(false);
        checkWall(0, PAINTED);
        helper.assertTrue(ItemStack.matches(inventory.getItem(PAYMENT_BOX_SLOT), brickBox(0))
                        && inventory.countItem(Blocks.BRICKS.asItem()) == main + hotbar + offhand + 9
                        && inventory.countItem(Blocks.STONE.asItem()) == 0 && inventory.countItem(TIMBER.asItem()) == 0,
                "Undo should pay for the restored wall, refund nine loose bricks and leave the shulker intact");
    }

    private void checkBrickWall() {
        for (var pos : BlockPos.betweenClosed(FIRST, LAST)) helper.assertBlockPresent(Blocks.BRICKS, pos);
    }

    private void assertBrickStock(int box, int main, int hotbar, int offhand) {
        var inventory = player.getInventory();
        helper.assertTrue(ItemStack.matches(inventory.getItem(PAYMENT_BOX_SLOT), brickBox(box)), "Unexpected shulker contents");
        helper.assertTrue(ItemStack.matches(inventory.getItem(PAYMENT_MAIN_SLOT), brickStack(main)), "Unexpected main-slot bricks");
        helper.assertTrue(ItemStack.matches(inventory.getItem(PAYMENT_HOTBAR_SLOT), brickStack(hotbar)), "Unexpected hotbar bricks");
        helper.assertTrue(ItemStack.matches(inventory.getItem(Inventory.SLOT_OFFHAND), brickStack(offhand)), "Unexpected offhand bricks");
        helper.assertTrue(inventory.countItem(Blocks.BRICKS.asItem()) == main + hotbar + offhand, "Unexpected loose bricks");
    }

    private static ItemStack brickStack(int count) {
        return count == 0 ? ItemStack.EMPTY : new ItemStack(Blocks.BRICKS.asItem(), count);
    }

    private static ItemStack brickBox(int count) {
        var box = new ItemStack(BuiltInRegistries.ITEM.getOptional(Identifier.parse("minecraft:cyan_shulker_box")).orElseThrow());
        box.set(DataComponents.CUSTOM_NAME, Component.literal("Wall supplies"));
        var reserve = brickStack(1);
        reserve.set(DataComponents.CUSTOM_NAME, Component.literal("Reserved brick"));
        box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(
                List.of(ItemStack.EMPTY, brickStack(count), ItemStack.EMPTY, reserve)));
        return box;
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

    private void protectPlannedBlossom() {
        var base = CENTER.west(2).south(3).above();
        helper.assertBlockPresent(Blocks.AIR, base.below());
        helper.setBlock(base, Blocks.STONE);
        helper.setBlock(base.above(), Blocks.STONE);
        var inventory = player.getInventory();
        helper.assertTrue(inventory.add(new ItemStack(Blocks.SPORE_BLOSSOM.asItem()))
                        && inventory.add(new ItemStack(Items.OAK_LEAVES)), "Could not fund blossom paint");
        // Bottom first: the blossom can survive under the original stone, but not the new leaves.
        var pos = helper.absolutePos(base);
        var lower = new Point(pos.getX(), pos.getY(), pos.getZ());
        var upper = lower.offset(0, 1, 0);
        var cells = new LinkedHashMap<Point, Cell>();
        cells.put(lower, new Cell(STONE, null));
        cells.put(upper, new Cell(STONE, null));
        var plan = Planner.paint("paint", cells, Map.of(lower, WorkshopStates.material(Blocks.SPORE_BLOSSOM),
                upper, WorkshopStates.material(Blocks.OAK_LEAVES))).orElseThrow();
        helper.assertTrue(plan.changes().getFirst().point().equals(lower)
                        && plan.costs().equals(Map.of(STONE, -2, "minecraft:spore_blossom", 1, "minecraft:oak_leaves", 1)),
                "Expected bottom-first blossom and leaves paint: " + plan);
        var level = helper.getLevel();
        var journal = BuildService.journal(level);
        var before = journal.load();
        var stock = PlayerMaterials.resolve(player);
        var balances = stock.stock();
        var paymentStarted = new AtomicBoolean();
        try {
            BuildService.engine(level).apply(player.getUUID(), player.isCreative(), new BuildService.World(level, player),
                    (costs, edit) -> {
                        paymentStarted.set(true);
                        stock.exchange(costs, edit);
                    }, plan);
            helper.fail("Paint replaced a planned blossom's support with leaves");
        } catch (PreviewService.BlockedCell blocked) {
            helper.assertTrue(!paymentStarted.get() && blocked.point.equals(lower) && blocked.getMessage().contains("attachment"),
                    "Expected preflight refusal at the blossom: " + blocked);
        }
        helper.assertBlockPresent(Blocks.STONE, base);
        helper.assertBlockPresent(Blocks.STONE, base.above());
        helper.assertTrue(before.equals(journal.load()) && PlayerMaterials.resolve(player).stock().equals(balances)
                        && inventory.countItem(Blocks.SPORE_BLOSSOM.asItem()) == 1 && inventory.countItem(Items.OAK_LEAVES) == 1,
                "Refused blossom paint changed history or materials");
        balance(8, 8, 1);
    }

    private Runnable protectAttachments() {
        var ceiling = CENTER.west(2).south();
        helper.setBlock(ceiling, Blocks.STONE);
        helper.setBlock(ceiling.below(), Blocks.SPORE_BLOSSOM);
        helper.assertBlockPresent(Blocks.SPORE_BLOSSOM, ceiling.below());
        var journal = BuildService.journal(helper.getLevel());
        var before = journal.load();
        ToolItem.setMode(player, "break");
        var cut = offer(ceiling);
        var result = MalletService.click(player, helper.absolutePos(ceiling), Direction.SOUTH);
        helper.assertTrue(!cut.message().isEmpty() && cut.blocked().contains(helper.absolutePos(ceiling))
                        && result.equals(cut.message()), "Break accepted a hanging blossom's ceiling: " + cut + " / " + result);
        helper.assertBlockPresent(Blocks.STONE, ceiling);
        helper.assertBlockPresent(Blocks.SPORE_BLOSSOM, ceiling.below());
        helper.assertTrue(before.equals(journal.load()), "Refused ceiling Break changed history");
        balance(8, 8, 1);

        // The ladder is behind the backing stone, outside the selected south face.
        var backing = CENTER.south(3).above();
        var ladder = Blocks.LADDER.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH);
        helper.setBlock(backing, Blocks.STONE);
        helper.setBlock(backing.north(), ladder);
        var inventory = player.getInventory();
        equip("paintbrush");
        helper.assertTrue(inventory.add(brickStack(1)), "Could not supply bricks for ladder exchange");
        var leaves = "minecraft:oak_leaves";
        var hit = helper.absolutePos(backing);
        var blocked = paintWith(select(backing), leaves);
        helper.assertTrue(BrushService.outline(player).equals(List.of(hit))
                        && blocked.costs().equals(Map.of(leaves, 1, STONE, -1)) && blocked.stock().getOrDefault(leaves, 0) == 1
                        && blocked.blocked().equals(Set.of(new Point(hit.getX(), hit.getY(), hit.getZ()))),
                "Expected ladder to block repainting its backing with leaves: " + blocked);
        try {
            change(blocked, "apply");
            helper.fail("Paint replaced ladder backing with leaves");
        } catch (IllegalStateException expected) {
            helper.assertTrue(expected.getMessage().startsWith("Inspect the latest preview"), "Wrong refusal: " + expected);
        }
        helper.assertTrue(before.equals(journal.load()), "Refused ladder paint changed the journal");
        Runnable intact = () -> {
            helper.assertBlockPresent(Blocks.STONE, ceiling);
            helper.assertBlockPresent(Blocks.SPORE_BLOSSOM, ceiling.below());
            helper.assertBlockPresent(Blocks.STONE, backing);
            helper.assertTrue(helper.getBlockState(backing.north()) == ladder, "Refused paint changed the ladder state");
            helper.assertTrue(inventory.countItem(Items.OAK_LEAVES) == 1 && inventory.countItem(Items.BRICKS) == 1,
                    "Refused paint changed the supply of leaves or bricks");
            helper.assertTrue(inventory.countItem(Blocks.LADDER.asItem()) == 0 && inventory.countItem(Blocks.SPORE_BLOSSOM.asItem()) == 1,
                    "Attachment refusal changed loose ladder or blossom counts");
            balance(8, 8, 1);
        };
        intact.run();
        change(blocked, "cancel");
        return () -> {
            intact.run();
            // Other GameTests can commit to the same dimension journal while this test waits for neighbor updates.
            var owner = player.getUUID();
            helper.assertTrue(before.timelines().get(owner).equals(journal.load().timelines().get(owner)),
                    "Attachment refusal changed this player's history after neighbor updates");
            equip("paintbrush");
            var control = paintWith(select(backing), BRICKS);
            helper.assertTrue(control.message().isEmpty() && control.costs().equals(Map.of(BRICKS, 1, STONE, -1))
                            && change(control, "apply") == null, "Solid ladder backing should remain replaceable: " + control);
            helper.assertBlockPresent(Blocks.BRICKS, backing);
            helper.assertTrue(helper.getBlockState(backing.north()) == ladder && inventory.countItem(Items.BRICKS) == 0,
                    "Solid backing exchange dislodged ladder or skipped payment");
            balance(9, 8, 1);
            replay(false);
            helper.assertBlockPresent(Blocks.STONE, backing);
            helper.assertTrue(helper.getBlockState(backing.north()) == ladder && inventory.countItem(Items.BRICKS) == 1,
                    "Undo did not preserve the ladder and return one brick");
            balance(8, 8, 1);
        };
    }

    private Runnable protectRootsAndVine() {
        var rootSupport = CENTER.south(2).west();
        var roots = rootSupport.below();
        var vineSupport = CENTER.south(2).east();
        var vinePos = vineSupport.west();
        var vine = Blocks.VINE.defaultBlockState().setValue(BlockStateProperties.EAST, true);
        for (var support : List.of(rootSupport, vineSupport)) {
            prepareSouthApproach(support);
            helper.setBlock(support, Blocks.STONE);
        }
        helper.setBlock(roots, Blocks.HANGING_ROOTS);
        helper.setBlock(vinePos, vine);
        var journal = BuildService.journal(helper.getLevel());
        var owner = player.getUUID();
        var before = journal.load().timelines().get(owner);
        var stock = PlayerMaterials.resolve(player).stock();
        Runnable intact = () -> {
            helper.assertBlockPresent(Blocks.STONE, rootSupport);
            helper.assertBlockPresent(Blocks.HANGING_ROOTS, roots);
            helper.assertBlockPresent(Blocks.STONE, vineSupport);
            helper.assertTrue(helper.getBlockState(vinePos) == vine, "Refused Break detached or reshaped the vine");
            helper.assertTrue(before.equals(journal.load().timelines().get(owner))
                            && stock.equals(PlayerMaterials.resolve(player).stock()),
                    "Refused roots or vine Break changed history or materials");
        };
        intact.run();
        ToolItem.setMode(player, "break");
        assertAttachmentBreakRefused(rootSupport, "hanging roots");
        assertAttachmentBreakRefused(vineSupport, "side-attached vine");
        intact.run();
        return intact;
    }

    private void assertAttachmentBreakRefused(BlockPos support, String attachment) {
        var hit = helper.absolutePos(support);
        player.setPos(hit.getX() + .5, hit.getY(), hit.getZ() + 2.5);
        var offer = offer(support);
        var result = MalletService.click(player, hit, Direction.SOUTH);
        helper.assertTrue(!offer.message().isEmpty() && offer.blocked().contains(hit) && result.equals(offer.message()),
                "Break accepted the support for " + attachment + ": " + offer + " / " + result);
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
        return () -> {
            intact.run();
            change(blocked, "cancel");
        };
    }

    private Runnable repaintConnectedMushrooms() {
        var middle = CENTER.south();
        var cap = Blocks.BROWN_MUSHROOM_BLOCK.defaultBlockState();
        helper.setBlock(middle.west(), cap.setValue(BlockStateProperties.EAST, false));
        helper.setBlock(middle, cap.setValue(BlockStateProperties.WEST, false));
        helper.setBlock(middle.east(), Blocks.STONE);
        helper.setBlock(middle.above(), Blocks.AIR);
        var inventory = player.getInventory();
        helper.assertTrue(inventory.countItem(Blocks.BROWN_MUSHROOM_BLOCK.asItem()) == 0
                        && inventory.add(new ItemStack(Blocks.BROWN_MUSHROOM_BLOCK, 3)),
                "Could not set the three-cap Survival budget");

        repaintMushroomRow(middle, true, Blocks.AIR.defaultBlockState());
        replay(false);
        // The single-cell control and attached case differ only in the torch above the collateral cap.
        repaintMushroomRow(middle, false, Blocks.AIR.defaultBlockState());
        replay(false);
        helper.setBlock(middle.above(), Blocks.TORCH);
        return repaintMushroomRow(middle, false, Blocks.TORCH.defaultBlockState());
    }

    private Runnable repaintMushroomRow(BlockPos middle, boolean wholeRow, BlockState attachment) {
        var left = middle.west();
        var right = middle.east();
        var cap = Blocks.BROWN_MUSHROOM_BLOCK.defaultBlockState();
        var leftJoined = cap.setValue(BlockStateProperties.EAST, false);
        var rightJoined = cap.setValue(BlockStateProperties.WEST, false);
        var bothJoined = rightJoined.setValue(BlockStateProperties.EAST, false);
        var inventory = player.getInventory();
        int stone = inventory.countItem(Blocks.STONE.asItem());
        int torches = inventory.countItem(Blocks.TORCH.asItem());
        String scenario = wholeRow ? "selected mushroom row" : attachment.isAir() ? "isolated stone target" : "torch on collateral cap";
        Runnable original = () -> checkMushroomRow(middle, leftJoined, rightJoined, Blocks.STONE.defaultBlockState(),
                attachment, 3, stone, torches, scenario);
        Runnable painted = () -> checkMushroomRow(middle, leftJoined, bothJoined, rightJoined,
                attachment, 2, stone + 1, torches, scenario);
        original.run();

        equip("paintbrush");
        ToolItem.setMode(player, "paint");
        var first = wholeRow ? left : right;
        aim(first, Direction.SOUTH);
        long corner = ++id;
        // This delayed server test checks Box state, independently of the mock client's outbound packet queue.
        var start = BrushService.dispatch(player,
                new Request("box_start", 0, null, helper.absolutePos(first), Direction.SOUTH, corner));
        helper.assertTrue(start == null && BrushService.outline(player).isEmpty(),
                scenario + ": first corner unexpectedly committed a selection");
        aim(right, Direction.SOUTH);
        var selected = BrushService.dispatch(player,
                new Request("box_finish", corner, null, helper.absolutePos(right), Direction.SOUTH, ++id));
        var expectedSelection = wholeRow
                ? Set.of(helper.absolutePos(left), helper.absolutePos(middle), helper.absolutePos(right))
                : Set.of(helper.absolutePos(right));
        helper.assertTrue(selected != null && selected.face() == Direction.SOUTH
                        && Set.copyOf(BrushService.outline(player)).equals(expectedSelection),
                scenario + ": expected exact selection, got " + selected);
        var quote = paintWith(selected, BROWN_MUSHROOM);
        helper.assertTrue(quote.message().isEmpty() && quote.blocked().isEmpty(),
                scenario + ": repaint should be confirmable, got " + quote);
        var middlePos = helper.absolutePos(middle);
        var rightPos = helper.absolutePos(right);
        helper.assertTrue(quote.blocks().equals(Map.of(
                        new Point(middlePos.getX(), middlePos.getY(), middlePos.getZ()), WorkshopStates.encode(bothJoined),
                        new Point(rightPos.getX(), rightPos.getY(), rightPos.getZ()), WorkshopStates.encode(rightJoined)))
                        && quote.costs().equals(Map.of(BROWN_MUSHROOM, 1, STONE, -1)),
                scenario + ": quote should show only the new cap and one state-only join, got " + quote);
        original.run();

        var journal = BuildService.journal(helper.getLevel());
        var owner = player.getUUID();
        var confirm = new Request("confirm", quote.id(), null, null, null);
        BrushService.packet(player, new Request("seen", quote.id(), null, null, null));
        BrushService.packet(player, confirm);
        helper.assertTrue(BrushService.outline(player).isEmpty(), scenario + ": confirmation retained a selection");
        painted.run();
        var committed = journal.load().timelines().get(owner);
        BrushService.packet(player, confirm);
        painted.run();
        helper.assertTrue(committed.equals(journal.load().timelines().get(owner)),
                scenario + ": duplicate confirmation changed history");

        replay(false);
        original.run();
        replay(true);
        painted.run();
        return painted;
    }

    private void checkMushroomRow(BlockPos middle, BlockState left, BlockState center, BlockState right,
                                  BlockState attachment, int caps, int stone, int torches, String scenario) {
        helper.assertTrue(helper.getBlockState(middle.west()) == left && helper.getBlockState(middle) == center
                        && helper.getBlockState(middle.east()) == right && helper.getBlockState(middle.above()) == attachment,
                scenario + ": wrong exact cap, stone or torch states");
        var inventory = player.getInventory();
        helper.assertTrue(inventory.countItem(Blocks.BROWN_MUSHROOM_BLOCK.asItem()) == caps
                        && inventory.countItem(Blocks.STONE.asItem()) == stone
                        && inventory.countItem(Blocks.TORCH.asItem()) == torches,
                scenario + ": wrong mushroom, stone or torch balance");
        var bounds = new AABB(helper.absolutePos(middle)).inflate(2);
        helper.assertTrue(helper.getLevel().getEntitiesOfClass(ItemEntity.class, bounds).stream()
                        .noneMatch(drop -> drop.getItem().is(Blocks.TORCH.asItem())
                                || drop.getItem().is(Blocks.BROWN_MUSHROOM_BLOCK.asItem())),
                scenario + ": dropped a mushroom or torch");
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
