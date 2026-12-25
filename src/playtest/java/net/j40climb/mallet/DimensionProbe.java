package net.j40climb.mallet;

import java.util.List;
import java.util.Objects;
import net.j40climb.mallet.brush.BrushSettings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** Server-only probes in the scripted client. Run before any destination hover can replace the old session. */
public final class DimensionProbe {
    private DimensionProbe() {}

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
    public static void freshLockedBrush(ServerPlayer player, BrushSettings settings) {
        var brush = new ItemStack(player.getMainHandItem().getItem());
        lockPalette(brush, settings);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, brush);
        ToolItem.rememberMode(player, Tool.BRUSH, settings.wheelMode());
        player.inventoryMenu.broadcastChanges();
    }

    /** Configure actual brush locks before the player selects any cells. */
    public static void lockPalette(net.minecraft.world.item.ItemStack brush,
                                   net.j40climb.mallet.brush.BrushSettings settings) {
        BrushMemory.lock(brush, settings, true);
    }

    /** Read the real item before any further editor action can repair a lost or overwritten lock. */
    public static void brushMemory(ItemStack brush, BrushSettings texture, BrushSettings paint, List<BrushSettings> expected) {
        if (!Objects.equals(texture, BrushMemory.locked(brush, "texture"))) throw new AssertionError("Changed Texture lock");
        if (!Objects.equals(paint, BrushMemory.locked(brush, "paint"))) throw new AssertionError("Changed Paint lock");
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

    public static void brushLocked(ServerPlayer player, BlockPos target) {
        if (!BrushService.outline(player).equals(List.of(target)))
            throw new AssertionError("No locked server selection before travel");
    }

    public static void brushCleared(ServerPlayer player) {
        if (!BrushService.outline(player).isEmpty()) throw new AssertionError("Selection crossed levels");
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
