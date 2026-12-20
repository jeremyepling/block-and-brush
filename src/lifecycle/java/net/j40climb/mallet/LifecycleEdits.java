package net.j40climb.mallet;

import java.util.List;
import java.util.Map;
import java.util.Set;
import net.j40climb.mallet.BrushPackets.Request;
import net.j40climb.mallet.brush.BrushSettings;
import net.j40climb.mallet.edit.Plan.Cell;
import net.j40climb.mallet.edit.Plan.Change;
import net.j40climb.mallet.edit.Plan.Point;
import net.j40climb.mallet.storage.PlayerMaterials;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/** One paid wall and a separate, fully funded pending stroke in the same chunk. */
final class LifecycleEdits {
    private static final String BRICKS = "minecraft:bricks", STONE = "minecraft:stone";
    private static final int BOX = 12, RESERVE = 13;

    private LifecycleEdits() {}

    static void seed(ServerPlayer player, BlockPos origin) {
        var wall = origin.above(2);
        for (var pos : List.of(wall, wall.east(), wall.east(4), wall.east(5))) {
            player.level().setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
        }
        var brush = Identifier.fromNamespaceAndPath(ToolItem.MOD_ID, "paintbrush");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(BuiltInRegistries.ITEM.getOptional(brush).orElseThrow()));
        var inventory = player.getInventory();
        inventory.setItem(BOX, box(3));
        inventory.setItem(RESERVE, reserve());
        inventory.setItem(14, new ItemStack(Blocks.BRICKS.asItem()));
        long id = quote(player, wall, 4);
        walls(player, origin, Blocks.STONE, Blocks.STONE);
        stock(player, 3, 1, 0);
        apply(player, id);
        committed(player, origin);
    }

    static long pending(ServerPlayer player, BlockPos origin) {
        long id = quote(player, origin.above(2).east(4), 2);
        committed(player, origin);
        return id;
    }

    static void reject(ServerPlayer player, BlockPos origin, long id) {
        // Dispatch itself can replace a session when a stack is deserialized. Inspect it first.
        require(BrushService.outline(player).isEmpty(), "Interrupted selection survived before stale Apply");
        require(id > 0 && ToolTarget.nearby(player, origin.above(2).east(4)), "Invalid stale Apply setup");
        committed(player, origin);
        try {
            BrushService.respond(player, new Request("apply", id, null, null, null));
            throw new AssertionError("Interrupted brush revision " + id + " was accepted");
        } catch (IllegalStateException refused) {
            require("Select the surface again".equals(refused.getMessage()), "Wrong stale Apply refusal: " + refused);
        }
        committed(player, origin);
    }

    static void unloaded(ServerPlayer player, BlockPos origin) {
        // Even a read of block state here would load the chunk and invalidate this check.
        require(!player.level().hasChunkAt(origin), "Edit chunk still loaded before Undo");
        history(player, origin.above(2), false);
        stock(player, 1, 1, 2);
        expectReplay(player, false, "Outside loaded world");
        history(player, origin.above(2), false);
        stock(player, 1, 1, 2);
        require(!player.level().hasChunkAt(origin), "Undo loaded the absent edit chunk");
    }

    static void replay(ServerPlayer player, BlockPos origin) {
        committed(player, origin);
        var wall = origin.above(2);
        undo(player, origin, wall, 1);
        // Redo takes the last boxed brick first. Undo refunds always arrive loose.
        for (String result : List.of("OK", "Nothing to redo")) {
            expectReplay(player, true, result);
            walls(player, origin, Blocks.BRICKS, Blocks.STONE);
            stock(player, 0, 2, 2);
            history(player, wall, false);
        }
        undo(player, origin, wall, 0);

        // Confirm the same second wall that stale Apply could not paint. This replaces the old Redo.
        var second = wall.east(4);
        apply(player, quote(player, second, 4));
        walls(player, origin, Blocks.STONE, Blocks.BRICKS);
        stock(player, 0, 2, 2);
        history(player, second, false);
        undo(player, origin, second, 0);
    }

    static void verify(ServerPlayer player, BlockPos origin) {
        walls(player, origin, Blocks.STONE, Blocks.STONE);
        stock(player, 0, 4, 0);
        history(player, origin.above(2).east(4), true);
        require(BrushService.outline(player).isEmpty(), "Selection survived the checkpoint");
    }

    private static void undo(ServerPlayer player, BlockPos origin, BlockPos wall, int boxed) {
        for (String result : List.of("OK", "Nothing to undo")) {
            expectReplay(player, false, result);
            walls(player, origin, Blocks.STONE, Blocks.STONE);
            stock(player, boxed, 4 - boxed, 0);
            history(player, wall, true);
        }
    }

    private static void expectReplay(ServerPlayer player, boolean redo, String expected) {
        var result = BuildService.replay(player, redo);
        require(expected.equals(result), (redo ? "Redo" : "Undo") + " expected " + expected + ", got " + result);
    }

    private static long quote(ServerPlayer player, BlockPos wall, int bricks) {
        var selection = BrushService.dispatch(player, new Request("toggle", 0, null, wall, Direction.SOUTH));
        var settings = BrushSettings.defaults("paint", List.of(BRICKS), 71);
        var quote = BrushService.dispatch(player, new Request("update", selection.id(), settings, null, null));
        require(Set.copyOf(BrushService.outline(player)).equals(Set.of(wall, wall.east()))
                        && quote.id() > 0 && quote.message().isEmpty()
                        && quote.blocks().equals(Map.of(point(wall), BRICKS, point(wall.east()), BRICKS))
                        && quote.costs().equals(Map.of(BRICKS, 2, STONE, -2))
                        && quote.stock().getOrDefault(BRICKS, 0) == bricks,
                "Expected a funded two-brick paint at " + wall + ", got " + quote);
        return quote.id();
    }

    private static void apply(ServerPlayer player, long id) {
        var retry = BrushService.respond(player, new Request("apply", id, null, null, null));
        require(retry == null && BrushService.outline(player).isEmpty(), "Fresh paint failed: " + retry);
    }

    private static void committed(ServerPlayer player, BlockPos origin) {
        walls(player, origin, Blocks.BRICKS, Blocks.STONE);
        stock(player, 1, 1, 2);
        history(player, origin.above(2), false);
    }

    private static void walls(ServerPlayer player, BlockPos origin, Block first, Block second) {
        require(player.level().hasChunkAt(origin), "Missing edit chunk");
        var wall = origin.above(2);
        for (int i : List.of(0, 1, 4, 5)) {
            var expected = i < 2 ? first : second;
            var actual = player.level().getBlockState(wall.east(i));
            require(actual.is(expected), "Expected " + expected + " at " + wall.east(i) + ", got " + actual);
        }
        require(player.level().getEntitiesOfClass(ItemEntity.class, new AABB(origin).inflate(8)).isEmpty(),
                "Dropped items near the edit or player");
    }

    private static void history(ServerPlayer player, BlockPos wall, boolean undone) {
        ServerLevel level = player.level();
        var saved = BuildService.journal(level).load().timelines().get(player.getUUID());
        require(saved != null && saved.undo().size() == (undone ? 0 : 1) && saved.redo().size() == (undone ? 1 : 0),
                "Expected just one saved " + (undone ? "Redo" : "Undo") + ", got " + saved);
        var entry = saved.top(undone);
        var expected = Set.of(change(wall), change(wall.east()));
        require(!entry.creative() && entry.plan().operation().equals("paint")
                        && Set.copyOf(entry.plan().changes()).equals(expected),
                "Wrong saved Survival edit at " + wall + ": " + entry);
    }

    private static Change change(BlockPos pos) {
        return new Change(point(pos), new Cell(STONE, null), new Cell(BRICKS, null));
    }

    private static Point point(BlockPos pos) {
        return new Point(pos.getX(), pos.getY(), pos.getZ());
    }

    private static void stock(ServerPlayer player, int boxed, int loose, int stone) {
        require(player.isAlive() && player.gameMode.getGameModeForPlayer() == GameType.SURVIVAL
                        && player.getMainHandItem().getItem() instanceof ToolItem tool && tool.tool == Tool.BRUSH,
                "Expected live Survival player holding the brush");
        var inventory = player.getInventory();
        var expectedBox = box(boxed);
        require(ItemStack.matches(inventory.getItem(BOX), expectedBox) && inventory.countItem(expectedBox.getItem()) == 1,
                "Expected one named shulker with reserve and " + boxed + " bricks");
        require(ItemStack.matches(inventory.getItem(RESERVE), reserve()), "Lost reserved stone");
        var stock = PlayerMaterials.resolve(player).stock();
        require(inventory.countItem(Blocks.BRICKS.asItem()) == loose && inventory.countItem(Blocks.STONE.asItem()) == stone + 1
                        && stock.getOrDefault(BRICKS, 0) == boxed + loose && stock.getOrDefault(STONE, 0) == stone,
                "Expected " + loose + " loose bricks and " + stone + " ordinary stone, available " + stock);
    }

    private static ItemStack reserve() {
        var stack = new ItemStack(Blocks.STONE.asItem());
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("Reserved stone"));
        return stack;
    }

    private static ItemStack box(int bricks) {
        var key = Identifier.withDefaultNamespace("cyan_shulker_box");
        var box = new ItemStack(BuiltInRegistries.ITEM.getOptional(key).orElseThrow());
        box.set(DataComponents.CUSTOM_NAME, Component.literal("Wall supplies"));
        var reserve = new ItemStack(Blocks.BRICKS.asItem());
        reserve.set(DataComponents.CUSTOM_NAME, Component.literal("Reserved brick"));
        var stack = bricks == 0 ? ItemStack.EMPTY : new ItemStack(Blocks.BRICKS.asItem(), bricks);
        box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(ItemStack.EMPTY, stack, ItemStack.EMPTY, reserve)));
        return box;
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
