package net.j40climb.mallet.edit;

import com.google.gson.*;
import com.google.gson.stream.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import static net.j40climb.mallet.edit.Plan.*;

/** Never assume an unreadable journal means an empty one. Replace one complete snapshot per edit. */
public record FileStore(Path path) implements Engine.Store {
    private static final Gson JSON = new Gson();

    /** The same schema 1 coordinates occur in both history and personal sample pages. */
    public static final class PointAdapter extends TypeAdapter<Point> {
        @Override public void write(JsonWriter out, Point p) throws IOException {
            out.jsonValue("{\"x\":"+p.x()+",\"y\":"+p.y()+",\"z\":"+p.z()+"}");
        }
        @Override public Point read(JsonReader in) throws IOException {
            return JSON.getAdapter(Point.class).read(in);
        }
    }

    // The same immutable cells often recur thousands of times, including entire roof footprints.
    // Bound retained data independently of world size and let Gson escape all block state strings.
    private static final class CellAdapter extends TypeAdapter<Cell> {
        private final Map<Cell,String> encoded = new LinkedHashMap<>(16,.75f,true) {
            protected boolean removeEldestEntry(Map.Entry<Cell,String> entry) { return size() > 256; }
        };

        @Override public void write(JsonWriter out, Cell cell) throws IOException {
            String value;
            synchronized (encoded) {
                value = encoded.computeIfAbsent(cell,JSON::toJson);
            }
            out.jsonValue(value);
        }
        @Override public Cell read(JsonReader in) throws IOException {
            return JSON.getAdapter(Cell.class).read(in);
        }
    }

    private static final Gson WRITER = new GsonBuilder()
            .registerTypeAdapter(Point.class,new PointAdapter().nullSafe())
            .registerTypeAdapter(Cell.class,new CellAdapter().nullSafe())
            .create();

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
            try (var writer = Files.newBufferedWriter(tmp)) { WRITER.toJson(next,writer); }
            Files.move(tmp,path,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException | RuntimeException e) {
            throw new IllegalStateException("Cannot save Builder's Workshop history", e);
        }
    }
}
