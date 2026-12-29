package net.nostalgica.benchmark;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;

/** Makes the same chunks in the same order, within one tick, and logs a fingerprint of every block. */
public final class WorldPrint {
    /** Dimension, first chunk x, first chunk z. */
    private static final int[][] AREAS = {{0, 300, 0}, {0, -500, 700}, {0, 2000, -1500}, {0, -3000, -3000}, {-1, 100, 100}, {1, 80, 0}};
    private static final int SIZE = 20;

    private WorldPrint() {
    }

    static void run() {
        IntegratedServer server = Minecraft.getMinecraft().getIntegratedServer();
        try {
            server.addScheduledTask(() -> {
                for (int[] area : AREAS) print(server.getWorld(area[0]), area);
            }).get();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static void print(WorldServer world, int[] area) {
        Chunk[] chunks = new Chunk[SIZE * SIZE];
        // Springs flow with this one, which the game seeds with the time.
        world.rand.setSeed(area[1]);
        prepare(world, area);
        long start = System.nanoTime();
        for (int i = 0; i < chunks.length; i++) {
            chunks[i] = world.getChunkProvider().provideChunk(area[1] + i % SIZE, area[2] + i / SIZE);
        }
        long nanos = System.nanoTime() - start;
        String dump = System.getProperty("benchmark.dump");
        ByteArrayOutputStream ids = new ByteArrayOutputStream();
        long blocks = 0, heights = 0, tiles = 0;
        for (Chunk chunk : chunks) {
            for (int y = 0; y < 256; y++) {
                for (int column = 0; column < 256; column++) {
                    IBlockState state = chunk.getBlockState(column & 15, y, column >> 4);
                    int id = Block.BLOCK_STATE_IDS.get(state);
                    blocks = blocks * 31 + id;
                    if (dump != null) {
                        ids.write(id >> 8);
                        ids.write(id);
                    }
                }
            }
            for (ExtendedBlockStorage section : chunk.getBlockStorageArray()) {
                blocks = blocks * 31 + (section == null ? 0 : section.needsRandomTick() ? 2 : section.isEmpty() ? 3 : 1);
            }
            heights = heights * 31 + Arrays.hashCode(chunk.getHeightMap()) * 31L + Arrays.hashCode(chunk.getBiomeArray());
            Map<BlockPos, TileEntity> sorted = new TreeMap<>(chunk.getTileEntityMap());
            for (TileEntity tile : sorted.values()) tiles = tiles * 31 + tile.writeToNBT(new NBTTagCompound()).toString().hashCode();
        }
        if (dump != null) {
            try {
                Files.write(Paths.get(dump + "_" + area[0] + "_" + area[1] + ".bin"), ids.toByteArray());
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        int updates = world.getPendingBlockUpdates(chunks[0], false) == null ? 0 : world.getPendingBlockUpdates(chunks[0], false).size();
        Benchmark.log(String.format("print %d,%d,%d: blocks %x heights %x tiles %x updates %d in %dms, %.2fms per chunk",
            area[0], area[1], area[2], blocks, heights, tiles, updates, nanos / 1_000_000, nanos / 1e6 / chunks.length));
    }

    /** Lets Celeritas shape the terrain on its threads, as it does ahead of players. */
    private static void prepare(WorldServer world, int[] area) {
        Object generator = world.getChunkProvider().chunkGenerator;
        try {
            Object workers = generator.getClass().getMethod("celeritas$workers").invoke(generator);
            if (workers == null) return;
            Method want = workers.getClass().getMethod("want", int.class, int.class);
            for (int i = 0; i < SIZE * SIZE; i++) want.invoke(workers, area[1] + i % SIZE, area[2] + i / SIZE);
        } catch (NoSuchMethodException e) {
            // Another generator or an older build
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }
}
