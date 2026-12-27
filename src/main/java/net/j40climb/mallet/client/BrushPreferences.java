package net.j40climb.mallet.client;

import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Local matching preferences belong to the game instance, independent of items and worlds. */
final class BrushPreferences {
    enum Filter {
        TRANSPARENT("transparent-blocks"), STAIRS_AND_SLABS("stairs-and-slabs");

        final String filename;
        Filter(String name) { filename = name + ".txt"; }
    }

    private final Path directory;
    private final java.util.EnumSet<Filter> enabled = java.util.EnumSet.noneOf(Filter.class);

    BrushPreferences(Path gameDirectory) {
        directory = gameDirectory.resolve("config/block_and_brush");
        for (var filter : Filter.values()) {
            var path = directory.resolve(filter.filename);
            try {
                if (Files.exists(path) && Boolean.parseBoolean(Files.readString(path).strip())) enabled.add(filter);
            } catch (IOException e) {
                LogUtils.getLogger().warn("Could not read Paintbrush preference {}", path, e);
            }
        }
    }

    boolean transparent() { return enabled.contains(Filter.TRANSPARENT); }
    boolean stairsAndSlabs() { return enabled.contains(Filter.STAIRS_AND_SLABS); }

    void toggle(Filter filter) {
        if (!enabled.add(filter)) enabled.remove(filter);
        var path = directory.resolve(filter.filename);
        try {
            Files.createDirectories(directory);
            Files.writeString(path, Boolean.toString(enabled.contains(filter)));
        } catch (IOException e) {
            LogUtils.getLogger().warn("Could not save Paintbrush preference {}", path, e);
        }
    }
}
