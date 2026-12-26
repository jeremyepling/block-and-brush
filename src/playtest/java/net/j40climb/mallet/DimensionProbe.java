package net.j40climb.mallet;

import java.util.List;
import net.j40climb.mallet.brush.BrushPreview;
import net.j40climb.mallet.brush.BrushSettings;
import net.j40climb.mallet.edit.Engine;
import net.j40climb.mallet.edit.Journal;
import net.j40climb.mallet.edit.Plan;
import net.j40climb.mallet.storage.PlayerMaterials;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** Server-only probes in the scripted client. Run before any destination hover can replace the old session. */
public final class DimensionProbe {
    private DimensionProbe() {}

    /** Isolated history, real world writes. Fail the undo save only after the barrel was removed. */
    public static final class BarrelHistory implements Engine.Store {
        private final BlockPos barrel, guard;
        private ItemStack first, second;
        private Journal journal = new Journal();
        private final Engine engine = new Engine(this);
        private final IllegalStateException failure = new IllegalStateException("Injected undo save failure");
        private ServerPlayer rejectSave;
        private AbstractContainerMenu viewer;
        private long lastTick = -1;
        private int step;

        public BarrelHistory(BlockPos pos) {
            barrel = pos;
            guard = pos.east(2);
        }

        private static ItemStack named(String label, int count) {
            var stack = new ItemStack(Items.DIAMOND, count);
            stack.set(DataComponents.CUSTOM_NAME, Component.literal(label));
            return stack;
        }

        @Override public Journal load() { return journal; }
        @Override public void save(Journal next) {
            if (rejectSave != null) {
                removed(rejectSave);
                rejectSave = null;
                throw failure;
            }
            journal = next;
        }

        private static Plan.Change place(BlockPos p, String block) {
            return new Plan.Change(new Plan.Point(p.getX(), p.getY(), p.getZ()), Plan.EMPTY, new Plan.Cell(block, null));
        }

