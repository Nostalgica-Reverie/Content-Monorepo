package net.nostalgica.benchmark;

import com.sun.management.ThreadMXBean;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.GameSettings;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.lwjgl.opengl.Display;

public final class FrameTimes {
    private static final long SLOW_FRAME_NANOS = 50_000_000;
    /** Turning VSync off can rebuild the window's images, which is not part of the scene. */
    private static final int SKIPPED_FRAMES = 20;

    private final Minecraft mc = Minecraft.getMinecraft();
    private final List<Long> frames = new ArrayList<>();
    private Collectors collectors;
    private Recorder recorder;
    private Stalls stalls;
    private long lastFrame;
    private long allocated;
    private int skipped;

    void start() {
        mc.gameSettings.enableVsync = false;
        Display.setVSyncEnabled(false);
        mc.gameSettings.limitFramerate = (int) GameSettings.Options.FRAMERATE_LIMIT.getValueMax();
        mc.gameSettings.showDebugInfo = !Boolean.getBoolean("benchmark.noF3");
        String video = System.getProperty("benchmark.video");
        if (video != null) recorder = new Recorder(video, mc.displayWidth, mc.displayHeight);
        if (Boolean.getBoolean("benchmark.stalls")) {
            stalls = new Stalls();
            stalls.start();
        }
        collectors = new Collectors();
        allocated = allocated();
        MinecraftForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void frame(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.END || skipped++ < SKIPPED_FRAMES) return;
        if (recorder != null) recorder.frame();
        if (stalls != null) stalls.frame();
        long now = System.nanoTime();
        if (lastFrame != 0) frames.add(now - lastFrame);
        lastFrame = now;
    }

    void stop(String scene) {
        MinecraftForge.EVENT_BUS.unregister(this);
        long bytes = allocated() - allocated;
        String collected = collectors.since();
        if (recorder != null) recorder.close();
        if (stalls != null) stalls.finish();
        write(scene);
        Collections.sort(frames);
        long total = frames.stream().mapToLong(Long::longValue).sum();
        long slow = frames.stream().filter(nanos -> nanos > SLOW_FRAME_NANOS).count();
        Benchmark.log(scene + ": " + frames.size() * 1_000_000_000L / total + " fps, frame time average " + total / frames.size() / 1000
            + "us, 99% " + percentile(0.99) + "us, 99.9% " + percentile(0.999) + "us, worst " + percentile(1) + "us, over 50ms " + slow);
        Benchmark.log(scene + ": median " + percentile(0.5) + "us, slowest 1% " + slowest() + "us, " + bytes / frames.size() + " bytes per frame");
        Benchmark.log(scene + " " + collected);
    }

    /** One line per frame, in nanoseconds. */
    private void write(String scene) {
        String folder = System.getProperty("benchmark.frames");
        if (folder == null) return;
        List<String> lines = new ArrayList<>();
        for (long nanos : frames) lines.add(Long.toString(nanos));
        try {
            Files.write(Paths.get(folder, scene.split(" to | at ")[0].replace(' ', '-') + ".txt"), lines);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static long allocated() {
        return ((ThreadMXBean) ManagementFactory.getThreadMXBean()).getThreadAllocatedBytes(Thread.currentThread().getId());
    }

    private long slowest() {
        List<Long> slowest = frames.subList(frames.size() - Math.max(1, frames.size() / 100), frames.size());
        return slowest.stream().mapToLong(Long::longValue).sum() / slowest.size() / 1000;
    }

    private long percentile(double fraction) {
        return frames.get((int) ((frames.size() - 1) * fraction)) / 1000;
    }
}
