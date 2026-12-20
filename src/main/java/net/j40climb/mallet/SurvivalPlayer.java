package net.j40climb.mallet;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

import java.util.UUID;

/** The vanilla mock hard-codes Creative even after setGameMode(SURVIVAL). */
record SurvivalPlayer(ServerPlayer player, EmbeddedChannel channel) implements AutoCloseable {
    static SurvivalPlayer join(GameTestHelper helper, String name, BlockPos stand) {
        var level = helper.getLevel();
        var profile = new GameProfile(UUID.randomUUID(), name);
        var cookie = CommonListenerCookie.createInitial(profile, false);
        var player = new ServerPlayer(level.getServer(), level, profile, cookie.clientInformation());
        var connection = new Connection(PacketFlow.SERVERBOUND);
        var fixture = new SurvivalPlayer(player, new EmbeddedChannel(connection));
        try {
            //? if neoforge && <=1.21.1 {
            /*if (Boolean.getBoolean("builders_workshop.storageTests")) {
                // Providers including Curios sync their data during login, before the player joins.
                net.neoforged.neoforge.network.registration.NetworkRegistry.configureMockConnection(connection);
            }
            *///?}
            level.getServer().getPlayerList().placeNewPlayer(connection, player, cookie);
            player.setGameMode(GameType.SURVIVAL);
            helper.assertTrue(!player.isCreative() && !player.isSpectator(), "Expected a Survival player");
            player.getInventory().clearContent();
            helper.setBlock(stand.below(), Blocks.STONE);
            //? if >=26.1 {
            player.snapTo(helper.absolutePos(stand), 180, 0);
            //?} else {
            /*player.moveTo(helper.absolutePos(stand), 180, 0);
            *///?}
            return fixture;
        } catch (RuntimeException | Error failure) {
            fixture.close();
            throw failure;
        }
    }

    @Override public void close() {
        player.level().getServer().getPlayerList().remove(player);
        channel.finishAndReleaseAll();
    }
}