        public boolean advance(ServerPlayer player) {
            ServerLevel level = player.level();
            if (level.getGameTime() == lastTick) return false;
            lastTick = level.getGameTime();
            var world = new BuildService.World(level, player);
            var stock = PlayerMaterials.resolve(player);
            var inventory = player.getInventory();
            if (!player.isCreative()) throw new AssertionError("Expected a Creative barrel edit");
            switch (step++) {
                case 0 -> {
                    first = named("Left", 3);
                    second = named("Right", 7);
                    removed(player);
                    noSpill(player, false);
                    var plan = new Plan("texture", List.of(place(guard, "minecraft:stone"), place(barrel, "minecraft:barrel")));
                    engine.apply(player.getUUID(), true, world, stock, plan);
                    var box = contents(player, false);
                    box.setItem(0, first.copy());
                    box.setItem(26, second.copy());
                    contents(player, true);
                }
                case 1 -> {
                    contents(player, true);
                    level.setBlock(guard, Blocks.DIRT.defaultBlockState(), Block.UPDATE_CLIENTS);
                    try {
                        engine.replay(player.getUUID(), true, world, stock, false);
                        throw new AssertionError("Undo ignored a changed second cell");
                    } catch (IllegalStateException e) {
                        if (!e.getMessage().startsWith("Block or structure changed")) throw e;
                    }
                    contents(player, true);
                    noSpill(player, false);
                    level.setBlock(guard, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
                case 2 -> {
                    contents(player, true);
                    noSpill(player, false);
                    openBarrel(player);
                    rejectSave = player;
                    try {
                        engine.replay(player.getUUID(), true, world, stock, false);
                        throw new AssertionError("Undo skipped journal save");
                    } catch (IllegalStateException e) {
                        if (e != failure || e.getSuppressed().length != 0) throw e;
                    }
                    contents(player, true);
                    noSpill(player, false);
                    checkViewer(player);
                }
                case 3 -> {
                    contents(player, true);
                    noSpill(player, false);
                    checkViewer(player);
                    // Transfer through the original menu, before any reopen could repair a stale holder.
                    var slot = viewer.getSlot(0);
                    viewer.setCarried(slot.remove(first.getCount()));
                    if (!ItemStack.matches(first, viewer.getCarried()) || !slot.getItem().isEmpty()
                            || !((Container) level.getBlockEntity(barrel)).getItem(0).isEmpty())
                        throw new AssertionError("Rollback left the viewer detached from the live barrel");
                    slot.set(viewer.getCarried());
                    viewer.setCarried(ItemStack.EMPTY);
                    contents(player, true);
                    player.closeContainer();
                    if (level.getBlockState(barrel).getValue(BlockStateProperties.OPEN))
                        throw new AssertionError("Restored barrel stayed open after its viewer closed");
                    openBarrel(player);
                    engine.replay(player.getUUID(), true, world, stock, false);
                    removed(player);
                    if (viewer.stillValid(player) || !viewer.getSlot(0).getItem().isEmpty()
                            || !viewer.getSlot(26).getItem().isEmpty())
                        throw new AssertionError("Successful Undo retained a usable barrel or duplicate stacks");
                    player.closeContainer();
                    spill(player);
                }
                case 4 -> {
                    removed(player);
                    var drops = spill(player);
                    for (var drop : drops) {
                        int slot = ItemStack.matches(first, drop.getItem()) ? 25 : 26;
                        if (!inventory.getItem(slot).isEmpty()) throw new AssertionError("Occupied recovery slot");
                        inventory.setItem(slot, drop.getItem().copy());
                        drop.discard();
                    }
                    noSpill(player, true);
                }
                case 5 -> {
                    noSpill(player, true);
                    engine.replay(player.getUUID(), true, world, stock, true);
                    contents(player, false);
                    noSpill(player, true);
                }
                case 6 -> {
                    contents(player, false);
                    noSpill(player, true);
                    engine.replay(player.getUUID(), true, world, stock, false);
                    removed(player);
                    noSpill(player, true);
                }
                case 7 -> {
                    removed(player);
                    noSpill(player, true);
                    // Ordinary vanilla removal must still drop contents outside the editing transaction.
                    level.setBlock(barrel, Blocks.BARREL.defaultBlockState(), Block.UPDATE_ALL);
                    contents(player, false).setItem(0, named("Vanilla", 5));
                    level.setBlock(barrel, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                    vanillaDrop(player);
                }
                case 8 -> {
                    removed(player);
                    vanillaDrop(player).discard();
                    noSpill(player, true);
                    // Reuse the two cleared cells. Only the tool places the lamp and the pumpkin head.
                    level.setBlock(barrel.west(), Blocks.REDSTONE_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
                    level.setBlock(guard.below(2), Blocks.SNOW_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
                    level.setBlock(guard.below(), Blocks.SNOW_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
                    checkShells(level, false);
                    var plan = new Plan("texture", List.of(
                            place(barrel, WorkshopStates.material(Blocks.REDSTONE_LAMP)),
                            place(guard, WorkshopStates.material(Blocks.CARVED_PUMPKIN))));
                    engine.apply(player.getUUID(), true, world, stock, plan);
                    checkShells(level, true);
                }
                case 9 -> {
                    checkShells(level, true);
                    engine.replay(player.getUUID(), true, world, stock, false);
                    checkShells(level, false);
                    engine.replay(player.getUUID(), true, world, stock, true);
                    checkShells(level, true);
                }
                case 10 -> {
                    checkShells(level, true);
                    engine.replay(player.getUUID(), true, world, stock, false);
                    checkShells(level, false);
                    for (var pos : List.of(barrel.west(), guard.below(), guard.below(2)))
                        level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                    return true;
                }
            }
            return false;
        }

        private void checkShells(ServerLevel level, boolean placed) {
            var lamp = level.getBlockState(barrel);
            var head = level.getBlockState(guard);
            if (!level.hasNeighborSignal(barrel)
                    || (placed ? !lamp.is(Blocks.REDSTONE_LAMP) || !lamp.getValue(BlockStateProperties.LIT) : !lamp.isAir()))
                throw new AssertionError("Powered lamp did not follow the edit at step " + step + ": " + lamp);
            if ((placed ? !head.is(Blocks.CARVED_PUMPKIN) : !head.isAir())
                    || !level.getBlockState(guard.below()).is(Blocks.SNOW_BLOCK)
                    || !level.getBlockState(guard.below(2)).is(Blocks.SNOW_BLOCK)
                    || !level.getEntities((net.minecraft.world.entity.Entity) null, new AABB(guard).inflate(4),
                            e -> BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString().equals("minecraft:snow_golem")).isEmpty())
                throw new AssertionError("Tool assembled or damaged the snow golem body at step " + step);
        }

        private void openBarrel(ServerPlayer player) {
            var level = player.level();
            player.openMenu(level.getBlockState(barrel).getMenuProvider(level, barrel));
            viewer = player.containerMenu;
            checkViewer(player);
        }

        private void checkViewer(ServerPlayer player) {
            if (viewer == player.inventoryMenu || viewer != player.containerMenu || !viewer.stillValid(player)
                    || !player.level().getBlockState(barrel).getValue(BlockStateProperties.OPEN)
                    || !viewer.getCarried().isEmpty() || !ItemStack.matches(first, viewer.getSlot(0).getItem())
                    || !ItemStack.matches(second, viewer.getSlot(26).getItem()))
                throw new AssertionError("Barrel viewer lost its live slots during step " + step);
        }

        private ItemEntity vanillaDrop(ServerPlayer player) {
            var drops = drops(player);
            if (drops.size() != 1 || !ItemStack.matches(named("Vanilla", 5), drops.getFirst().getItem()))
                throw new AssertionError("Vanilla removal must spill one named stack, found " + drops);
            return drops.getFirst();
        }

        private Container contents(ServerPlayer player, boolean filled) {
            var level = player.level();
            if (!level.getBlockState(barrel).is(Blocks.BARREL) || !(level.getBlockEntity(barrel) instanceof Container box))
                throw new AssertionError("Missing barrel during step " + step);
            for (int i = 0; i < box.getContainerSize(); i++) {
                var expected = filled && i == 0 ? first : filled && i == 26 ? second : ItemStack.EMPTY;
                if (!ItemStack.matches(expected, box.getItem(i)))
                    throw new AssertionError("Wrong barrel contents at " + i + " during step " + step);
            }
            return box;
        }

        private void removed(ServerPlayer player) {
            var level = player.level();
            if (!level.getBlockState(barrel).isAir() || level.getBlockEntity(barrel) != null || !level.getBlockState(guard).isAir())
                throw new AssertionError("Barrel edit was not removed during step " + step);
        }

        private List<ItemEntity> drops(ServerPlayer player) {
            return player.level().getEntitiesOfClass(ItemEntity.class, new AABB(barrel).inflate(5));
        }

        private List<ItemEntity> spill(ServerPlayer player) {
            var drops = drops(player);
            if (player.getInventory().countItem(Items.DIAMOND) != 0 || drops.size() != 2
                    || drops.stream().noneMatch(e -> ItemStack.matches(first, e.getItem()))
                    || drops.stream().noneMatch(e -> ItemStack.matches(second, e.getItem())))
                throw new AssertionError("Expected exactly the two named stacks after undo: " + drops);
            return drops;
        }

        private void noSpill(ServerPlayer player, boolean recovered) {
            var inventory = player.getInventory();
            if (!drops(player).isEmpty() || inventory.countItem(Items.DIAMOND) != (recovered ? 10 : 0)
                    || recovered && (!ItemStack.matches(first, inventory.getItem(25))
                    || !ItemStack.matches(second, inventory.getItem(26))))
                throw new AssertionError("Lost or duplicated barrel contents during step " + step);
        }
    }

    public static void latePreview(net.minecraft.world.level.Level level,
                                   net.j40climb.mallet.brush.BrushPreview old, BlockPos target) {
        BrushNetwork.receive(BrushPackets.in(level, BrushPackets.Result.TYPE,
                new BrushPackets.Result(old, 0, List.of(target))));
    }

    public static void delayedCancel(ServerPlayer player, long id) {
        BrushNetwork.receive(player, BrushPackets.in(player.level(), BrushPackets.Request.TYPE,
                new BrushPackets.Request("cancel", id, null, null, null)));
    }

    public static void preset(net.minecraft.world.item.ItemStack brush, long seed) {
        BrushMemory.save(brush, net.j40climb.mallet.brush.BrushSettings.defaults(
                "paint", List.of("minecraft:red_wool"), seed));
    }

    public static boolean saved(net.minecraft.world.item.ItemStack brush, long seed) {
        var mixes = BrushMemory.mixes(brush);
        return mixes.size() == 1 && mixes.getFirst().seed() == seed;
    }

    /** Simulate a brush saved while another mod's materials were installed. */
    public static void savePalettes(ServerPlayer player, BrushSettings... entries) {
        for (var entry : entries)
            if (!BrushMemory.save(player.getMainHandItem(), entry)) throw new AssertionError("Cannot seed " + entry);
        player.inventoryMenu.broadcastChanges();
    }

    /** A new stack avoids the current brush's most recent in-memory draft. */
    public static void legacyPaint(ServerPlayer player, BrushSettings settings) {
        var brush = new ItemStack(player.getMainHandItem().getItem());
        if (!BrushMemory.save(brush, settings) || !BrushMemory.mixes(brush).equals(List.of(settings))
                || settings.intensity() != 35) throw new AssertionError("Expected an unchanged legacy palette");
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, brush);
        ToolItem.rememberMode(player, Tool.BRUSH, "paint");
        player.inventoryMenu.broadcastChanges();
    }

    /** No preset, lock, offhand sample or remembered draft can supply the opening colors. */
    public static void freshBlendBrush(ServerPlayer player) {
        if (!player.getOffhandItem().isEmpty()) throw new AssertionError("Expected an empty offhand");
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(player.getMainHandItem().getItem()));
        ToolItem.rememberMode(player, Tool.BRUSH, "texture");
        player.inventoryMenu.broadcastChanges();
    }

    /** A fresh stack keeps earlier saved palettes and drafts out of this controlled stroke. */
    public static void freshPresetBrush(ServerPlayer player, BrushSettings settings) {
        var brush = new ItemStack(player.getMainHandItem().getItem());
        savePreset(brush, settings);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, brush);
        ToolItem.rememberMode(player, Tool.BRUSH, settings.wheelMode());
        player.inventoryMenu.broadcastChanges();
    }

    public static void savePreset(ItemStack brush, BrushSettings settings) {
        if (!BrushMemory.save(brush, settings)) throw new AssertionError("Cannot save " + settings);
    }

    public static void brushMemory(ItemStack brush, List<BrushSettings> expected) {
        var actual = BrushMemory.mixes(brush);
        if (!expected.equals(actual)) throw new AssertionError("Wrong saved palettes or order: " + actual);
    }

    public static void delayedNetherUndo(ServerPlayer player) {
        BrushNetwork.receive(player, new BrushPackets.Scoped<>(BrushPackets.Request.TYPE,
                Identifier.parse("minecraft:the_nether"), new BrushPackets.Request("undo", 0, null, null, null)));
    }

    public static boolean prepareHistoricalWallMode(ServerPlayer player) {
        // These scenes need the old wall geometry and its original undo history.
        ToolItem.rememberMode(player, Tool.MALLET, "wall");
        return true;
    }

    public static boolean prepareHistoricalWallEditMode(ServerPlayer player) {
        // The legacy wall comparison still exercises its editor through normal inputs.
        ToolItem.rememberMode(player, Tool.MALLET, "edit");
        return true;
    }

    public static void checkSelection(ServerPlayer player, java.util.Set<BlockPos> expected) {
        var selected = BrushService.outline(player);
        if (selected.size() != expected.size() || !expected.containsAll(selected))
            throw new AssertionError("Unexpected floor selection " + selected);
    }

    public static void brushLocked(ServerPlayer player, BlockPos target) {
        if (!BrushService.outline(player).equals(List.of(target)))
            throw new AssertionError("No locked server selection before travel");
    }

    public static void brushCleared(ServerPlayer player) {
        if (!BrushService.outline(player).isEmpty()) throw new AssertionError("Selection crossed levels");
    }

    public static void staleSuggestion(ServerPlayer player, BrushPreview old, BrushPreview current) {
        var result = BrushService.dispatch(player, new BrushPackets.Request("suggest", old.id(), old.settings(), null, null));
        if (!current.equals(result))
            throw new AssertionError("Late suggestion changed explicit preview " + current.id() + " to "
                    + (result == null ? "null" : result.id() + " " + result.settings()));
    }

    public static long pendingBrush(ServerPlayer player, long revision) {
        // Refresh the selected surface without delivering or acknowledging the newer revision.
        return BrushService.dispatch(player, new BrushPackets.Request("edit", revision, null, null, null)).id();
    }

    public static void refuseOldApply(ServerPlayer player, long revision) {
        brushCleared(player);
        try {
            BrushService.dispatch(player, new BrushPackets.Request("apply", revision, null, null, null));
            throw new AssertionError("Old Apply survived travel");
        } catch (IllegalStateException refused) {
            if (!refused.getMessage().startsWith("Select the surface again")) throw refused;
        }
    }

    // A stock refresh can be outstanding while the last rendered wall is still authorized.
    private static final long REFRESH = 1_000_000;

    public static void pendingRefresh(ServerPlayer player, BlockPos target, int width) {
        var draft = MalletService.offer(player, REFRESH, target, Direction.NORTH, List.of());
        if (draft.width() != width || !draft.message().isEmpty())
            throw new AssertionError("Wrong pending draft before travel: " + draft);
    }

    public static void malletCleared(ServerPlayer player, BlockPos target) {
        if (MalletService.accept(player, REFRESH)) throw new AssertionError("Old refresh survived travel");
        if (!MalletService.use(player, target, Direction.NORTH).equals("Wait for the Mallet preview"))
            throw new AssertionError("Old Use survived travel");
    }
}
