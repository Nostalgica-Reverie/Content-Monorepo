package net.nostalgica.keytrace.fabric;

import java.util.OptionalLong;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.DataPackConfig;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.levelgen.WorldGenSettings;

final class Game {
    private Game() {}

    static void createWorld(Minecraft mc, String name, long seed) {
        RegistryAccess.RegistryHolder registries = RegistryAccess.builtin();
        WorldGenSettings generator = WorldGenSettings.makeDefault(
            registries.registryOrThrow(Registry.DIMENSION_TYPE_REGISTRY),
            registries.registryOrThrow(Registry.BIOME_REGISTRY),
            registries.registryOrThrow(Registry.NOISE_GENERATOR_SETTINGS_REGISTRY)
        ).withSeed(false, OptionalLong.of(seed));
        LevelSettings settings = new LevelSettings(name, GameType.CREATIVE, false, Difficulty.NORMAL, true, new GameRules(), DataPackConfig.DEFAULT);
        mc.createLevel(name, settings, registries, generator);
    }

    static void runCommand(IntegratedServer server, String command) {
        server.getCommands().performCommand(server.createCommandSourceStack(), "/" + command);
    }

    static void saveScreenshot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name, mc.getWindow().getWidth(), mc.getWindow().getHeight(), mc.getMainRenderTarget(), message -> {});
    }
}
