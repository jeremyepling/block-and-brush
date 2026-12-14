package net.j40climb.mallet;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class CameraWorldTest {
    @TempDir Path world;

    @Test void lanGuestRequiresExplicitOptInEvenAfterTheHostHasOpenedTheWorld() throws IOException {
        var host = CameraWorld.grant(world, true);
        assertNotNull(host);
        assertNull(CameraWorld.grant(world, false));
        var config = world.resolve("serverconfig/builders-workshop.properties");
        assertEquals("allow_architects_camera_multiplayer=false", Files.readString(config).trim());
        Files.writeString(config, "allow_architects_camera_multiplayer=true");
        assertEquals(host, CameraWorld.grant(world, false));
        Files.writeString(config, "allow_architects_camera_multiplayer=yes");
        assertNull(CameraWorld.grant(world, false));
        assertEquals(host, CameraWorld.grant(world, true));
    }

    @Test void dedicatedWorldStartsClosedAndKeepsItsOwnIdentityAcrossLogins() throws IOException {
        assertNull(CameraWorld.grant(world, false));
        assertFalse(Files.exists(world.resolve("data/builders_workshop/camera-world-id")));
        Files.writeString(world.resolve("serverconfig/builders-workshop.properties"),
                "allow_architects_camera_multiplayer=true");
        var first = CameraWorld.grant(world, false);
        assertNotNull(first);
        assertEquals(first, CameraWorld.grant(world, false));
        assertNotEquals(first, CameraWorld.grant(world.resolve("other"), true));
    }

    @Test void invalidIdentityIsNeverSilentlyReplaced() throws IOException {
        CameraWorld.grant(world, true);
        var file = world.resolve("data/builders_workshop/camera-world-id");
        Files.writeString(file, "broken");
        assertThrows(IOException.class, () -> CameraWorld.grant(world, true));
        assertEquals("broken", Files.readString(file));
    }
}
