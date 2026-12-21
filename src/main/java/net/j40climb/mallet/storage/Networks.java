package net.j40climb.mallet.storage;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.j40climb.mallet.ToolItem;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.BlockHitResult;

/** Keep optional APIs behind the loader check, including on dedicated servers. */
public final class Networks {
    private Networks() {}

    private static boolean applied;
    private static boolean refined;

    public static void initialize(Predicate<String> loaded) {
        //? if neoforge {
        applied = loaded.test("ae2");
        //?}
        //? if <=26.1.2 {
        refined = loaded.test("refinedstorage");
        //?}
        if (available()) PlayerMaterials.register(Networks::sources);
    }

    public static boolean available() { return refined || applied; }

    static List<InventorySource> sources(ServerPlayer player) {
        var sources = new ArrayList<InventorySource>();
        var held = player.getMainHandItem();
        if (!(held.getItem() instanceof ToolItem)) return sources;
        var links = Links.load(player);
        //? if <=26.1.2 {
        if (refined) {
            var rs = RefinedNetwork.open(player, held, links.refined());
            if (rs != null) sources.add(rs);
        }
        //?}
        //? if neoforge {
        if (applied) {
            var ae = AppliedNetwork.open(player, held, links.applied());
            if (ae != null) sources.add(ae);
        }
        //?}
        return sources;
    }

    private enum Kind { REFINED, APPLIED }

    private static Kind target(Object entity) {
        //? if <=26.1.2 {
        if (refined && RefinedNetwork.target(entity)) return Kind.REFINED;
        //?}
        //? if neoforge {
        if (applied && AppliedNetwork.target(entity)) return Kind.APPLIED;
        //?}
        return null;
    }

    public static boolean pairing(Player player, BlockHitResult hit) {
        return player != null && player.isShiftKeyDown() && player.getMainHandItem().getItem() instanceof ToolItem
                && target(player.level().getBlockEntity(hit.getBlockPos())) != null;
    }

    public static boolean bind(UseOnContext context) {
        var actor = context.getPlayer();
        if (actor == null || !actor.isShiftKeyDown()) return false;
        var pos = context.getClickedPos();
        var kind = target(context.getLevel().getBlockEntity(pos));
        if (kind == null) return false;
        if (actor instanceof ServerPlayer player && player.isAlive() && !player.isSpectator()
                && player.getAbilities().mayBuild && player.level().mayInteract(player, pos)
                //? if >=26.1 {
                && player.isWithinBlockInteractionRange(pos, 0)) {
                //?} else {
                /*&& player.canInteractWithBlock(pos, 0)) {
                *///?}
            var location = GlobalPos.of(player.level().dimension(), pos);
            try {
                var old = Links.load(player);
                boolean rs = kind == Kind.REFINED;
                var updated = rs ? new Links(location, old.applied()) : new Links(old.refined(), location);
                updated.save(player);
                ToolItem.feedback(player, (rs ? "Refined Storage" : "AE2") + " linked to your Block & Brush tools");
            } catch (IllegalStateException e) {
                ToolItem.feedback(player, e.getMessage());
            }
        }
        return true;
    }

    public static int unlink(ServerPlayer player) {
        try {
            Links.EMPTY.save(player);
            ToolItem.feedback(player, "Cleared your Block & Brush network links");
            return 1;
        } catch (IllegalStateException e) {
            ToolItem.feedback(player, e.getMessage());
            return 0;
        }
    }

    public static void forget(ServerPlayer player) { Links.forget(player); }
}
