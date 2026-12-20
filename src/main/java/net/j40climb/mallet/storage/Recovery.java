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
record Recovery(Path identity, Map<String,Integer> stock) implements InventorySource {
    private static Path file(ServerPlayer player) {
        ServerLevel level = player.level();
        return level.getServer().getWorldPath(LevelResource.ROOT).resolve("data/builders_workshop/recovery")
                .resolve(player.getUUID() + ".properties");
    }

    static Recovery open(ServerPlayer player) {
        Path path = file(player);
        return new Recovery(path, read(path));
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
            throw new IllegalStateException("Cannot read Workshop recovery inventory", e);
        }
    }

    static void reserve(ServerPlayer player, Map<String,Integer> taken) {
        Path path = file(player);
        var result = new HashMap<>(read(path));
        taken.forEach((key, n) -> result.merge(key, n, Math::addExact));
        save(path, result);
        net.j40climb.mallet.ToolItem.feedback(player,
                "Workshop saved materials from a cancelled edit. Use /mallet recover to collect them.");
        com.mojang.logging.LogUtils.getLogger().warn("Recovered aborted Workshop withdrawal for {}: {}",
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
                properties.store(writer, "Workshop recovered materials");
            }
            Files.move(draft, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot save Workshop recovery inventory " + values, e);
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
                if (!read(identity).equals(stock)) throw new IllegalStateException("Recovery inventory changed");
                save(identity, draft);
                written = true;
            }
            @Override public void rollback() {
                if (written) save(identity, stock);
            }
        };
    }
}
