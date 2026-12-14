package net.j40climb.mallet.client.camera;

import java.lang.ref.WeakReference;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;

/** Respawning and changing dimensions retain the connection. Disconnecting invalidates the grant. */
public record CameraAccess(UUID worldId) {
    private static WeakReference<ClientPacketListener> connection = new WeakReference<>(null);
    private static CameraAccess grant;

    public static void receive(UUID id) {
        connection = new WeakReference<>(Minecraft.getInstance().getConnection());
        grant = new CameraAccess(id);
    }

    public static CameraAccess current() {
        var active = Minecraft.getInstance().getConnection();
        return active != null && active == connection.get() ? grant : null;
    }
}
