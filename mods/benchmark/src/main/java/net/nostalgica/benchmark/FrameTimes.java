package net.nostalgica.benchmark;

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

    private final Minecraft mc = Minecraft.getMinecraft();
    private final List<Long> frames = new ArrayList<>();
    private Collectors collectors;
    private Recorder recorder;
    private long lastFrame;

    void start() {
        mc.gameSettings.enableVsync = false;
        Display.setVSyncEnabled(false);
        mc.gameSettings.limitFramerate = (int) GameSettings.Options.FRAMERATE_LIMIT.getValueMax();
        mc.gameSettings.showDebugInfo = true;
        String video = System.getProperty("benchmark.video");
        if (video != null) recorder = new Recorder(video, mc.displayWidth, mc.displayHeight);
        collectors = new Collectors();
        MinecraftForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void frame(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (recorder != null) recorder.frame();
        long now = System.nanoTime();
        if (lastFrame != 0) frames.add(now - lastFrame);
        lastFrame = now;
    }

    void stop(String scene) {
        MinecraftForge.EVENT_BUS.unregister(this);
        String collected = collectors.since();
        if (recorder != null) recorder.close();
        Collections.sort(frames);
        long total = frames.stream().mapToLong(Long::longValue).sum();
        long slow = frames.stream().filter(nanos -> nanos > SLOW_FRAME_NANOS).count();
        Benchmark.log(scene + ": " + frames.size() * 1_000_000_000L / total + " fps, frame time average " + total / frames.size() / 1000
            + "us, 99% " + percentile(0.99) + "us, 99.9% " + percentile(0.999) + "us, worst " + percentile(1) + "us, over 50ms " + slow);
        Benchmark.log(scene + " " + collected);
    }

    private long percentile(double fraction) {
        return frames.get((int) ((frames.size() - 1) * fraction)) / 1000;
    }
}
