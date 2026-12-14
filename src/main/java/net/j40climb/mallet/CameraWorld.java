package net.j40climb.mallet;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Properties;
import java.util.UUID;

/** A new connection must obtain its own grant. A LAN guest is a remote player too. */
final class CameraWorld {
    private static final String OPT_IN = "allow_architects_camera_multiplayer";

    private CameraWorld() {}

    static UUID grant(Path world, boolean owner) throws IOException {
        if (!owner) {
            var config = world.resolve("serverconfig/builders-workshop.properties");
            if (Files.notExists(config)) {
                Files.createDirectories(config.getParent());
                Files.writeString(config, OPT_IN + "=false\n", StandardOpenOption.CREATE_NEW);
                return null;
            }
            var options = new Properties();
            try (var reader = Files.newBufferedReader(config)) {
                options.load(reader);
            }
            if (!Boolean.parseBoolean(options.getProperty(OPT_IN))) return null;
        }

        var identity = world.resolve("data/builders_workshop/camera-world-id");
        if (Files.notExists(identity)) {
            Files.createDirectories(identity.getParent());
            Files.writeString(identity, UUID.randomUUID().toString(), StandardOpenOption.CREATE_NEW);
        }
        if (Files.size(identity) != 36) throw new IOException("Invalid camera world identity");
        return UUID.fromString(Files.readString(identity));
    }
}
