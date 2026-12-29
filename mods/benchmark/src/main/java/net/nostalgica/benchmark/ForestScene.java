package net.nostalgica.benchmark;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Deque;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.util.ScreenShotHelper;

/** A dense forest from above and from inside, once with every leaf culling mode. */
final class ForestScene {
    static final String WORLD = "3;minecraft:bedrock,3*minecraft:dirt,minecraft:grass;29;decoration";
    static final int SETTLE_TICKS = 160;
    static final int TICKS = 120;
    private static final String[] MODES = {"OFF", "HOLLOW", "SOLID", "SOLID_AGGRESSIVE"};

    private final Minecraft mc = Minecraft.getMinecraft();
    private final Deque<Runnable> places = new ArrayDeque<>();
    private FrameTimes frames;
    private String name;

    ForestScene() {
        for (int round = 0; round < MODES.length; round++) {
            String mode = MODES[round], suffix = round + "-" + mode;
            places.add(() -> open("above-" + suffix, mode, "/tp @p 0.5 32 0.5 -45 30"));
            places.add(() -> open("inside-" + suffix, null, "/tp @p 0.5 7 0.5 -45 -20"));
        }
    }

    boolean hasNext() {
        return !places.isEmpty();
    }

    void open() {
        places.remove().run();
    }

    private void open(String name, String mode, String teleport) {
        this.name = name;
        mc.displayGuiScreen(null);
        mc.gameSettings.renderDistanceChunks = 12;
        mc.player.capabilities.isFlying = true;
        mc.player.sendPlayerAbilities();
        mc.player.sendChatMessage("/gamerule doDaylightCycle false");
        mc.player.sendChatMessage("/gamerule randomTickSpeed 0");
        mc.player.sendChatMessage("/gamerule doMobSpawning false");
        mc.player.sendChatMessage("/time set 6000");
        mc.player.sendChatMessage("/gamemode 3");
        mc.player.sendChatMessage(teleport);
        if (mode != null) setMode(mode);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private void setMode(String mode) {
        try {
            Object options = Class.forName("org.taumc.celeritas.CeleritasVintage").getMethod("options").invoke(null);
            Object quality = options.getClass().getField("quality").get(options);
            java.lang.reflect.Field field = quality.getClass().getField("leafCulling");
            field.set(quality, Enum.valueOf((Class) field.getType(), mode));
            mc.renderGlobal.loadRenderers();
        } catch (ReflectiveOperationException e) {
            Benchmark.log("no leaf culling: " + e);
        }
    }

    void start() {
        frames = new FrameTimes();
        frames.start();
    }

    void finish() {
        frames.stop("forest " + name);
        geometry(line -> Benchmark.log("forest " + name + ": " + line));
        ScreenShotHelper.saveScreenshot(mc.gameDir, "forest-" + name + "-" + System.getProperty("keytrace.playtest") + ".png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
    }

    private void geometry(Consumer<String> log) {
        try {
            Object renderer = mc.renderGlobal.getClass().getMethod("celeritas$getWorldRenderer").invoke(mc.renderGlobal);
            Collection<?> lines = (Collection<?>) renderer.getClass().getMethod("getDebugStrings").invoke(renderer);
            for (Object line : lines) {
                if (line.toString().contains("eometry") || line.toString().contains("uffer")) log.accept(line.toString());
            }
        } catch (ReflectiveOperationException e) {
            log.accept(e.toString());
        }
    }
}
