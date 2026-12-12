package net.j40climb.mallet.edit;

import com.google.gson.Gson;
import java.io.*;
import java.nio.file.*;

/** Never assume an unreadable journal means an empty one. Replace one complete snapshot per edit. */
public record FileStore(Path path) implements Engine.Store {
    private static final Gson JSON = new Gson();

    @Override public Journal load() {
        if (Files.notExists(path)) return new Journal();
        try (var reader = Files.newBufferedReader(path)) {
            var state = JSON.fromJson(reader,Journal.class);
            if (state == null) throw new IOException("Empty journal");
            return state;
        } catch (IOException | RuntimeException e) {
            throw new IllegalStateException("Cannot open Builder's Workshop history", e);
        }
    }

    @Override public void save(Journal next) {
        try {
            Files.createDirectories(path.toAbsolutePath().getParent());
            var tmp = path.resolveSibling(path.getFileName()+".tmp");
            try (var writer = Files.newBufferedWriter(tmp)) { JSON.toJson(next,writer); }
            Files.move(tmp,path,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException | RuntimeException e) {
            throw new IllegalStateException("Cannot save Builder's Workshop history", e);
        }
    }
}
