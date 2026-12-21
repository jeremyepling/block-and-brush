package net.j40climb.mallet.storage;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

/** Per-world, per-player targets. Access itself is never cached. Server thread only. */
record Links(GlobalPos refined, GlobalPos applied) {
    private static final Map<ServerPlayer, Links> CACHE = new WeakHashMap<>();
    static final Links EMPTY = new Links(null, null);

    static void forget(ServerPlayer player) { CACHE.remove(player); }

    private static Path file(ServerPlayer player) {
        ServerLevel level = player.level();
        return level.getServer().getWorldPath(LevelResource.ROOT).resolve("data/block_and_brush/links")
                .resolve(player.getUUID() + ".json");
    }

    static Links load(ServerPlayer player) {
        return CACHE.computeIfAbsent(player, owner -> {
            Path path = file(owner);
            if (Files.notExists(path)) return EMPTY;
            try {
                var json = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
                return new Links(read(json, "refinedstorage"), read(json, "ae2"));
            } catch (IOException | RuntimeException e) {
                throw new IllegalStateException("Cannot read Block & Brush network links", e);
            }
        });
    }

    private static GlobalPos read(JsonObject json, String key) {
        return json.has(key) ? GlobalPos.CODEC.parse(JsonOps.INSTANCE, json.get(key)).getOrThrow() : null;
    }

    void save(ServerPlayer player) {
        Path path = file(player);
        try {
            if (equals(EMPTY)) {
                Files.deleteIfExists(path);
            } else {
                var json = new JsonObject();
                if (refined != null) json.add("refinedstorage", GlobalPos.CODEC.encodeStart(JsonOps.INSTANCE, refined).getOrThrow());
                if (applied != null) json.add("ae2", GlobalPos.CODEC.encodeStart(JsonOps.INSTANCE, applied).getOrThrow());
                Files.createDirectories(path.getParent());
                var draft = path.resolveSibling(path.getFileName() + ".tmp");
                Files.writeString(draft, json.toString());
                Files.move(draft, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            }
            CACHE.put(player, this);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot save Block & Brush network links", e);
        }
    }
}
