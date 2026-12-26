package net.j40climb.mallet;

import java.util.ArrayList;
import java.util.List;
import net.j40climb.mallet.edit.Engine;
import net.j40climb.mallet.edit.Plan;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.LockCode;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;

/** Removal of a storage shell transfers its current stacks once, in either history direction. */
final class BlockContents implements Engine.SideEffects {
    private record Removed(BlockPos pos, BlockState state, BlockEntity entity, CompoundTag data, List<ItemStack> stacks) {}
    private final ServerLevel level;
    private final List<Removed> removed = new ArrayList<>();
    private final List<ItemEntity> drops = new ArrayList<>();

    private BlockContents(ServerLevel level) { this.level = level; }

    static BlockEntity validate(ServerLevel level, BlockPos pos, ServerPlayer player) {
        var entity = level.getBlockEntity(pos);
        // Inspect loot state before touching a slot. Reading one could generate the loot.
        if (entity == null || entity instanceof RandomizableContainerBlockEntity loot && loot.getLootTable() != null
                || entity instanceof BaseContainerBlockEntity storage && !storage.canOpen(player)
                || entity instanceof BeehiveBlockEntity hive && !hive.isEmpty())
            throw new IllegalStateException("Protected contents at " + pos);
        if (entity instanceof BeaconBlockEntity && entity.saveCustomOnly(level.registryAccess()).contains(LockCode.TAG_LOCK))
            throw new IllegalStateException("Locked beacon at " + pos);
        //? if >=26.1 {
        if (entity instanceof CreakingHeartBlockEntity && entity.saveCustomOnly(level.registryAccess()).contains("creaking"))
            throw new IllegalStateException("Active creaking heart at " + pos);
        //?}
        return entity;
    }

    static int writeFlags() {
        int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
        //? if >=26.1 {
        flags |= Block.UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS | Block.UPDATE_SKIP_ON_PLACE;
        //?}
        return flags;
    }

    static boolean write(ServerLevel level, BlockPos pos, BlockState before, BlockState after, int flags) {
        //? if <26.1 {
        /*if ((flags & Block.UPDATE_SUPPRESS_DROPS) != 0)
            return LegacyShellWrite.set(level, pos, before, after, flags);
        *///?}
        return level.setBlock(pos, after, flags);
    }

    static Engine.SideEffects stage(ServerLevel level, ServerPlayer player, Plan plan) {
        var batch = new BlockContents(level);
        for (var change : plan.changes()) {
            var before = WorkshopStates.decode(change.before().block());
            if (!WorkshopStates.shell(before) || change.before().block().equals(change.after().block())) continue;
            var pos = BuildService.World.pos(change.point());
            var live = level.getBlockState(pos);
            if (!before.hasBlockEntity() || before.getBlock() == WorkshopStates.decode(change.after().block()).getBlock()) {
                batch.removed.add(new Removed(pos, live, null, null, List.of()));
                continue;
            }
            var entity = validate(level, pos, player);
            var data = entity.saveWithFullMetadata(level.registryAccess());
            var stacks = new ArrayList<ItemStack>();
            if (entity instanceof Container inventory) {
                for (int i = 0; i < inventory.getContainerSize(); i++) {
                    var stack = inventory.getItem(i);
                    if (!stack.isEmpty()) stacks.add(stack.copy());
                }
            }
            batch.removed.add(new Removed(pos, live, entity, data, stacks));
        }
        return batch;
    }

    @Override public void beforeSave() {
        // Open menus still reference the detached container until the next server tick.
        // Relinquish every slot before publishing the first drop.
        for (var source : removed)
            if (source.entity() instanceof BaseContainerBlockEntity storage) storage.clearContent();
        // This runs synchronously on the server thread. A failed spawn or journal save
        // discards all staged drops before another tick can pick them up.
        for (var source : removed) for (var stack : source.stacks()) {
            var p = source.pos();
            double y = p.getY() + (level.getBlockState(p).isAir() ? .25 : 1.05);
            var drop = new ItemEntity(level, p.getX() + .5, y, p.getZ() + .5, stack);
            drop.setDefaultPickUpDelay();
            drops.add(drop);
            if (!level.addFreshEntity(drop)) throw new IllegalStateException("Cannot spill items at " + p);
        }
    }

    @Override public void rollback() {
        // A damaged cell must not prevent recovery of independent containers.
        var failures = new ArrayList<Throwable>();
        for (var drop : drops) {
            try { drop.discard(); }
            catch (RuntimeException | Error error) { failures.add(error); }
        }
        for (var source : removed) {
            try { restore(source); }
            catch (RuntimeException | Error error) { failures.add(error); }
        }
        if (!failures.isEmpty()) {
            var failure = new IllegalStateException("Storage rollback failed");
            failures.forEach(failure::addSuppressed);
            throw failure;
        }
    }

    private void restore(Removed source) {
        var p = source.pos();
        var live = level.getBlockState(p);
        if (live.getBlock() != source.state().getBlock())
            throw new IllegalStateException("Missing storage shell at " + p);
        if (live != source.state()) {
            write(level, p, live, source.state(), writeFlags());
            if (level.getBlockState(p) != source.state()) throw new IllegalStateException("Cannot restore state at " + p);
        }
        var entity = source.entity();
        if (entity == null || level.getBlockEntity(p) == entity) return;
        // Reattach the original object so menus and a barrel's opener count agree.
        //? if >=26.1 {
        entity.loadWithComponents(net.minecraft.world.level.storage.TagValueInput.create(
                net.minecraft.util.ProblemReporter.DISCARDING, level.registryAccess(), source.data()));
        //?} else {
        /*entity.loadWithComponents(source.data(), level.registryAccess());
        *///?}
        level.setBlockEntity(entity);
        if (level.getBlockEntity(p) != entity) throw new IllegalStateException("Cannot restore contents at " + p);
        entity.setChanged();
    }
}
