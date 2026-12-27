package net.nostalgica.benchmark;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.util.Random;
import java.util.concurrent.Callable;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;

import static net.nostalgica.benchmark.Benchmark.log;

/** Runs on its own thread, so that the server keeps ticking while light engines that work in the background catch up. */
final class LightBenchmarks extends Thread {
    private static final int FIRST_CHUNK = 300;
    private static final int GENERATED = 17;
    private static final int MARGIN = 5;
    private static final int WIDTH = 7 * 16;
    private static final int HEIGHT = 256;
    private static final int ORIGIN = (FIRST_CHUNK + MARGIN) * 16;
    private static final int LAMPS = 1000;
    private static final int ROOF = 48;
    private static final int ROOF_HEIGHT = 140;
    private static final int SETTLE_LIMIT_MS = 15_000;

    private final IntegratedServer server;
    private final WorldServer world;
    private final Random random = new Random(7);

    LightBenchmarks(IntegratedServer server) {
        super("Light benchmark");
        this.server = server;
        this.world = server.getWorld(0);
    }

    @Override
    public void run() {
        try {
            measure("generate " + GENERATED * GENERATED + " chunks", this::generate);
            for (int round = 0; round < 2; round++) {
                measure("place and remove " + LAMPS + " lamps", this::toggleLamps);
                measure("build a " + ROOF + "x" + ROOF + " roof", () -> setRoof(Blocks.STONE.getDefaultState()));
                measure("remove the roof", () -> setRoof(Blocks.AIR.getDefaultState()));
            }
        } catch (Exception e) {
            log("FAILED " + e);
            e.printStackTrace();
        }
    }

    private void measure(String name, Runnable work) throws Exception {
        long start = System.nanoTime();
        long busy = onServer(() -> {
            long begin = System.nanoTime();
            work.run();
            tickChunks();
            return System.nanoTime() - begin;
        });
        long settled = settle(start);
        log(name + " " + busy / 1000 + "us on the server thread, settled after " + settled / 1_000_000 + "ms, wrong " + onServer(this::countWrong));
    }

    private <T> T onServer(Callable<T> work) throws Exception {
        return server.callFromMainThread(work).get();
    }

    private long settle(long start) throws Exception {
        long last = onServer(this::sample);
        long changed = System.nanoTime();
        while (System.nanoTime() - changed < 1_000_000_000L && System.nanoTime() - start < SETTLE_LIMIT_MS * 1_000_000L) {
            Thread.sleep(10);
            long now = onServer(this::sample);
            if (now != last) {
                last = now;
                changed = System.nanoTime();
            }
        }
        return changed - start;
    }

