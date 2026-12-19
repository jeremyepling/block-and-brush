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

    // The same immutable cells often recur thousands of times, including entire roof footprints.
    // Bound retained data independently of world size and let Gson escape all block state strings.
    private static final Map<Cell,String> ENCODED = new LinkedHashMap<>(16,.75f,true) {
        protected boolean removeEldestEntry(Map.Entry<Cell,String> entry) { return size() > 256; }
    };

    private static synchronized String cell(Cell value) {
        return ENCODED.computeIfAbsent(value,JSON::toJson);
    }

    // Emit each repeated schema 1 record with one writer call. Only coordinates are raw numbers.
    private static final class ChangeAdapter extends TypeAdapter<Change> {
        @Override public void write(JsonWriter out, Change change) throws IOException {
            Point p = change.point();
            out.jsonValue("{\"point\":{\"x\":"+p.x()+",\"y\":"+p.y()+",\"z\":"+p.z()
                    +"},\"before\":"+cell(change.before())+",\"after\":"+cell(change.after())+"}");
        }
        @Override public Change read(JsonReader in) throws IOException {
            return JSON.getAdapter(Change.class).read(in);
        }
    }

    private static final class MemberAdapter extends TypeAdapter<Journal.Member> {
        @Override public void write(JsonWriter out, Journal.Member member) throws IOException {
            Point p = member.point();
            out.jsonValue("{\"point\":{\"x\":"+p.x()+",\"y\":"+p.y()+",\"z\":"+p.z()
                    +"},\"cell\":"+cell(member.cell())+"}");
        }
        @Override public Journal.Member read(JsonReader in) throws IOException {
            return JSON.getAdapter(Journal.Member.class).read(in);
        }
    }

    private static final Gson WRITER = new GsonBuilder()
            .registerTypeAdapter(Change.class,new ChangeAdapter())
            .registerTypeAdapter(Journal.Member.class,new MemberAdapter())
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
