package org.taumc.celeritas.impl.world.chunks;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.WorldType;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.BiomeProvider;
import net.minecraft.world.chunk.ChunkPrimer;
import net.minecraft.world.gen.ChunkGeneratorOverworld;
import net.minecraft.world.gen.layer.GenLayer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.terraingen.ChunkGeneratorEvent;
import net.minecraftforge.event.terraingen.WorldTypeEvent;
import net.minecraftforge.fml.common.eventhandler.Event;
import net.minecraftforge.fml.common.eventhandler.EventBus;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Queue;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/** Shapes the terrain of chunks that players will need soon. Everything but the shaping happens on the server thread. */
public final class TerrainWorkers {
    /** How many of the nearest missing chunks are prepared. */
    public static final int AHEAD = 96;
    private static final Logger LOGGER = LogManager.getLogger("Reveritas");
    private static final boolean ENABLED = !"false".equals(System.getProperty("celeritas.threadedTerrain"));
    private static final int THREADS = Math.max(1, Math.min(4, Runtime.getRuntime().availableProcessors() / 4));
    private static final int FORGET_TICKS = 100;
    private static final AtomicInteger NUMBER = new AtomicInteger();
    private static final ExecutorService POOL = Executors.newFixedThreadPool(THREADS, work -> new WorkerThread(work, NUMBER.incrementAndGet()));
    private static final Map<Biome, Boolean> PLAIN_SURFACES = new IdentityHashMap<>();

    /** One generator per thread, because generators work in their own fields. */
    private final Queue<TerrainSource> copies = new ConcurrentLinkedQueue<>();
    private final Long2ObjectOpenHashMap<Job> jobs = new Long2ObjectOpenHashMap<>();
    private int tick;

    private TerrainWorkers() {
    }

    public static TerrainWorkers create(World world, ChunkGeneratorOverworld generator, boolean structures, String options) {
        if (!ENABLED || !isVanilla(world, generator)) return null;
        return create(world, () -> {
            OverworldSource copy = (OverworldSource) new ChunkGeneratorOverworld(world, world.getSeed(), structures, options);
            copy.celeritas$useBiomes(new BiomeProvider(world.getWorldInfo()));
            return copy;
        });
    }

    public static TerrainWorkers create(World world, Supplier<TerrainSource> copy) {
        if (!ENABLED) return null;
        TerrainWorkers workers = new TerrainWorkers();
        for (int i = 0; i < THREADS; i++) workers.copies.add(copy.get());
        LOGGER.info("Shaping the terrain of dimension {} on {} threads", world.provider.getDimension(), THREADS);
        return workers;
    }

    private static boolean isVanilla(World world, ChunkGeneratorOverworld generator) {
        WorldType type = world.getWorldInfo().getTerrainType();
        return generator.getClass() == ChunkGeneratorOverworld.class
            && ((OverworldSource) generator).celeritas$isVanilla()
            && world.provider.getClass() == WorldProviderSurface.class
            && world.getBiomeProvider().getClass() == BiomeProvider.class
            && (type == WorldType.DEFAULT || type == WorldType.LARGE_BIOMES || type == WorldType.AMPLIFIED || type == WorldType.CUSTOMIZED)
            && !hasListeners(MinecraftForge.EVENT_BUS, new ChunkGeneratorEvent.ReplaceBiomeBlocks(generator, 0, 0, new ChunkPrimer(), world))
            && !hasListeners(MinecraftForge.TERRAIN_GEN_BUS, new WorldTypeEvent.InitBiomeGens(type, 0, new GenLayer[0]));
    }

    public static boolean hasListeners(EventBus bus, Event event) {
        int id = ReflectionHelper.<Integer, EventBus>getPrivateValue(EventBus.class, bus, "busID");
        return event.getListenerList().getListeners(id).length > 0;
    }

    /** Some biomes change their own blocks while they make the surface, so only the server thread may do that. */
    public static boolean arePlain(Biome[] biomes) {
        Biome last = null;
        for (Biome biome : biomes) {
            if (biome == last) continue;
            last = biome;
            synchronized (PLAIN_SURFACES) {
                if (!PLAIN_SURFACES.computeIfAbsent(biome, TerrainWorkers::isPlain)) return false;
            }
        }
        return true;
    }

    private static boolean isPlain(Biome biome) {
        Class<?>[] surface = {World.class, Random.class, ChunkPrimer.class, int.class, int.class, double.class};
        for (Class<?> type = biome.getClass(); type != Biome.class; type = type.getSuperclass()) {
            if (!type.getName().startsWith("net.minecraft.")) return false;
            for (Method method : type.getDeclaredMethods()) {
                if (Arrays.equals(method.getParameterTypes(), surface)) return false;
            }
        }
        return true;
    }

    /** Called every tick before the first {@link #want}. */
    public void nextTick() {
        tick++;
        if (tick % FORGET_TICKS == 0) jobs.values().removeIf(job -> tick - job.wanted > FORGET_TICKS);
    }

    public void want(int x, int z) {
        long pos = ChunkPos.asLong(x, z);
        Job job = jobs.get(pos);
        if (job == null) {
            jobs.put(pos, job = new Job(x, z));
            POOL.execute(job);
        }
        job.wanted = tick;
    }

    /** Null when nobody has started on the chunk, which is then faster to make here. */
    public Terrain take(int x, int z) {
        Job job = jobs.remove(ChunkPos.asLong(x, z));
        return job == null || job.claim() ? null : job.await();
    }

    private final class Job implements Runnable {
        private final int x;
        private final int z;
        private final AtomicBoolean claimed = new AtomicBoolean();
        private final CompletableFuture<Terrain> terrain = new CompletableFuture<>();
        private int wanted;

        private Job(int x, int z) {
            this.x = x;
            this.z = z;
        }

        /** True for the first thread that asks. */
        private boolean claim() {
            return claimed.compareAndSet(false, true);
        }

        @Override
        public void run() {
            if (!claim()) return;
            TerrainSource copy = copies.remove();
            try {
                terrain.complete(copy.celeritas$shape(x, z));
            } catch (Throwable thrown) {
                LOGGER.error("Could not shape the terrain of chunk {}, {}", x, z, thrown);
                terrain.complete(null);
            } finally {
                copies.add(copy);
            }
        }

        private Terrain await() {
            return terrain.join();
        }
    }
}
