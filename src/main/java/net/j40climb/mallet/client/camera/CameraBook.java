package net.j40climb.mallet.client.camera;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import net.minecraft.world.phys.Vec3;

/** Six numbered wheel slots. Publish a change to the client only after replacing the file. */
public final class CameraBook {
    static final int LIMIT = 6;
    private static final Gson JSON = new Gson();

    // Gson skips the extra fov property in older saves.
    public record Pose(double x, double y, double z, float yaw, float pitch) {
        public Pose {
            if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)
                    || !Float.isFinite(yaw) || !Float.isFinite(pitch))
                throw new IllegalArgumentException("Non-finite camera pose");
            pitch = Math.clamp(pitch, -90, 90);
        }

        public Vec3 position() { return new Vec3(x, y, z); }
    }

    public record View(int id, Pose pose, boolean grounded, boolean grayscale) {}

    private final Path file;
    private List<View> views;

    static CameraBook open(Path root, UUID world, UUID player, String dimension) throws IOException {
        // Dimension IDs may include a colon and slashes. Keep every dimension in a single file.
        var name = UUID.nameUUIDFromBytes(dimension.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        return new CameraBook(root.resolve(world.toString()).resolve(player.toString()).resolve(name + ".json"));
    }

    private CameraBook(Path file) throws IOException {
        this.file = file;
        views = List.of();
        if (Files.notExists(file)) return;
        if (Files.size(file) > 16384) throw new IOException("Camera list too large");
        try {
            var entries = JSON.fromJson(Files.readString(file), View[].class);
            if (entries == null) throw new IOException("Missing camera list");
            for (var view : entries) {
                if (view == null || view.pose() == null || view.id() < 1 || view.id() > LIMIT || find(view.id()) != null)
                    throw new IOException("Invalid camera slot");
                views = with(view.id(), view);
            }
        } catch (JsonParseException | IllegalArgumentException e) {
            throw new IOException("Invalid camera data", e);
        }
    }

    List<View> views() { return views; }

    View nextAfter(int selected) {
        for (var view : views) if (view.id() > selected) return view;
        return views.isEmpty() ? null : views.getFirst();
    }

    View find(int id) {
        for (var view : views) if (view.id() == id) return view;
        return null;
    }

    int firstFree() {
        for (int i = 1; i <= LIMIT; i++) if (find(i) == null) return i;
        return 0;
    }

    void save(View view) throws IOException {
        if (view.id() < 1 || view.id() > LIMIT || view.pose() == null)
            throw new IllegalArgumentException("Invalid camera slot");
        write(with(view.id(), view));
    }

    void delete(int id) throws IOException {
        if (find(id) != null) write(with(id, null));
    }

    private List<View> with(int id, View replacement) {
        var next = new ArrayList<>(views);
        next.removeIf(view -> view.id() == id);
        if (replacement != null) next.add(replacement);
        next.sort(Comparator.comparingInt(View::id));
        return List.copyOf(next);
    }

    private void write(List<View> next) throws IOException {
        Files.createDirectories(file.getParent());
        var temp = Files.createTempFile(file.getParent(), "views-", ".tmp");
        try {
            Files.writeString(temp, JSON.toJson(next));
            Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            views = next;
        } finally {
            Files.deleteIfExists(temp);
        }
    }
}
