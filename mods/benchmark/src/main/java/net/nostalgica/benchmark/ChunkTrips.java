package net.nostalgica.benchmark;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.server.management.PlayerChunkMapEntry;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.storage.ThreadedFileIOBase;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

/** Teleports between far places and measures how fast the server makes, saves and loads chunks. */
public final class ChunkTrips {
    private static final int[] PLACES = {5000, 10000, 5000, 10000};
    private static final String[] KINDS = {"new", "new", "saved", "saved"};
    private static final int HEIGHT = 200;
    private static final int REST_TICKS = 100;
    private static final int AUTO_SAVE_TICKS = 900;

    private final IntegratedServer server = Minecraft.getMinecraft().getIntegratedServer();
    private final WorldServer world = server.getWorld(0);
    private final List<Long> ticks = new ArrayList<>();
    private volatile boolean done;
    private int trip = -1;
    private int rest = REST_TICKS;
    private int autoSaveTicks;
    private long tripStart;
    private long tickStart;

    void start() {
        MinecraftForge.EVENT_BUS.register(this);
    }

    boolean isDone() {
        return done;
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            tickStart = System.nanoTime();
            return;
        }
        long now = System.nanoTime();
        EntityPlayerMP player = server.getPlayerList().getPlayers().get(0);
        if (autoSaveTicks > 0) {
            ticks.add(now - tickStart);
            if (--autoSaveTicks == 0) finishAutoSave();
            return;
        }
        if (rest > 0) {
            if (--rest == 0) nextTrip(player);
            return;
        }
        ticks.add(now - tickStart);
        if (!allSent(player)) return;
        report(now - tripStart);
        save();
        rest = REST_TICKS;
    }

    private void nextTrip(EntityPlayerMP player) {
        if (++trip == PLACES.length) {
            startAutoSave();
            return;
        }
        ticks.clear();
        player.capabilities.isFlying = true;
        player.sendPlayerAbilities();
        tripStart = System.nanoTime();
        player.connection.setPlayerLocation(PLACES[trip] + 0.5, HEIGHT, 0.5, -90, 20);
        world.getPlayerChunkMap().updateMovingPlayer(player);
    }

    /** Makes the save that comes every 45 seconds happen now, with every chunk changed. */
    private void startAutoSave() {
        for (Chunk chunk : world.getChunkProvider().getLoadedChunks()) chunk.markDirty();
        ReflectionHelper.setPrivateValue(MinecraftServer.class, server, AUTO_SAVE_TICKS - 1, "tickCounter", "field_71315_w");
        ticks.clear();
        autoSaveTicks = REST_TICKS * 2;
    }

    private void finishAutoSave() {
        long unsaved = world.getChunkProvider().getLoadedChunks().stream().filter(chunk -> chunk.needsSaving(false)).count();
        long worst = ticks.stream().mapToLong(Long::longValue).max().getAsLong();
        long slow = ticks.stream().filter(nanos -> nanos > 50_000_000).count();
        Benchmark.log("autosave: " + world.getChunkProvider().getLoadedChunks().size() + " chunks, worst server tick " + worst / 1_000_000 + "ms, over 50ms " + slow + ", still unsaved " + unsaved);
        MinecraftForge.EVENT_BUS.unregister(this);
        done = true;
    }

    private boolean allSent(EntityPlayerMP player) {
        // The outer ring waits for neighbours that nobody loads.
        int view = server.getPlayerList().getViewDistance() - 1;
        int chunkX = (int) player.posX >> 4, chunkZ = (int) player.posZ >> 4;
        for (int x = -view; x <= view; x++) {
            for (int z = -view; z <= view; z++) {
                PlayerChunkMapEntry entry = world.getPlayerChunkMap().getEntry(chunkX + x, chunkZ + z);
                if (entry == null || !entry.isSentToPlayers()) return false;
            }
        }
        return true;
    }

    private void report(long nanos) {
        int view = server.getPlayerList().getViewDistance() * 2 - 1;
        long[] sorted = ticks.stream().mapToLong(Long::longValue).sorted().toArray();
        Benchmark.log(KINDS[trip] + " chunks: " + view * view + " in " + nanos / 1_000_000 + "ms, " + view * view * 1_000_000_000L / nanos
            + " per second, server tick average " + Arrays.stream(sorted).sum() / sorted.length / 1_000_000 + "ms, worst " + sorted[sorted.length - 1] / 1_000_000 + "ms");
    }

    private void save() {
        try {
            long start = System.nanoTime();
            world.saveAllChunks(true, null);
            long queued = System.nanoTime();
            ThreadedFileIOBase.getThreadedIOInstance().waitForFinish();
            Benchmark.log("save: " + (queued - start) / 1_000_000 + "ms on the server thread, written after " + (System.nanoTime() - start) / 1_000_000 + "ms");
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
