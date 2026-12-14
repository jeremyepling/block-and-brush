package net.j40climb.mallet;

import java.io.IOException;
import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

/** Server-to-client only. Pins, poses and lens choices stay on the client. */
record CameraGrant(UUID worldId) implements CustomPacketPayload {
    static final Type<CameraGrant> TYPE = new Type<>(Identifier.fromNamespaceAndPath(ToolItem.MOD_ID, "camera_grant"));
    static final StreamCodec<RegistryFriendlyByteBuf, CameraGrant> CODEC = StreamCodec.of(
            (buf, packet) -> buf.writeUUID(packet.worldId), buf -> new CameraGrant(buf.readUUID()));

    @Override public Type<CameraGrant> type() { return TYPE; }

    static void join(ServerPlayer player) {
        net.minecraft.server.level.ServerLevel level = player.level();
        var server = level.getServer();
        //? if >=26.1 {
        boolean owner = server.isSingleplayerOwner(player.nameAndId());
        //?} else {
        /*boolean owner = server.isSingleplayerOwner(player.getGameProfile());
        *///?}
        try {
            var id = CameraWorld.grant(server.getWorldPath(LevelResource.ROOT), owner);
            if (id != null) BrushTransport.grant(player, new CameraGrant(id));
        } catch (IOException | IllegalArgumentException e) {
            com.mojang.logging.LogUtils.getLogger().warn("Could not grant camera access to joining player", e);
        }
    }

    void receive() {
        net.j40climb.mallet.client.camera.CameraAccess.receive(worldId);
    }
}
