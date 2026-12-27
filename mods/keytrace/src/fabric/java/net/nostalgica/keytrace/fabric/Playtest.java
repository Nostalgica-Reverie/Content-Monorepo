package net.nostalgica.keytrace.fabric;

import java.util.concurrent.CompletableFuture;
import java.util.function.BooleanSupplier;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.server.IntegratedServer;
import org.spongepowered.asm.mixin.MixinEnvironment;

public final class Playtest implements ClientModInitializer {
    private static final String TAG = System.getProperty("keytrace.playtest");
    private static final long SEED = 42;
    private static final int TITLE_SECONDS = 90;
    private static final int WORLD_SECONDS = 60;
    private static final int[] FLIGHT = {400, 900, 1500};
    private static final int FPS_SAMPLES = 8;

    private Minecraft mc;

    @Override
    public void onInitializeClient() {
        if (TAG == null) return;
        Thread thread = new Thread(this::run, "playtest");
        thread.setDaemon(true);
        thread.start();
    }

    private void run() {
        try {
            openTitle();
            checkMixins();
            openWorldList();
            createWorld();
            fly();
            measureFps();
            visit("the_nether", "0 80 0");
            visit("the_end", "60 90 0");
            visit("overworld", "0 120 0");
            for (ModContainer mod : FabricLoader.getInstance().getAllMods()) {
                log("mod " + mod.getMetadata().getId() + " " + mod.getMetadata().getVersion().getFriendlyString());
            }
            log("finished");
        } catch (Throwable e) {
            log("failed: " + e);
            e.printStackTrace();
        }
        if (mc != null) mc.stop();
    }

    private void openTitle() throws Exception {
        waitUntil("title screen", TITLE_SECONDS, () -> {
            mc = Minecraft.getInstance();
            return mc != null && mc.screen instanceof TitleScreen;
        });
        mc.options.pauseOnLostFocus = false;
        sleep(2);
        capture("title");
    }

    private static void checkMixins() {
        MixinEnvironment.getCurrentEnvironment().audit();
        log("mixins checked");
    }

    private void openWorldList() throws Exception {
        onClient(() -> mc.setScreen(new SelectWorldScreen(mc.screen)));
        sleep(2);
        capture("world-list");
    }

    private void createWorld() throws Exception {
        onClient(() -> Game.createWorld(mc, "playtest-" + System.currentTimeMillis(), SEED));
        waitUntil("world", WORLD_SECONDS, () -> mc.player != null && mc.level != null && mc.getSingleplayerServer() != null);
        sleep(6);
        log("world loaded");
    }

    private void fly() throws Exception {
        command("gamemode spectator @a");
        command("tp @a 0 120 0 0 25");
        sleep(5);
        capture("world");
        for (int distance : FLIGHT) {
            command("tp @a " + distance + " 120 " + distance + " 45 25");
            sleep(5);
        }
        capture("flown");
    }

    private void measureFps() throws Exception {
        int total = 0;
        int lowest = Integer.MAX_VALUE;
        for (int i = 0; i < FPS_SAMPLES; i++) {
            sleep(1);
            int fps = Integer.parseInt(mc.fpsString.split(" ")[0]);
            total += fps;
            lowest = Math.min(lowest, fps);
        }
        log("fps average=" + total / FPS_SAMPLES + " lowest=" + lowest);
    }

    private void visit(String dimension, String position) throws Exception {
        command("execute in minecraft:" + dimension + " run tp @a " + position);
        sleep(5);
        String actual = mc.level.dimension().location().getPath();
        if (!actual.equals(dimension)) throw new IllegalStateException("expected " + dimension + " but was in " + actual);
        capture(dimension);
    }

    private void command(String command) throws Exception {
        IntegratedServer server = mc.getSingleplayerServer();
        server.execute(() -> Game.runCommand(server, command));
        sleep(0.3);
    }

    private void capture(String name) throws Exception {
        onClient(() -> Game.saveScreenshot(mc, TAG + "-" + name + ".png"));
        log(name + " " + (mc.screen == null ? "no screen" : mc.screen.getClass().getName()));
    }

    private void onClient(Runnable action) throws Exception {
        CompletableFuture.runAsync(action, mc).get();
    }

    private static void waitUntil(String what, int seconds, BooleanSupplier ready) throws Exception {
        for (int i = 0; i < seconds * 2; i++) {
            if (ready.getAsBoolean()) return;
            sleep(0.5);
        }
        throw new IllegalStateException("no " + what + " after " + seconds + " seconds");
    }

    private static void sleep(double seconds) throws InterruptedException {
        Thread.sleep((long) (seconds * 1000));
    }

    private static void log(String message) {
        System.out.println("PLAYTEST " + message);
    }
}
