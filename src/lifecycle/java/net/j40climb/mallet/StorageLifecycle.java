package net.j40climb.mallet;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.UUID;
import net.j40climb.mallet.storage.LifecycleCredit;
import net.j40climb.mallet.storage.PlayerMaterials;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundClientCommandPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;
//? if >=26.1 {
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.network.config.PrepareSpawnTask;
import net.minecraft.server.players.NameAndId;
import net.minecraft.world.level.gamerules.GameRules;
//?} else {
/*import net.minecraft.world.level.GameRules;
*///?}

/** Three dedicated processes. Only the connection peer is embedded, never the server or its saves. */
final class StorageLifecycle {
    private static final BlockPos WALL = new BlockPos(100008, 160, 100008);
    private static final BlockPos FEET = WALL.offset(2, 1, 4);
    private static final BlockPos HUB = WALL.east(1024);
    private static final BlockPos AWAY = WALL.west(1024);
    private static final UUID OWNER = UUID.fromString("80cd041d-ec17-4373-a45d-5513caabb110");
    private static final UUID GUEST = UUID.fromString("12944829-cc2d-47ef-b1f5-c04449603b38");
    private static StorageLifecycle run;

    private final MinecraftServer server;
    private final ServerLevel level;
    private final Path directory;
    private final String phase;
    private final boolean providers = LifecycleProviders.enabled();
    private ServerPlayer player;
    private int ticks;
    private long quote;
    private int drainedTicks;
    private int deathTick;
    private enum Step { LOGIN, READY, LEAVE, DEPARTED, REJOIN, RELOAD, AWAY, RETURN, POWER, GUEST, CLAIMED, DEATH, DROPS, DRAIN, DONE }
    private Step step = Step.LOGIN;
    //? if >=26.1 {
    private PrepareSpawnTask login;
    //?}

    static void tick(MinecraftServer server) {
        try {
            if (run == null) run = new StorageLifecycle(server);
            if (run.step != Step.DONE) run.advance();
        } catch (Exception | AssertionError | LinkageError error) {
            if (run != null) run.step = Step.DONE;
            error.printStackTrace();
            server.halt(false);
        }
    }

    private StorageLifecycle(MinecraftServer server) throws IOException {
        this.server = server;
        level = server.overworld();
        directory = Path.of(System.getProperty("block_and_brush.lifecycle")).toRealPath();
        require(directory.equals(Path.of("").toRealPath())
                && directory.getParent().getFileName().toString().matches("[0-9a-f]{32}")
                && directory.getParent().getParent().getFileName().toString().equals("lifecycle")
                && directory.resolve("workshop-lifecycle").equals(server.getWorldPath(LevelResource.ROOT).toRealPath())
                && server.isDedicatedServer() && server.getPlayerCount() == 0, "Not a private lifecycle run");
        phase = Files.readString(directory.resolve("phase.txt")).trim();
        require(Set.of("seed","reopen","verify").contains(phase), "Unknown phase");
        //? if <26.1 {
        /*level.getGameRules().getRule(GameRules.RULE_SPAWN_CHUNK_RADIUS).set(0, server);
        *///?}
        keepInventory(true);
        com.mojang.logging.LogUtils.getLogger().info("Block & Brush lifecycle {} providers={}", phase, providers);
    }

    private void keepInventory(boolean keep) {
        //? if >=26.1 {
        level.getGameRules().set(GameRules.KEEP_INVENTORY, keep, server);
        //?} else {
        /*level.getGameRules().getRule(GameRules.RULE_KEEPINVENTORY).set(keep, server);
        *///?}
    }

