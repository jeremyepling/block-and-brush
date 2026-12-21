package net.j40climb.mallet.storage;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

/**
 * Private, spendable restitution when a provider has already debited an aborted edit.
 * Publish this draft AFTER all providers so its rollback precedes their restitution.
 * Do not depend on an empty player slot, a working transmitter or a safe reverse route.
 */
record Recovery(Path identity, Map<String,Integer> stock, Claims claims) implements InventorySource {
    // Keep issued restitution durable even if the provider goes away. Save redemptions in
    // the same player record as inventory so both roll back together on an interrupted save.
    interface Claims {
        Map<String,Integer> read();
        void write(Map<String,Integer> redeemed);
    }

    // Vanilla preserves entity tags even when this mod is absent. A missing loader
    // attachment must never turn a lifetime issue total back into spendable stock.
    private static final String CLAIMED = "block_and_brush.recovery_claimed";

    private static boolean marked(ServerPlayer player) {
        //? if >=26.1 {
        return player.entityTags().contains(CLAIMED);
        //?} else {
        /*return player.getTags().contains(CLAIMED);
        *///?}
    }

    private static Path file(ServerPlayer player) {
        ServerLevel level = player.level();
        var root = level.getServer().getWorldPath(LevelResource.ROOT).resolve("data/block_and_brush/recovery");
        return ledger(root, player.getUUID());
    }

    static Path ledger(Path root, java.util.UUID owner) {
        // Legacy files contain only the remaining balance. Never expose cumulative issues
        // as spendable balances to an older installation.
        var legacy = root.resolve(owner + ".properties");
        var issued = root.resolve(owner + ".issued");
        if (!Files.notExists(legacy)) {
            if (!Files.notExists(issued)) throw new IllegalStateException("Conflicting Block & Brush recovery files");
            try {
                Files.move(legacy, issued, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException e) {
                throw new IllegalStateException("Cannot migrate Block & Brush recovery inventory", e);
            }
        }
        return issued;
    }

    static Recovery open(ServerPlayer player) {
        return open(file(player), new Claims() {
            public Map<String,Integer> read() {
                var redeemed = RecoveryReceipts.read(player);
                if (redeemed.isEmpty() && marked(player)) {
                    throw new IllegalStateException("Missing Block & Brush recovery receipts");
                }
                return redeemed;
            }
            public void write(Map<String,Integer> redeemed) {
                if (player.isRemoved() || !player.isAlive()) throw new IllegalStateException("Recovery unavailable");
                boolean mark = !redeemed.isEmpty() && !marked(player);
                if (mark && !player.addTag(CLAIMED)) throw new IllegalStateException("No room for recovery marker");
                try {
                    RecoveryReceipts.write(player, redeemed);
                } catch (RuntimeException | Error failure) {
                    if (mark) player.removeTag(CLAIMED);
                    throw failure;
                }
                if (redeemed.isEmpty()) player.removeTag(CLAIMED);
            }
        });
    }

    static Recovery open(Path path, Claims claims) {
        return new Recovery(path, subtract(read(path), claims.read()), claims);
    }

    private static Map<String,Integer> subtract(Map<String,Integer> issued, Map<String,Integer> used) {
        if (used.isEmpty()) return issued;
        var result = new HashMap<>(issued);
        used.forEach((key, n) -> {
            int total = issued.getOrDefault(key, 0);
            if (n <= 0 || n > total) throw new IllegalStateException("Invalid Block & Brush recovery balance");
            if (n == total) result.remove(key);
            else result.put(key, total - n);
        });
        return Map.copyOf(result);
    }

    void replace(Map<String,Integer> expected, Map<String,Integer> next) {
        var issued = read(identity);
        if (!subtract(issued, claims.read()).equals(expected)) {
            throw new IllegalStateException("Recovery inventory changed");
        }
        claims.write(subtract(issued, next));
    }

    static Map<String,Integer> read(Path path) {
        if (Files.notExists(path)) return Map.of();
        var properties = new Properties();
        try (var reader = Files.newBufferedReader(path)) {
            properties.load(reader);
            Map<String,Integer> result = new HashMap<>();
            for (String id : properties.stringPropertyNames()) {
                int count = Integer.parseInt(properties.getProperty(id));
                if (count <= 0) throw new IllegalArgumentException(id);
                result.put(id, count);
            }
            return Map.copyOf(result);
        } catch (IOException | IllegalArgumentException e) {
            throw new IllegalStateException("Cannot read Block & Brush recovery inventory", e);
        }
    }

    static void reserve(ServerPlayer player, Map<String,Integer> taken) {
        Path path = file(player);
        var result = new HashMap<>(read(path));
        taken.forEach((key, n) -> result.merge(key, n, Math::addExact));
        save(path, result);
        net.j40climb.mallet.ToolItem.feedback(player,
                "Block & Brush saved materials from a cancelled edit. Use /mallet recover to collect them.");
        com.mojang.logging.LogUtils.getLogger().warn("Recovered aborted Block & Brush withdrawal for {}: {}",
                player.getUUID(), taken);
    }

    static void save(Path path, Map<String,Integer> values) {
        try {
            if (values.isEmpty()) {
                Files.deleteIfExists(path);
                return;
            }
            Files.createDirectories(path.getParent());
            Path draft = path.resolveSibling(path.getFileName() + ".tmp");
            var properties = new Properties();
            values.forEach((key, n) -> properties.setProperty(key, n.toString()));
            try (var writer = Files.newBufferedWriter(draft)) {
                properties.store(writer, "Block & Brush recovered materials");
            }
            Files.move(draft, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot save Block & Brush recovery inventory " + values, e);
        }
    }

    @Override public Transaction begin() {
        return new Transaction() {
            private final Map<String,Integer> draft = new HashMap<>(stock);
            private boolean written;
            @Override public long extract(String id, long count) {
                int available = draft.getOrDefault(id, 0);
                int take = (int) Math.min(count, available);
                if (available == take) draft.remove(id);
                else draft.put(id, available - take);
                return take;
            }
            @Override public long insert(String id, long count) { return 0; }
            @Override public void apply() {
                if (draft.equals(stock)) return;
                replace(stock, draft);
                written = true;
            }
            @Override public void rollback() {
                if (written) replace(draft, stock);
            }
        };
    }
}
