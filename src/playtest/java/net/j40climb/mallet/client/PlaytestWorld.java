package net.j40climb.mallet.client;

import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Block;
//? if >=26.1 {
import net.minecraft.world.level.gamerules.GameRules;
//?} else {
/*import net.minecraft.world.level.GameRules;
*///?}
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

/** Version-dependent setup for the disposable flat world. */
final class PlaytestWorld {
    static final Block RED_WOOL = block("red_wool");
    static final Block WHITE_WOOL = block("white_wool");
    static final Block BLUE_WOOL = block("blue_wool");
    static final Block WHITE_CONCRETE = block("white_concrete");
    static final Block YELLOW_CONCRETE = block("yellow_concrete");
    static final Block BLUE_CONCRETE = block("blue_concrete");

    private PlaytestWorld() {}

    private static Block block(String name) {
        return BuiltInRegistries.BLOCK.getOptional(Identifier.withDefaultNamespace(name)).orElseThrow();
    }

    static boolean loading(Minecraft mc) {
        //? if >=26.3 {
        /*return mc.gui.overlay() != null;
        *///?} else {
        return mc.getOverlay() != null;
        //?}
    }

    static void create(Minecraft mc, TitleScreen title) {
        create(mc, title, "studio");
    }

    static void create(Minecraft mc, TitleScreen title, String world) {
        var settings = new LevelSettings("Brush Studio", GameType.SURVIVAL,
                //? if >=26.1 {
                LevelSettings.DifficultySettings.DEFAULT, false, WorldDataConfiguration.DEFAULT);
                //?} else {
                /*false, net.minecraft.world.Difficulty.NORMAL, false, new GameRules(), WorldDataConfiguration.DEFAULT);
                *///?}
        mc.createWorldOpenFlows().createFreshLevel(world, settings, new WorldOptions(81, false, false),
                registries -> registries.lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.FLAT)
                        .value().createWorldDimensions(), title);
    }

    static void freezeTimeAndWeather(ServerPlayer player) {
        //? if >=26.1 {
        var level = player.level();
        level.getGameRules().set(GameRules.ADVANCE_TIME, false, level.getServer());
        level.getGameRules().set(GameRules.ADVANCE_WEATHER, false, level.getServer());
        //?} else {
        /*var level = player.serverLevel();
        level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, level.getServer());
        level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, level.getServer());
        *///?}
    }

    static ServerLevel level(ServerPlayer player) {
        //? if >=26.1 {
        return player.level();
        //?} else {
        /*return player.serverLevel();
        *///?}
    }

    static boolean loaded(ServerPlayer player) {
        //? if >=26.1 {
        return player.connection.hasClientLoaded();
        //?} else {
        /*return !player.isChangingDimension() && level(player).hasChunkAt(player.blockPosition());
        *///?}
    }

    static boolean teleport(ServerPlayer player, ServerLevel to, double x, double y, double z, float pitch) {
        //? if >=26.1 {
        return player.teleportTo(to, x, y, z, Set.of(), 0, pitch, true);
        //?} else {
        /*return player.teleportTo(to, x, y, z, Set.of(), 0, pitch);
        *///?}
    }
}