    private void advance() throws IOException {
        require(++ticks < 1800, "Timed out during " + phase + " " + step);
        switch (step) {
            case LOGIN -> {
                player = join(OWNER, !phase.equals("seed"));
                if (player == null) return;
                if (phase.equals("seed")) {
                    platform(FEET);
                    travel(level, FEET);
                    LifecycleEdits.seed(player, WALL);
                    LifecycleCredit.abort(player);
                    if (providers) {
                        platform(HUB.south(2));
                        travel(level, HUB.south(2));
                        LifecycleProviders.seed(player, HUB);
                    }
                    step = Step.READY;
                } else if (phase.equals("reopen")) {
                    require(player.blockPosition().equals(FEET), "Wrong saved position");
                    LifecycleEdits.reject(player, WALL, Long.parseLong(Files.readString(directory.resolve("quote.txt"))));
                    LifecycleCredit.check(player, 4, 0);
                    if (providers) LifecycleProviders.unloaded(player, HUB);
                    platform(AWAY);
                    travel(level, AWAY);
                    step = Step.RELOAD;
                } else {
                    LifecycleCredit.check(player, 4, 0);
                    LifecycleEdits.verify(player, WALL);
                    LifecycleCredit.collect(player);
                    if (providers) travel(level, HUB.south(2));
                    step = Step.POWER;
                }
            }
            case READY -> {
                if (providers) {
                    if (!LifecycleProviders.ready(player, HUB)) return;
                    LifecycleProviders.pair(player, HUB);
                    travel(level, FEET);
                }
                step = Step.LEAVE;
            }
            case LEAVE -> {
                if (providers) {
                    if (level.hasChunkAt(HUB)) return;
                    LifecycleProviders.departed(player, HUB);
                }
                step = Step.DEPARTED;
            }
            case DEPARTED -> {
                require(!level.hasChunkAt(HUB), "Preview reloaded remote chunk");
                require(player.blockPosition().equals(FEET) && level.hasChunkAt(WALL),
                        "Before disconnect: " + player.blockPosition() + " loaded=" + level.hasChunkAt(WALL));
                quote = LifecycleEdits.pending(player, WALL);
                logout(player);
                LifecycleCredit.refused(player);
                step = Step.REJOIN;
            }
            case REJOIN -> {
                var previous = player;
                var replacement = join(OWNER, true);
                if (replacement == null) return;
                player = replacement;
                require(player != previous && player.blockPosition().equals(FEET), "No persisted player");
                LifecycleEdits.reject(player, WALL, quote);
                LifecycleCredit.check(player, 4, 0);
                interruptPending();
                if (providers) LifecycleProviders.unloaded(player, HUB);
                long id = LifecycleEdits.pending(player, WALL);
                Files.writeString(directory.resolve("quote.txt"), Long.toString(id));
                logout(player);
                step = Step.DRAIN;
            }
            case RELOAD -> {
                require(!level.hasChunkAt(HUB), "Restart loaded remote storage");
                if (level.hasChunkAt(WALL)) return;
                LifecycleEdits.unloaded(player, WALL);
                step = Step.AWAY;
            }
            case AWAY -> {
                require(!level.hasChunkAt(WALL), "Undo queued a chunk load");
                travel(level, FEET);
                step = Step.RETURN;
            }
            case RETURN -> {
                LifecycleEdits.replay(player, WALL);
                if (providers) travel(level, HUB.south(2));
                step = Step.POWER;
            }
            case POWER -> {
                if (providers && !LifecycleProviders.ready(player, HUB)) return;
                if (providers) {
                    if (phase.equals("verify")) LifecycleProviders.verify(player, HUB);
                    else LifecycleProviders.spend(player, HUB);
                }
                step = Step.GUEST;
            }
            case GUEST -> {
                var guest = join(GUEST, phase.equals("verify"));
                if (guest == null) return;
                LifecycleCredit.check(guest, 0, 0);
                require(!PlayerMaterials.recover(guest), "Guest claimed saved credit");
                if (providers) {
                    move(guest, level, HUB.south(2));
                    LifecycleProviders.guest(guest, HUB);
                }
                logout(guest);
                if (phase.equals("verify")) {
                    LifecycleCredit.check(player, 0, 4);
                    logout(player);
                    step = Step.CLAIMED;
                } else {
                    travel(level, FEET);
                    LifecycleEdits.verify(player, WALL);
                    LifecycleCredit.check(player, 4, 0);
                    require(server.saveEverything(false, true, true), "Checkpoint failed");
                    LifecycleCredit.interrupt(player, () -> {
                        try { finish(true); }
                        catch (IOException e) { throw new IllegalStateException(e); }
                    });
                }
            }
            case CLAIMED -> {
                player = join(OWNER, true);
                if (player == null) return;
                LifecycleCredit.check(player, 0, 4);
                LifecycleCredit.missingReceipt(player);
                travel(level, FEET);
                step = Step.DEATH;
            }
            case DEATH -> {
                if (!trackingDrops()) return;
                require(player.blockPosition().equals(FEET), "Unexpected death position");
                LifecycleCredit.check(player, 0, 4);
                keepInventory(false);
                for (var floor : BlockPos.betweenClosed(FEET.offset(-6, -1, -6), FEET.offset(6, -1, 6))) {
                    level.setBlockAndUpdate(floor, Blocks.OBSIDIAN.defaultBlockState());
                }
                require(diamonds() == 0, "Existing drops at death site");
                respawn(false);
                LifecycleCredit.check(player, 0, 0);
                // Respawn removes the only player's tickets. Re-establish tracking from
                // outside pickup range and give the entity manager a full tick to publish drops.
                travel(level, FEET.west(6));
                deathTick = ticks;
                step = Step.DROPS;
            }
            case DROPS -> {
                if (ticks < deathTick + 2 || !trackingDrops()) return;
                LifecycleCredit.check(player, 0, 0);
                int drops = diamonds();
                require(drops == 4, "Expected exactly four recovered blocks dropped on death, got " + drops);
                require(!PlayerMaterials.recover(player), "Claim resurrected after respawn");
                logout(player);
                step = Step.DRAIN;
            }
            case DRAIN -> {
                // Let the final teleports, logout tickets and lighting work settle before
                // 1.21.1 enters the synchronous chunk-unload loop in stopServer.
                require(server.getPlayerCount() == 0, "Unexpected player at shutdown");
                if (level.hasChunkAt(WALL) || level.hasChunkAt(HUB) || level.hasChunkAt(AWAY)) {
                    drainedTicks = 0;
                    return;
                }
                //? if <26.1 {
                /*for (ServerLevel dimension : server.getAllLevels()) {
                    int chunks = dimension.getChunkSource().getLoadedChunksCount();
                    if (chunks != 0) {
                        if (ticks % 200 == 0) com.mojang.logging.LogUtils.getLogger()
                                .info("Waiting for {} chunks in {}", chunks, dimension.dimension());
                        drainedTicks = 0;
                        return;
                    }
                }
                *///?}
                if (++drainedTicks >= 40) finish(false);
            }
            case DONE -> {}
        }
    }

