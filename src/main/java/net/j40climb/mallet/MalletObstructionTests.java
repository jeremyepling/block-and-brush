package net.j40climb.mallet;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import net.j40climb.mallet.BrushPackets.Action;
import net.j40climb.mallet.BrushPackets.Step;
import net.j40climb.mallet.edit.Plan.Point;
import net.j40climb.mallet.edit.Roof;
import net.j40climb.mallet.storage.PlayerMaterials;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

//? if >=26.3 {
/*import static net.minecraft.world.entity.EntityTypes.SHEEP;
*///?} else {
import static net.minecraft.world.entity.EntityType.SHEEP;
//?}

/** Headless Survival coverage for the displayed plan, first commit, retry and undo. */
final class MalletObstructionTests {
    private static final String COBBLE = "minecraft:cobblestone";
    private static final String TUFF = "minecraft:tuff";
    private static final BlockPos STAND = new BlockPos(4, 1, 6);
    private final GameTestHelper helper;
    private final ServerPlayer player;
    private long id;

    private MalletObstructionTests(GameTestHelper helper, ServerPlayer player) {
        this.helper = helper;
        this.player = player;
    }

    static void run(GameTestHelper helper) {
        try (var builder = SurvivalPlayer.join(helper, "mallet-builder", STAND);
             var visitor = SurvivalPlayer.join(helper, "mallet-visitor", STAND.east(2))) {
            //? if neoforge {
            net.neoforged.neoforge.network.registration.NetworkRegistry.onMinecraftRegister(
                    builder.player().connection.getConnection(), Set.of(BrushPackets.Ghost.TYPE.id()));
            //?}
            var test = new MalletObstructionTests(helper, builder.player());
            test.cubeAcrossHill();
            test.cubeAroundPlayers(visitor.player());
            test.preserveOccupiedSeagrassAndWetFence(visitor.player());
            test.adjustSavedRoof();
            test.extrudePastObstacle();
            test.moveReplacesAndRefunds();
        }
        helper.succeed();
    }

