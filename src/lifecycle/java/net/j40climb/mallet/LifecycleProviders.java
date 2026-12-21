package net.j40climb.mallet;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.j40climb.mallet.storage.Materials;
import net.j40climb.mallet.storage.PlayerMaterials;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** The cold process gets only the saved player, provider inventories and Block & Brush links. */
final class LifecycleProviders {
    private static final int INITIAL = 5;
    private static final int PAYMENT = 2;
    private static ServerPlayer previewOwner;
    private static ItemStack pairedTool;
    private static Materials.Resolved preview;

    interface Network {
        BlockPos target();
        Direction face();
        String material();
        void build();
        boolean ready();
        long insert(int count);
        long balance();
    }

    public static boolean enabled() {
        //? if neoforge || <=26.1.2 {
        return Boolean.getBoolean("block_and_brush.lifecycleProviders");
        //?} else {
        /*return false;
        *///?}
    }

    // Reacquire every provider from the world. Only the stale preview deliberately retains handles.
    private static List<Network> networks(ServerPlayer player, BlockPos anchor) {
        var networks = new ArrayList<Network>();
        //? if <=26.1.2 {
        networks.add(new LifecycleRefined(player, anchor.west(2)));
        //?}
        //? if neoforge {
        networks.add(new LifecycleAe(player, anchor.east(2)));
        //?}
        return networks;
    }

    static void seed(ServerPlayer player, BlockPos anchor) {
        for (var network : networks(player, anchor)) network.build();
        //? if has_sophisticated_backpacks {
        LifecycleBackpack.seed(player, INITIAL);
        //?}
    }

    static boolean ready(ServerPlayer player, BlockPos anchor) {
        return networks(player, anchor).stream().allMatch(Network::ready);
    }

    static void pair(ServerPlayer player, BlockPos anchor) {
        var networks = networks(player, anchor);
        for (var network : networks) {
            if (network.balance() != 0 || network.insert(INITIAL) != INITIAL) {
                throw new AssertionError("Cannot seed " + network.material());
            }
        }
        pairedTool = tool("mallet");
        holding(player, pairedTool, () -> {
            var unlinked = PlayerMaterials.resolve(player);
            for (var network : networks) stock(unlinked, network.material(), 0);
            boolean shifted = player.isShiftKeyDown();
            player.setShiftKeyDown(true);
            try {
                for (var network : networks) {
                    var pos = network.target();
                    var face = network.face();
                    var hit = new BlockHitResult(Vec3.atCenterOf(pos).relative(face, .5), face, pos, false);
                    pairedTool.getItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
                }
            } finally {
                player.setShiftKeyDown(shifted);
            }
            previewOwner = player;
            preview = PlayerMaterials.resolve(player);
            balances(player, networks, preview, INITIAL);
            preview.check(costs(networks));
        });
    }

    static void guest(ServerPlayer player, BlockPos anchor) {
        if (!ready(player, anchor) || player.position().distanceToSqr(Vec3.atCenterOf(anchor)) >= 16) {
            throw new AssertionError("Guest must be near the powered networks");
        }
        holding(player, tool("mallet"), () -> {
            var guest = PlayerMaterials.resolve(player);
            for (var network : networks(player, anchor)) {
                stock(guest, network.material(), 0);
                reject(guest, network.material(), 1);
            }
            //? if has_sophisticated_backpacks {
            stock(guest, LifecycleBackpack.MATERIAL, 0);
            //?}
        });
    }

    static void departed(ServerPlayer player, BlockPos anchor) {
        requireUnloaded(player, anchor);
        if (player != previewOwner) throw new AssertionError("Owner changed before stale preview");
        holding(player, pairedTool, () -> {
            // The original tool and player still match. A fresh resolution could mask stale access.
            for (var network : networks(player, anchor)) reject(preview, network.material(), PAYMENT);
        });
        previewOwner = null;
        pairedTool = null;
        preview = null;
        unloaded(player, anchor);
    }

