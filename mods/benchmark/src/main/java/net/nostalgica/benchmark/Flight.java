package net.nostalgica.benchmark;

import net.minecraft.client.Minecraft;
import net.minecraft.world.World;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

public final class Flight {
    private static final int TICKS = 900;
    private static final double BLOCKS_PER_TICK = 0.6;
    private static final int HEIGHT = 110;
    private static final int WARM_UP = Integer.getInteger("benchmark.warmup", 0);
    static final boolean RAIN = Boolean.getBoolean("benchmark.rain");

    private final Minecraft mc = Minecraft.getMinecraft();
    private final FrameTimes frames = new FrameTimes();
    private int ticksLeft = TICKS + WARM_UP;

    void start() {
        mc.world.setWorldTime(6000);
        if (RAIN) rain();
        if (WARM_UP == 0) frames.start();
        MinecraftForge.EVENT_BUS.register(this);
    }

    static void rain() {
        Minecraft mc = Minecraft.getMinecraft();
        World server = mc.getIntegratedServer().getWorld(0);
        server.getWorldInfo().setCleanWeatherTime(0);
        server.getWorldInfo().setRainTime(Integer.MAX_VALUE);
        server.getWorldInfo().setRaining(true);
        server.setRainStrength(1);
        mc.world.getWorldInfo().setRaining(true);
        mc.world.setRainStrength(1);
    }

    boolean isFlying() {
        return ticksLeft > 0;
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent event) {
        if (!isFlying() || event.phase != TickEvent.Phase.END) return;
        mc.player.capabilities.isFlying = true;
        mc.player.setPosition(mc.player.posX + BLOCKS_PER_TICK, HEIGHT, mc.player.posZ);
        mc.player.rotationYaw = -90;
        mc.player.rotationPitch = 20;
        if (--ticksLeft == TICKS) frames.start();
        if (ticksLeft > 0) return;
        frames.stop((RAIN ? "rainy " : "") + "flight to x=" + (int) mc.player.posX + " at render distance " + mc.gameSettings.renderDistanceChunks);
        long serverTicks = 0;
        for (long nanos : mc.getIntegratedServer().tickTimeArray) serverTicks += nanos;
        Benchmark.log("server tick " + serverTicks / mc.getIntegratedServer().tickTimeArray.length / 1000 + "us");
    }
}
