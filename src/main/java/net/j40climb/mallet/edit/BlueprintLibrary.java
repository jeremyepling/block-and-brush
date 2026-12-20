package net.j40climb.mallet.edit;

import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import static net.j40climb.mallet.edit.Plan.*;

/** One directory per player across the saves of this instance. A library entry never retains a pending Cut. */
public record BlueprintLibrary(Path directory) {
    public static final int NAME_LENGTH = 24;
    public static final int LIMIT = 48;
    private static final Gson JSON = new Gson();
    private record Block(Point point, Cell cell) {}
    private record Saved(int version, Point first, Point second, List<Block> blocks) {}

    public static BlueprintLibrary personal(Path instance, UUID player) {
        return new BlueprintLibrary(instance.resolve("config").resolve("builders_workshop")
                .resolve("blueprints").resolve(player.toString()));
    }

    private static String checked(String name) {
        if (name.isBlank() || name.length() > NAME_LENGTH || !name.equals(name.strip())
                || name.chars().anyMatch(Character::isISOControl)) throw new IllegalArgumentException("Invalid blueprint name");
        return name;
    }

    private Path file(String name) {
        return directory.resolve(HexFormat.of().formatHex(checked(name).getBytes(StandardCharsets.UTF_8)) + ".bp");
    }

    public List<String> names() throws IOException {
        if (!Files.exists(directory)) return List.of();
        try (var files = Files.list(directory)) {
            return files.map(p -> p.getFileName().toString()).filter(n -> n.matches("(?:[0-9a-f]{2}){1,72}\\.bp"))
                    .map(n -> new String(HexFormat.of().parseHex(n,0,n.length()-3),StandardCharsets.UTF_8))
                    .filter(n -> n.length() <= NAME_LENGTH)
                    .sorted(String.CASE_INSENSITIVE_ORDER).limit(LIMIT).toList();
        }
    }

    public void save(String name, Blueprint blueprint) throws IOException {
        Path dest = file(name);
        if (Files.exists(dest)) throw new IllegalStateException("That name is taken. Choose another.");
        if (names().size() >= LIMIT) throw new IllegalStateException("Blueprint library full");
        Files.createDirectories(directory);
        var saved = new Saved(1,blueprint.first(),blueprint.second(),blueprint.cells().entrySet().stream()
                .map(e -> new Block(e.getKey(),e.getValue())).toList());
        Path temp = Files.createTempFile(directory,"plan-",".tmp");
        try {
            try (var out = new OutputStreamWriter(new GZIPOutputStream(Files.newOutputStream(temp)),StandardCharsets.UTF_8)) {
                JSON.toJson(saved,out);
            }
            Files.move(temp,dest,StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    public Blueprint load(String name) throws IOException {
        try (var in = new InputStreamReader(new GZIPInputStream(Files.newInputStream(file(name))),StandardCharsets.UTF_8)) {
            var saved = JSON.fromJson(in,Saved.class);
            if (saved.version() != 1) throw new IOException("Unknown blueprint version");
            var cells = new HashMap<Point,Cell>();
            for (var block : saved.blocks()) {
                if (cells.put(block.point(),block.cell()) != null) throw new IOException("Duplicate block");
            }
            return new Blueprint(saved.first(),saved.second(),cells);
        } catch (JsonParseException | NullPointerException | IllegalArgumentException invalid) {
            throw new IOException("Invalid blueprint",invalid);
        }
    }
}