    private long sample() {
        long hash = 0;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = 16; x < WIDTH - 16; x += 5) {
            for (int z = 16; z < WIDTH - 16; z += 5) {
                for (int y = 1; y < 160; y += 3) {
                    pos.setPos(ORIGIN + x, y, ORIGIN + z);
                    hash = hash * 31 + world.getLightFor(EnumSkyBlock.SKY, pos) * 16 + world.getLightFor(EnumSkyBlock.BLOCK, pos);
                }
            }
        }
        return hash;
    }

    private void generate() {
        for (int x = 0; x < GENERATED; x++) {
            for (int z = 0; z < GENERATED; z++) world.getChunkProvider().provideChunk(FIRST_CHUNK + x, FIRST_CHUNK + z);
        }
    }

    private void tickChunks() {
        for (int x = 1; x < GENERATED - 1; x++) {
            for (int z = 1; z < GENERATED - 1; z++) world.getChunk(FIRST_CHUNK + x, FIRST_CHUNK + z).onTick(false);
        }
        readLight(new BlockPos(ORIGIN + WIDTH / 2, 64, ORIGIN + WIDTH / 2));
    }

    /** Some light engines only do their work once a light value is needed. */
    private void readLight(BlockPos pos) {
        world.getLightFor(EnumSkyBlock.SKY, pos);
        world.getLightFor(EnumSkyBlock.BLOCK, pos);
    }

    private void toggleLamps() {
        for (int i = 0; i < LAMPS; i++) {
            BlockPos ground = world.getHeight(new BlockPos(ORIGIN + 24 + random.nextInt(WIDTH - 48), 0, ORIGIN + 24 + random.nextInt(WIDTH - 48)));
            BlockPos pos = ground.up(random.nextInt(4));
            IBlockState before = world.getBlockState(pos);
            world.setBlockState(pos, Blocks.GLOWSTONE.getDefaultState(), 2);
            readLight(pos);
            world.setBlockState(pos, before, 2);
            readLight(pos);
        }
    }

    private void setRoof(IBlockState state) {
        int corner = ORIGIN + (WIDTH - ROOF) / 2;
        for (int x = 0; x < ROOF; x++) {
            for (int z = 0; z < ROOF; z++) world.setBlockState(new BlockPos(corner + x, ROOF_HEIGHT, corner + z), state, 2);
        }
    }

    /** Works out the light from scratch and counts the stored values that differ, leaving out the outer chunks. */
    private String countWrong() {
        byte[] opacity = new byte[WIDTH * WIDTH * HEIGHT];
        byte[] sky = new byte[opacity.length];
        byte[] block = new byte[opacity.length];
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = 0; x < WIDTH; x++) {
            for (int z = 0; z < WIDTH; z++) {
                Chunk chunk = world.getChunk(ORIGIN + x >> 4, ORIGIN + z >> 4);
                boolean open = true;
                for (int y = HEIGHT - 1; y >= 0; y--) {
                    pos.setPos(ORIGIN + x, y, ORIGIN + z);
                    IBlockState state = chunk.getBlockState(pos);
                    int index = index(x, y, z);
                    opacity[index] = (byte) Math.min(15, state.getLightOpacity(world, pos));
                    open &= opacity[index] == 0;
                    sky[index] = (byte) (open ? 15 : 0);
                    block[index] = (byte) state.getLightValue(world, pos);
                }
            }
        }
        spread(sky, opacity);
        spread(block, opacity);
        int wrongSky = 0;
        int wrongBlock = 0;
        int unexplained = 0;
        for (int x = 16; x < WIDTH - 16; x++) {
            for (int z = 16; z < WIDTH - 16; z++) {
                for (int y = 0; y < HEIGHT; y++) {
                    pos.setPos(ORIGIN + x, y, ORIGIN + z);
                    int index = index(x, y, z);
                    if (world.getLightFor(EnumSkyBlock.SKY, pos) != sky[index]) wrongSky++;
                    int stored = world.getLightFor(EnumSkyBlock.BLOCK, pos);
                    if (stored != block[index]) {
                        wrongBlock++;
                        if (stored > block[index] && isSource(pos, stored)) unexplained++;
                    }
                }
            }
        }
        return wrongSky + " sky and " + wrongBlock + " block values, " + unexplained + " lights without a source";
    }

    private boolean isSource(BlockPos pos, int light) {
        for (EnumFacing side : EnumFacing.values()) {
            if (world.getLightFor(EnumSkyBlock.BLOCK, pos.offset(side)) > light) return false;
        }
        return true;
    }

    private static int index(int x, int y, int z) {
        return (y * WIDTH + z) * WIDTH + x;
    }

    private static void spread(byte[] light, byte[] opacity) {
        IntArrayList[] levels = new IntArrayList[16];
        for (int level = 0; level < levels.length; level++) levels[level] = new IntArrayList();
        for (int index = 0; index < light.length; index++) {
            if (light[index] > 1) levels[light[index]].add(index);
        }
        for (int level = 15; level > 1; level--) {
            IntArrayList queue = levels[level];
            for (int i = 0; i < queue.size(); i++) {
                int index = queue.getInt(i);
                if (light[index] != level) continue;
                int x = index % WIDTH;
                int z = index / WIDTH % WIDTH;
                int y = index / (WIDTH * WIDTH);
                if (x > 0) reach(index - 1, level, light, opacity, levels);
                if (x < WIDTH - 1) reach(index + 1, level, light, opacity, levels);
                if (z > 0) reach(index - WIDTH, level, light, opacity, levels);
                if (z < WIDTH - 1) reach(index + WIDTH, level, light, opacity, levels);
                if (y > 0) reach(index - WIDTH * WIDTH, level, light, opacity, levels);
                if (y < HEIGHT - 1) reach(index + WIDTH * WIDTH, level, light, opacity, levels);
            }
        }
    }

    private static void reach(int index, int level, byte[] light, byte[] opacity, IntArrayList[] levels) {
        int reached = level - Math.max(1, opacity[index]);
        if (reached > light[index]) {
            light[index] = (byte) reached;
            levels[reached].add(index);
        }
    }
}
