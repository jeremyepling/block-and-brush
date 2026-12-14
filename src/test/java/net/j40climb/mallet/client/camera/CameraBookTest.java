package net.j40climb.mallet.client.camera;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import net.j40climb.mallet.client.camera.CameraBook.Pose;
import net.j40climb.mallet.client.camera.CameraBook.View;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CameraBookTest {
    @TempDir Path root;
    private final UUID world = UUID.randomUUID(), owner = UUID.randomUUID();
    private final Pose tripod = new Pose(2.5, 71, 3, 45, -10, 70);
    private final Pose balloon = new Pose(12, 92.5, 13, 0, 23, 44);

    private CameraBook open() throws IOException {
        return CameraBook.open(root, world, owner, "minecraft:overworld");
    }

    @Test
    void reopenMoveAndDeleteKeepOtherCamerasAndScopesSeparate() throws IOException {
        var book = open();
        var first = new View(1, tripod, true, false);
        var other = new View(2, balloon, false, true);
        book.save(first);
        book.save(other);
        var reopened = open();
        assertEquals(List.of(first, other), reopened.views());
        assertTrue(CameraBook.open(root, UUID.randomUUID(), owner, "minecraft:overworld").views().isEmpty());
        assertTrue(CameraBook.open(root, world, UUID.randomUUID(), "minecraft:overworld").views().isEmpty());
        var away = CameraBook.open(root, world, owner, "mod:world/cave");
        assertTrue(away.views().isEmpty());
        away.save(first);
        var moved = new View(1, balloon, false, true);
        reopened.save(moved);
        assertEquals(List.of(moved, other), open().views());
        reopened.delete(1);
        reopened.delete(1);
        assertEquals(List.of(other), open().views());
        assertEquals(List.of(first), CameraBook.open(root, world, owner, "mod:world/cave").views());
    }

    @Test
    void stableWheelNumbersReuseOnlyDeletedSlots() throws IOException {
        var book = open();
        for (int i = 1; i <= 6; i++) {
            assertEquals(i, book.firstFree());
            book.save(new View(i, tripod, true, false));
        }
        assertEquals(0, book.firstFree());
        assertThrows(IllegalArgumentException.class, () -> book.save(new View(7, tripod, true, false)));
        book.delete(4);
        assertEquals(4, open().firstFree());
        assertEquals(6, open().views().getLast().id());
    }

    @Test
    void failedWriteDoesNotPublishOrConsumeRetry() throws IOException {
        var book = open();
        Path path = root.resolve(world.toString());
        Files.writeString(path, "occupied");
        var view = new View(1, tripod, true, false);
        assertThrows(IOException.class, () -> book.save(view));
        assertTrue(book.views().isEmpty());
        Files.delete(path);
        book.save(view);
        assertEquals(List.of(view), open().views());
        try (var files = Files.walk(root)) {
            var file = files.filter(Files::isRegularFile).findFirst().orElseThrow();
            Files.writeString(file, "[null]");
            assertThrows(IOException.class, this::open);
            assertEquals("[null]", Files.readString(file));
        }
    }

    @Test
    void posesRejectInvalidCoordinatesAndBoundZoomAndLook() {
        assertThrows(IllegalArgumentException.class, () -> new Pose(Double.NaN, 0, 0, 0, 0, 70));
        var pose = new Pose(0, 0, 0, 0, -100, 999);
        assertEquals(-90f, pose.pitch());
        assertEquals(110f, pose.fov());
    }
}