    private boolean trackingDrops() {
        //? if >=26.1 {
        long chunk = net.minecraft.world.level.ChunkPos.pack(FEET);
        //?} else {
        /*long chunk = net.minecraft.world.level.ChunkPos.asLong(FEET);
        *///?}
        return level.areEntitiesLoaded(chunk) && level.isPositionEntityTicking(FEET);
    }

    private int diamonds() {
        var area = new net.minecraft.world.phys.AABB(FEET).inflate(6);
        return level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, area).stream()
                .map(entity -> entity.getItem()).filter(stack -> stack.is(Blocks.DIAMOND_BLOCK.asItem()))
                .mapToInt(stack -> stack.getCount()).sum();
    }

    private void interruptPending() {
        var id = LifecycleEdits.pending(player, WALL);
        var nether = server.getLevel(Level.NETHER);
        require(nether != null, "Missing Nether");
        travel(nether, new BlockPos(104, 100, 104));
        travel(level, FEET);
        LifecycleEdits.reject(player, WALL, id);

        id = LifecycleEdits.pending(player, WALL);
        respawn(true);
        travel(level, FEET);
        LifecycleEdits.reject(player, WALL, id);
        LifecycleCredit.check(player, 4, 0);
    }

    private void respawn(boolean unclaimed) {
        var old = player;
        //? if >=26.1 {
        player.kill(level);
        //?} else {
        /*player.kill();
        *///?}
        require(!old.isAlive(), "Death did not occur");
        if (unclaimed) LifecycleCredit.refused(old);
        var connection = old.connection;
        connection.handleClientCommand(new ServerboundClientCommandPacket(ServerboundClientCommandPacket.Action.PERFORM_RESPAWN));
        if (unclaimed) require(BrushService.outline(old).isEmpty(), "Old player kept a preview after respawn");
        player = connection.player;
        require(player != old && player.isAlive() && player.getUUID().equals(OWNER), "No live replacement");
    }

    private ServerPlayer join(UUID id, boolean saved) {
        var profile = new GameProfile(id, id.equals(OWNER) ? "StorageOwner" : "StorageGuest");
        //? if >=26.1 {
        if (login == null) {
            var key = new NameAndId(profile);
            require(server.getPlayerList().loadPlayerData(key).isPresent() == saved, "Player data " + id);
            login = new PrepareSpawnTask(server, key);
            login.start(packet -> {});
        }
        if (!login.tick()) return null;
        //?}
        var cookie = CommonListenerCookie.createInitial(profile, false);
        var connection = new Connection(PacketFlow.SERVERBOUND) {
            @Override public boolean isMemoryConnection() { return true; }
        };
        new EmbeddedChannel(connection);
        //? if neoforge {
        net.neoforged.neoforge.network.registration.NetworkRegistry.configureMockConnection(connection);
        //?}
        //? if >=26.1 {
        var result = login.spawnPlayer(connection, cookie);
        login = null;
        loaded(result);
        //?} else {
        /*var result = new ServerPlayer(server, level, profile, cookie.clientInformation());
        server.getPlayerList().placeNewPlayer(connection, result, cookie);
        // Legacy login returns before the saved player's current chunk is available.
        level.getChunkAt(result.blockPosition());
        *///?}
        require(server.getPlayerList().getPlayer(id) == result && !result.isCreative() && !result.isSpectator()
                && result.isAlive(), "Expected live Survival login");
        return result;
    }

    private void logout(ServerPlayer actor) {
        actor.connection.onDisconnect(new DisconnectionDetails(Component.literal("Lifecycle test disconnect")));
        require(server.getPlayerList().getPlayer(actor.getUUID()) == null && actor.isRemoved(), "Still logged in");
    }

    private static void loaded(ServerPlayer actor) {
        actor.hasChangedDimension();
        //? if >=26.1 {
        actor.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
        //?}
    }

    private void platform(BlockPos feet) {
        level.setBlockAndUpdate(feet.below(), Blocks.OBSIDIAN.defaultBlockState());
    }

    private void travel(ServerLevel destination, BlockPos feet) {
        move(player, destination, feet);
    }

    private static void move(ServerPlayer actor, ServerLevel destination, BlockPos feet) {
        //? if >=26.1 {
        actor.teleportTo(destination, feet.getX() + .5, feet.getY(), feet.getZ() + .5, Set.of(), 180, 0, true);
        //?} else {
        /*actor.teleportTo(destination, feet.getX() + .5, feet.getY(), feet.getZ() + .5, Set.of(), 180, 0);
        *///?}
        // The embedded peer does not send movement packets. Move its actual server-side chunk tickets.
        destination.getChunkSource().move(actor);
        destination.getChunkAt(feet);
        loaded(actor);
        require(actor.level() == destination && actor.blockPosition().equals(feet), "Failed teleport to " + feet);
    }

    private void finish(boolean crash) throws IOException {
        step = Step.DONE;
        if (crash) {
            require(phase.equals("reopen") && server.getPlayerCount() == 1 && player.getUUID().equals(OWNER),
                    "Not the selected interruption");
        }
        String receipt = "PASS " + phase + " " + directory.getParent().getFileName() + " " + directory.getFileName();
        Files.writeString(directory.resolve("result-" + phase + ".txt"), receipt);
        com.mojang.logging.LogUtils.getLogger().info(receipt);
        if (crash) {
            // Only this disposable child JVM, after both inventory drafts applied but before the world write.
            // A normal Minecraft shutdown would save those drafts and invalidate the crash test.
            Runtime.getRuntime().halt(0);
        }
        server.halt(false);
    }

    private static void require(boolean value, String reason) {
        if (!value) throw new AssertionError(reason);
    }
}