    private void cubeAcrossHill() {
        // Leave a clear margin inside Fabric's 8-block test plot for shape validation.
        var first = new BlockPos(1, 1, 3);
        var left = first.east();
        var right = left.east();
        var hill = right.east();
        var water = hill.east();
        var last = water.east();
        prepareRow(first, last);
        set(hill, Blocks.STONE);
        set(hill.above(), Blocks.STONE);
        set(water, Blocks.WATER);
        var grass = Blocks.TALL_GRASS.defaultBlockState();
        var lower = grass.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER);
        var upper = grass.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER);
        helper.setBlock(first, lower);
        helper.setBlock(first.above(), upper);

        // The seam is open on both sides. Every directed escape is closed by the
        // pen, the planned edge at first, or both.
        for (var cell : List.of(left, right)) {
            set(cell.north().above(), Blocks.STONE);
            set(cell.south(), Blocks.STONE);
            set(cell.south().above(), Blocks.STONE);
            set(cell.above(2), Blocks.STONE);
        }
        set(first.west(), Blocks.STONE);
        set(first.west().above(), Blocks.STONE);
        Vec3 seam = Vec3.atBottomCenterOf(helper.absolutePos(right)).add(-.5, 0, 0);
        var trapped = helper.spawn(SHEEP, left);
        trapped.setNoAi(true);
        trapped.setPos(seam.x, seam.y, seam.z);

        Vec3 openStand = Vec3.atBottomCenterOf(helper.absolutePos(last));
        var free = helper.spawn(SHEEP, last);
        free.setNoAi(true);
        free.setPos(openStand.x, openStand.y, openStand.z);

        Vec3 dropStart = Vec3.atBottomCenterOf(helper.absolutePos(first));
        var keepsake = new ItemStack(Items.DIAMOND, 2);
        keepsake.set(DataComponents.CUSTOM_NAME, Component.literal("Builder's keepsake"));
        var drop = new ItemEntity(helper.getLevel(), dropStart.x, dropStart.y, dropStart.z, keepsake.copy());
        drop.setPickUpDelay(200);
        helper.getLevel().addFreshEntity(drop);
        try {
            helper.assertTrue(trapped.getBoundingBox().intersects(new AABB(helper.absolutePos(left)))
                            && trapped.getBoundingBox().intersects(new AABB(helper.absolutePos(right)))
                            && helper.getLevel().noCollision(trapped, trapped.getBoundingBox()),
                    "The same safe sheep must cross the seam of both empty target cells");
            tool("cube", new ItemStack(Items.COBBLESTONE, 12));
            var quote = cube(first, last);
            checkQuote(quote, Set.of(left, right, hill), Set.of(first, water, last), Map.of(COBBLE, 3));
            helper.assertTrue(quote.removed().equals(List.of(helper.absolutePos(first.above())))
                            && drop.position().equals(dropStart) && free.position().equals(openStand)
                            && trapped.position().equals(seam), "Preview must only advertise clearing the paired plant");
            checkStock(Items.COBBLESTONE, 12);
            action(Action.BUILD);

            for (var p : List.of(first, water, last)) helper.assertBlockPresent(Blocks.COBBLESTONE, p);
            for (var p : List.of(left, right, first.above())) helper.assertBlockPresent(Blocks.AIR, p);
            helper.assertBlockPresent(Blocks.STONE, hill);
            helper.assertTrue(trapped.isAlive() && trapped.position().equals(seam)
                            && trapped.getHealth() == trapped.getMaxHealth(), "The trapped sheep must stay unharmed");
            helper.assertTrue(free.isAlive() && free.position().distanceTo(openStand.add(0, 1, 0)) < .01
                            && free.getHealth() == free.getMaxHealth(), "The free sheep should relocate on top of the Cube");
            helper.assertTrue(!drop.position().equals(dropStart)
                            && helper.getLevel().noCollision(drop, drop.getBoundingBox()), "The drop must move to a clear position");
            checkDrop(first, drop, keepsake);
            checkStock(Items.COBBLESTONE, 9);

            // A later independent change to a skipped cell cannot make this Undo stale.
            set(hill, Blocks.ANDESITE);
            undo();
            for (var p : List.of(left, right, last)) helper.assertBlockPresent(Blocks.AIR, p);
            helper.assertBlockPresent(Blocks.WATER, water);
            helper.assertBlockPresent(Blocks.ANDESITE, hill);
            state(first, lower);
            state(first.above(), upper);
            checkDrop(first, drop, keepsake);
            checkStock(Items.COBBLESTONE, 12);
        } finally {
            trapped.discard();
            free.discard();
            drop.discard();
        }
    }

    private void cubeAroundPlayers(ServerPlayer visitor) {
        var first = new BlockPos(1, 1, 5);
        var self = first.east();
        var other = self.east();
        var slab = other.east();
        var last = slab.east(2);
        var free = Set.of(first, slab.east(), last);
        prepareRow(first, last);
        var wetSlab = Blocks.COBBLESTONE_SLAB.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true);
        helper.setBlock(slab, wetSlab);
        tool("cube", new ItemStack(Items.COBBLESTONE, 12));
        cube(first, last);
        Vec3 builderSpace = moveTo(player, self);
        Vec3 visitorSpace = moveTo(visitor, other);
        var quote = offer(last.north(), Direction.SOUTH, Vec3.atCenterOf(helper.absolutePos(last.north())));
        checkQuote(quote, Set.of(self, other, slab), free, Map.of(COBBLE, 3));

        // Move the builder into an advertised placement before confirming. The
        // original offer must be refused in full. A refreshed offer can skip it.
        moveTo(player, first);
        var journal = BuildService.journal(helper.getLevel());
        var before = journal.load().timelines().get(player.getUUID());
        action(Action.BUILD);
        checkStock(Items.COBBLESTONE, 12);
        helper.assertTrue(before.equals(journal.load().timelines().get(player.getUUID())),
                "Entering an advertised cell before confirmation changed Undo history");
        for (var p : free) helper.assertBlockPresent(Blocks.AIR, p);
        for (var p : List.of(self, other)) helper.assertBlockPresent(Blocks.AIR, p);
        state(slab, wetSlab);

        cube(first, last);
        moveTo(player, self);
        quote = offer(last.north(), Direction.SOUTH, Vec3.atCenterOf(helper.absolutePos(last.north())));
        checkQuote(quote, Set.of(self, other, slab), free, Map.of(COBBLE, 3));
        action(Action.BUILD);
        helper.assertTrue(player.position().equals(builderSpace) && visitor.position().equals(visitorSpace),
                "Construction moved a player");
        for (var p : free) helper.assertBlockPresent(Blocks.COBBLESTONE, p);
        for (var p : List.of(self, other)) helper.assertBlockPresent(Blocks.AIR, p);
        state(slab, wetSlab);
        checkStock(Items.COBBLESTONE, 9);
        undo();
        for (var p : free) helper.assertBlockPresent(Blocks.AIR, p);
        state(slab, wetSlab);
        checkStock(Items.COBBLESTONE, 12);

        // Both corners are targetable through the backing blocks even though the
        // two players occupy the entire selected row.
        cube(self, other);
        moveTo(player, self);
        quote = offer(other.north(), Direction.SOUTH, Vec3.atCenterOf(helper.absolutePos(other.north())));
        helper.assertTrue(Set.copyOf(quote.blocked()).equals(Set.of(helper.absolutePos(self), helper.absolutePos(other)))
                        && quote.placements().isEmpty() && quote.costs().isEmpty(),
                "An entirely occupied Cube must quote zero placements and zero cost: " + quote.message());
        before = journal.load().timelines().get(player.getUUID());
        action(Action.BUILD);
        helper.assertTrue(before.equals(journal.load().timelines().get(player.getUUID())),
                "An entirely occupied Cube created an Undo entry");
        for (var p : List.of(self, other)) helper.assertBlockPresent(Blocks.AIR, p);
        checkStock(Items.COBBLESTONE, 12);
        moveTo(visitor, STAND.east(2));
    }

    private void preserveOccupiedSeagrassAndWetFence(ServerPlayer visitor) {
        var first = new BlockPos(1, 1, 5);
        var grass = first.east();
        var fence = first.east(3);
        var last = fence.east(2);
        prepareRow(first, last);
        set(fence.north(), Blocks.AIR);
        var wetFence = Blocks.OAK_FENCE.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true);
        var lower = Blocks.TALL_SEAGRASS.defaultBlockState().setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER);
        var upper = lower.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER);
        helper.setBlock(fence, wetFence);
        helper.setBlock(grass, lower);
        helper.setBlock(grass.above(), upper);
        Vec3 occupied = moveTo(visitor, grass.above());
        helper.assertTrue(!visitor.getBoundingBox().intersects(new AABB(helper.absolutePos(grass)))
                        && visitor.getBoundingBox().intersects(new AABB(helper.absolutePos(grass.above()))),
                "The visitor must intersect only the upper half of the tall seagrass");

        tool("cube", new ItemStack(Items.COBBLESTONE, 12));
        var blockedByFence = Set.of(fence.west(), fence, fence.east());
        var free = Set.of(first, last);
        var quote = cube(first, last);
        checkQuote(quote, Set.of(grass, fence.west(), fence, fence.east()), free, Map.of(COBBLE, 2));
        helper.assertTrue(quote.removed().isEmpty(), "A skipped seagrass cell must keep both halves out of the clearing plan");
        action(Action.BUILD);
        for (var p : free) helper.assertBlockPresent(Blocks.COBBLESTONE, p);
        for (var p : List.of(fence.west(), fence.east())) helper.assertBlockPresent(Blocks.AIR, p);
        state(fence, wetFence);
        state(grass, lower);
        state(grass.above(), upper);
        helper.assertTrue(visitor.position().equals(occupied), "Clearing cover pushed the visiting player");
        checkStock(Items.COBBLESTONE, 10);
        undo();
        for (var p : free) helper.assertBlockPresent(Blocks.AIR, p);
        state(fence, wetFence);
        state(grass, lower);
        state(grass.above(), upper);
        checkStock(Items.COBBLESTONE, 12);

        moveTo(visitor, STAND.east(2));
        quote = cube(first, last);
        checkQuote(quote, blockedByFence, Set.of(first, grass, last), Map.of(COBBLE, 3));
        action(Action.BUILD);
        helper.assertBlockPresent(Blocks.COBBLESTONE, grass);
        helper.assertBlockPresent(Blocks.WATER, grass.above());
        state(fence, wetFence);
        checkStock(Items.COBBLESTONE, 9);
        undo();
        state(grass, lower);
        state(grass.above(), upper);
        state(fence, wetFence);
        checkStock(Items.COBBLESTONE, 12);
    }

    private void adjustSavedRoof() {
        var center = new BlockPos(4, 5, 5);
        var first = center.west();
        var last = center.east();
        var level = helper.getLevel();
        var engine = BuildService.engine(level);
        var world = new BuildService.World(level, player);
        tool("roof", new ItemStack(Items.TUFF, 12));
        var flat = new Roof(Roof.Style.FLAT, 0, 0, 0, 0);
        var seed = flat.preview(point(first.below()), point(last.below()), TUFF,
                Tool.Tier.BASIC, world::occupied).requirePlan();
        engine.apply(player.getUUID(), player.isCreative(), world, PlayerMaterials.resolve(player), seed);
        var old = engine.roofAt(world, point(center));
        helper.assertTrue(old != null && engine.members(world, old).size() == 3, "Expected a saved flat roof");
        set(center.above(), Blocks.STONE);
        moveTo(player, center.south().below());
        var hover = aim(center, Direction.SOUTH, false);
        helper.assertTrue(hover.mode().equals("edit") && flat.equals(hover.roof()), "Expected to select the saved roof");
        action(Action.ANCHOR);
        var quote = offer(center, Direction.SOUTH, Vec3.atCenterOf(helper.absolutePos(center)), new Step("rise", 1));
        checkQuote(quote, Set.of(center.above()), Set.of(first.above(), last.above()), Map.of(TUFF, 2));
        action(Action.BUILD);
        for (var p : List.of(first, last)) helper.assertBlockPresent(Blocks.TUFF, p.above());
        helper.assertBlockPresent(Blocks.STONE, center.above());
        var edited = engine.roofAt(world, point(center));
        helper.assertTrue(edited != null && edited.id().equals(old.id()) && edited.roof().roof().rise() == 1
                        && engine.members(world, edited).size() == 5, "Partial adjustment must keep one saved roof");
        checkStock(Items.TUFF, 7);
        undo();
        for (var p : List.of(first, last)) helper.assertBlockPresent(Blocks.AIR, p.above());
        helper.assertBlockPresent(Blocks.STONE, center.above());
        helper.assertTrue(old.equals(engine.roofAt(world, point(center))) && engine.members(world, old).size() == 3,
                "Undo must restore the original roof and its metadata");
        checkStock(Items.TUFF, 9);
    }

    private void extrudePastObstacle() {
        var source = new BlockPos(6, 3, 1);
        var first = source.south();
        var obstacle = source.south(2);
        var last = source.south(3);
        set(source, Blocks.DIORITE);
        set(first, Blocks.AIR);
        set(obstacle, Blocks.ANDESITE);
        set(last, Blocks.AIR);
        moveTo(player, first.west().below());
        tool("extrude", new ItemStack(Items.DIORITE, 8));
        aim(source, Direction.SOUTH, false);
        long pin = id;
        action(Action.SELECT);
        var steps = List.of(new Step("stop", ExtrudeStop.MANUAL.choice()), new Step("height", 3));
        var at = helper.absolutePos(source);
        var quote = MalletService.offer(player, ++id, at, Direction.SOUTH, steps, Vec3.atCenterOf(at));
        String diorite = "minecraft:diorite";
        checkQuote(quote, Set.of(obstacle), Set.of(first, last), Map.of(diorite, 2));
        MalletService.packet(player, new BrushPackets.Adjust(++id, at, Direction.SOUTH, List.of(), pin));
        action(Action.DISPLAY);
        action(Action.BUILD);
        for (var p : List.of(source, first, last)) helper.assertBlockPresent(Blocks.DIORITE, p);
        helper.assertBlockPresent(Blocks.ANDESITE, obstacle);
        checkStock(Items.DIORITE, 6);
        undo();
        for (var p : List.of(first, last)) helper.assertBlockPresent(Blocks.AIR, p);
        helper.assertBlockPresent(Blocks.ANDESITE, obstacle);
        checkStock(Items.DIORITE, 8);

        aim(source, Direction.SOUTH, false);
        pin = id;
        action(Action.SELECT);
        MalletService.packet(player, new BrushPackets.Adjust(++id, at, Direction.SOUTH,
                List.of(new Step("stop", ExtrudeStop.OBSTACLE.choice())), pin));
        action(Action.DISPLAY);
        action(Action.BUILD);
        helper.assertBlockPresent(Blocks.DIORITE, first);
        helper.assertBlockPresent(Blocks.ANDESITE, obstacle);
        helper.assertBlockPresent(Blocks.AIR, last);
        checkStock(Items.DIORITE, 7);
        undo();
    }

    private void moveReplacesAndRefunds() {
        var source = new BlockPos(5, 3, 5);
        var destination = source.east();
        set(source, Blocks.DIORITE);
        set(destination, Blocks.ANDESITE);
        moveTo(player, source.south().below());
        tool("move", ItemStack.EMPTY);
        aim(source, Direction.SOUTH, false);
        action(Action.POINT);
        aim(source, Direction.SOUTH, false);
        action(Action.ANCHOR);
        var quote = offer(source, Direction.SOUTH, Vec3.atCenterOf(helper.absolutePos(source)), new Step("moveX", 1));
        helper.assertTrue(quote.message().isEmpty() && quote.blocked().isEmpty()
                        && quote.costs().equals(Map.of("minecraft:andesite", -1)),
                "Move must retain explicit replacement and refund: " + quote.message() + ", " + quote.costs());
        action(Action.BUILD);
        helper.assertBlockPresent(Blocks.AIR, source);
        helper.assertBlockPresent(Blocks.DIORITE, destination);
        checkStock(Items.ANDESITE, 1);
        undo();
        helper.assertBlockPresent(Blocks.DIORITE, source);
        helper.assertBlockPresent(Blocks.ANDESITE, destination);
        checkStock(Items.ANDESITE, 0);
    }

    private void checkDrop(BlockPos first, ItemEntity drop, ItemStack keepsake) {
        var drops = helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(first)).inflate(8));
        helper.assertTrue(drops.equals(List.of(drop)) && ItemStack.matches(drop.getItem(), keepsake),
                "Expected exactly the original two named diamonds with no placement or plant drops");
    }

    private void checkQuote(MalletPreview quote, Set<BlockPos> blocked, Set<BlockPos> placements, Map<String, Integer> cost) {
        helper.assertTrue(quote.message().isEmpty(), "Obstruction preview refused: " + quote.message());
        helper.assertTrue(Set.copyOf(quote.blocked()).equals(blocked.stream().map(helper::absolutePos).collect(Collectors.toSet())),
                "Expected local skipped cells " + blocked + ", reported " + quote.blocked());
        helper.assertTrue(quote.placements().keySet().equals(placements.stream().map(this::point).collect(Collectors.toSet())),
                "Expected local placements " + placements + ", advertised " + quote.placements().keySet());
        helper.assertTrue(quote.costs().equals(cost), "Expected materials " + cost + ", advertised " + quote.costs());
    }

    private void prepareRow(BlockPos first, BlockPos last) {
        for (var p : BlockPos.betweenClosed(first, last)) {
            set(p, Blocks.AIR);
            set(p.below(), Blocks.DIRT);
            set(p.north(), Blocks.STONE);
        }
    }

    private MalletPreview cube(BlockPos first, BlockPos last) {
        moveTo(player, first.south());
        aim(first.north(), Direction.SOUTH, true);
        action(Action.POINT);
        moveTo(player, last.south());
        var quote = aim(last.north(), Direction.SOUTH, true);
        action(Action.ANCHOR);
        return quote;
    }

    private MalletPreview aim(BlockPos support, Direction face, boolean cube) {
        var at = helper.absolutePos(support);
        player.lookAt(Anchor.EYES, Vec3.atCenterOf(at).relative(face, .5));
        var ray = cube ? ToolTarget.corner(player, false, null) : ToolTarget.pick(player);
        helper.assertTrue(ray != null && ray.getBlockPos().equals(at) && ray.getDirection() == face,
                "Expected clear " + face + " face on " + support + ", got " + ray);
        return offer(support, face, ray.getLocation());
    }

    private MalletPreview offer(BlockPos support, Direction face, Vec3 hit, Step... steps) {
        var preview = MalletService.offer(player, ++id, helper.absolutePos(support), face, List.of(steps), hit);
        action(Action.DISPLAY);
        return preview;
    }

    private void action(Action action) {
        MalletService.packet(player, new BrushPackets.Seen(id, action));
    }

    private void tool(String mode, ItemStack material) {
        MalletService.reset(player);
        var mallet = BuiltInRegistries.ITEM.getOptional(Identifier.fromNamespaceAndPath(ToolItem.MOD_ID, "mallet")).orElseThrow();
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(mallet));
        player.setItemInHand(InteractionHand.OFF_HAND, material);
        ToolItem.setMode(player, mode);
    }

    private void undo() {
        var result = BuildService.replay(player, false);
        helper.assertTrue("OK".equals(result), "Undo refused: " + result);
    }

    private void checkStock(Item item, int expected) {
        int actual = player.getInventory().countItem(item);
        helper.assertTrue(actual == expected, "Expected " + expected + " of " + item + ", got " + actual);
    }

    private Vec3 moveTo(ServerPlayer actor, BlockPos relative) {
        Vec3 position = Vec3.atBottomCenterOf(helper.absolutePos(relative));
        actor.setPos(position.x, position.y, position.z);
        return position;
    }

    private Point point(BlockPos relative) {
        var at = helper.absolutePos(relative);
        return new Point(at.getX(), at.getY(), at.getZ());
    }

    private void set(BlockPos pos, Block block) {
        helper.setBlock(pos, block);
    }

    private void state(BlockPos pos, BlockState expected) {
        helper.assertTrue(helper.getBlockState(pos) == expected,
                "Expected exact state " + expected + " at " + pos + ", got " + helper.getBlockState(pos));
    }
}
