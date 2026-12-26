package net.j40climb.mallet.client;

import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Local matching preferences belong to the game instance, independent of items and worlds. */
final class BrushPreferences {
    private final Path path;
    private boolean transparent;

    BrushPreferences(Path gameDirectory) {
        path = gameDirectory.resolve("config/block_and_brush/transparent-blocks.txt");
        try {
            transparent = Files.exists(path) && Boolean.parseBoolean(Files.readString(path).strip());
        } catch (IOException e) {
            LogUtils.getLogger().warn("Could not read Paintbrush preference {}", path, e);
        }
    }

    boolean transparent() { return transparent; }

    void toggleTransparent() {
        transparent = !transparent;
        try {
            Files.createDirectories(path.getParent());
            Files.writeString(path, Boolean.toString(transparent));
        } catch (IOException e) {
            LogUtils.getLogger().warn("Could not save Paintbrush preference {}", path, e);
        }
    }
}