    static void unloaded(ServerPlayer player, BlockPos anchor) {
        requireUnloaded(player, anchor);
        holding(player, tool("paintbrush"), () -> {
            var fresh = PlayerMaterials.resolve(player);
            for (var network : networks(player, anchor)) {
                stock(fresh, network.material(), 0);
                reject(fresh, network.material(), PAYMENT);
            }
            //? if has_sophisticated_backpacks {
            LifecycleBackpack.verify(player, INITIAL);
            stock(fresh, LifecycleBackpack.MATERIAL, INITIAL);
            reject(fresh, LifecycleBackpack.MATERIAL, INITIAL + 1);
            //?}
        });
        requireUnloaded(player, anchor);
    }

    private static void requireUnloaded(ServerPlayer player, BlockPos anchor) {
        if (player.level().hasChunkAt(anchor)) throw new AssertionError("Provider chunk loaded while away");
    }

    static void spend(ServerPlayer player, BlockPos anchor) {
        var networks = networks(player, anchor);
        holding(player, tool("sculptors_chisel"), () -> {
            var restored = PlayerMaterials.resolve(player);
            balances(player, networks, restored, INITIAL);
            int[] commits = {0};
            restored.exchange(costs(networks), () -> commits[0]++);
            if (commits[0] != 1) throw new AssertionError("Expected one payment callback");
            balances(player, networks, PlayerMaterials.resolve(player), INITIAL - PAYMENT);
        });
    }

    static void verify(ServerPlayer player, BlockPos anchor) {
        holding(player, tool("paintbrush"), () ->
                balances(player, networks(player, anchor), PlayerMaterials.resolve(player), INITIAL - PAYMENT));
    }

    private static Map<String, Integer> costs(List<Network> networks) {
        var costs = new LinkedHashMap<String, Integer>();
        for (var network : networks) costs.put(network.material(), PAYMENT);
        //? if has_sophisticated_backpacks {
        costs.put(LifecycleBackpack.MATERIAL, PAYMENT);
        //?}
        return costs;
    }

    private static void balances(ServerPlayer player, List<Network> networks, Materials.Resolved materials, int expected) {
        for (var network : networks) {
            long actual = network.balance();
            if (actual != expected) {
                throw new AssertionError(network.material() + " provider held " + actual + ", expected " + expected);
            }
            stock(materials, network.material(), expected);
        }
        //? if has_sophisticated_backpacks {
        LifecycleBackpack.verify(player, expected);
        stock(materials, LifecycleBackpack.MATERIAL, expected);
        //?}
    }

    private static void stock(Materials.Resolved materials, String id, int expected) {
        int actual = materials.stock(Set.of(id)).getOrDefault(id, 0);
        if (actual != expected) throw new AssertionError(id + " available " + actual + ", expected " + expected);
    }

    private static void reject(Materials.Resolved materials, String id, int count) {
        try {
            materials.exchange(Map.of(id, count), () -> { throw new AssertionError("Unexpected payment of " + id); });
            throw new AssertionError("Missing shortage for " + id);
        } catch (Materials.Shortage expected) {
            // Each network must refuse independently, even when the other network is also unreachable.
        }
    }

    private static ItemStack tool(String path) {
        var id = Identifier.fromNamespaceAndPath(ToolItem.MOD_ID, path);
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(id).orElseThrow());
    }

    private static void holding(ServerPlayer player, ItemStack tool, Runnable check) {
        if (!player.isAlive() || player.isCreative() || player.isSpectator()) {
            throw new AssertionError("Expected a live Survival player");
        }
        var original = player.getMainHandItem();
        player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        try {
            if (player.getMainHandItem() != tool) throw new AssertionError("Tool replaced before check");
            check.run();
        } finally {
            player.setItemInHand(InteractionHand.MAIN_HAND, original);
        }
    }
}
