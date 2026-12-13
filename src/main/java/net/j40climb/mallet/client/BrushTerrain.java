package net.j40climb.mallet.client;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMaps;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.j40climb.mallet.WorkshopStates;
import net.j40climb.mallet.brush.BrushPreview;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** A render worker sees one immutable revision, including when a preview is being replaced. */
public final class BrushTerrain {
    private record Snapshot(ClientLevel level, Long2ObjectMap<BlockState> blocks) {}
    private static volatile Snapshot visible;

    private BrushTerrain() {}

    public static Long2ObjectMap<BlockState> snapshot(Level level) {
        var shown = visible;
        return shown == null || shown.level != level ? null : shown.blocks;
    }

    public static Long2ObjectMap<BlockState> current() {
        return snapshot(net.minecraft.client.Minecraft.getInstance().level);
    }

    static void show(ClientLevel level, BrushPreview preview) {
        var old = snapshot(level);
        var next = new Long2ObjectOpenHashMap<BlockState>();
        if (level != null && preview != null) {
            preview.blocks().forEach((point, state) -> {
                if (!preview.blocked().contains(point))
                    next.put(BlockPos.asLong(point.x(),point.y(),point.z()),WorkshopStates.decode(state));
            });
        }
        visible = next.isEmpty() ? null : new Snapshot(level, Long2ObjectMaps.unmodifiable(next));
        if (level == null || next.equals(old)) return;
        var dirty = new LongOpenHashSet();
        if (old != null) for (long pos : old.keySet())
            if (!next.containsKey(pos)) SectionPos.aroundAndAtBlockPos(pos, dirty::add);
        for (long pos : next.keySet())
            if (old == null || old.get(pos) != next.get(pos)) SectionPos.aroundAndAtBlockPos(pos, dirty::add);
        for (long pos : dirty) {
            int x = SectionPos.x(pos), y = SectionPos.y(pos), z = SectionPos.z(pos);
            //? if >=26.3 {
            /*level.setSectionRangeDirty(x, y, z, x, y, z);
            *///?} else {
            net.minecraft.client.Minecraft.getInstance().levelRenderer.setSectionDirty(x, y, z);
            //?}
        }
    }
}
