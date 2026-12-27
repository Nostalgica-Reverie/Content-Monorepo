package net.nostalgica.benchmark;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.Set;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.NextTickListEntry;
import net.minecraft.world.WorldServer;
import net.minecraft.world.gen.structure.StructureBoundingBox;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

import static net.nostalgica.benchmark.Benchmark.check;
import static net.nostalgica.benchmark.Benchmark.log;

final class BlockTickBenchmarks {
    private static final StructureBoundingBox EVERYTHING = new StructureBoundingBox(-4000, 0, -4000, 4000, 256, 4000);
    private static final int CHECKS = 4000;
    private static final int LOOKUPS = 600;
    private static final int SCHEDULED = 20_000;
    private static final int FAR_FUTURE = 100_000;

    private final WorldServer world;
    private final Set<NextTickListEntry> pending;
    private final Set<NextTickListEntry> hashed;
    private final Random random = new Random(7);

    BlockTickBenchmarks(WorldServer world) {
        this.world = world;
        this.pending = ReflectionHelper.getPrivateValue(WorldServer.class, world, "pendingTickListEntriesTreeSet", "field_73065_O");
        this.hashed = ReflectionHelper.getPrivateValue(WorldServer.class, world, "pendingTickListEntriesHashSet", "field_73064_N");
    }

    void run() {
        log("block ticks are kept in " + pending.getClass().getName());
        clear();
        compareWithFullScan();
        clear();
        for (int count : new int[] {500, 5000, 20_000}) timeLookups(count);
        for (int round = 0; round < 5; round++) timeScheduling();
        clear();
    }

    private void compareWithFullScan() {
        int compared = 0;
        for (int round = 0; round < CHECKS; round++) {
            for (int i = random.nextInt(8); i > 0; i--) schedule(90);
            StructureBoundingBox box = randomBox();
            List<NextTickListEntry> expected = scan(box);
            List<NextTickListEntry> found = world.getPendingBlockUpdates(box, random.nextInt(4) == 0);
            check(isSame(expected, found == null ? Collections.emptyList() : found), "block ticks differ in round " + round);
            compared += expected.size();
            if (random.nextInt(3) == 0 && !pending.isEmpty()) {
                NextTickListEntry first = pending.iterator().next();
                pending.remove(first);
                hashed.remove(first);
            }
            check(pending.size() == hashed.size(), "block tick sets are out of step");
        }
        log("block ticks match a full scan in " + CHECKS + " rounds, " + compared + " ticks compared");
    }

    private StructureBoundingBox randomBox() {
        int x = random.nextInt(200) - 100;
        int z = random.nextInt(200) - 100;
        return random.nextBoolean() ? chunkBox(x >> 4, z >> 4) : new StructureBoundingBox(x, 0, z, x + random.nextInt(50), 256, z + random.nextInt(50));
    }

    private static StructureBoundingBox chunkBox(int chunkX, int chunkZ) {
        int x = (chunkX << 4) - 2;
        int z = (chunkZ << 4) - 2;
        return new StructureBoundingBox(x, 0, z, x + 18, 256, z + 18);
    }

    private List<NextTickListEntry> scan(StructureBoundingBox box) {
        List<NextTickListEntry> found = new ArrayList<>();
        for (NextTickListEntry tick : pending) {
            BlockPos pos = tick.position;
            if (pos.getX() >= box.minX && pos.getX() < box.maxX && pos.getZ() >= box.minZ && pos.getZ() < box.maxZ) found.add(tick);
        }
        return found;
    }

    private static boolean isSame(List<NextTickListEntry> expected, List<NextTickListEntry> found) {
        if (expected.size() != found.size()) return false;
        for (int i = 0; i < expected.size(); i++) {
            if (expected.get(i) != found.get(i)) return false;
        }
        return true;
    }

    private void timeLookups(int count) {
        while (pending.size() < count) schedule(200);
        for (int round = 0; round < 3; round++) {
            long start = System.nanoTime();
            for (int i = 0; i < LOOKUPS; i++) world.getPendingBlockUpdates(chunkBox(i % 25 - 12, i / 25 - 12), false);
            log("find a chunk's block ticks, " + count + " pending " + (System.nanoTime() - start) / LOOKUPS + "ns");
        }
    }

    private void timeScheduling() {
        clear();
        long start = System.nanoTime();
        for (int i = 0; i < SCHEDULED; i++) schedule(200);
        log("schedule a block tick " + (System.nanoTime() - start) / SCHEDULED + "ns");
    }

    private void schedule(int range) {
        BlockPos pos = new BlockPos(random.nextInt(2 * range) - range, 5 + random.nextInt(50), random.nextInt(2 * range) - range);
        world.scheduleBlockUpdate(pos, Blocks.STONE, FAR_FUTURE + random.nextInt(50), random.nextInt(3) - 1);
    }

    private void clear() {
        world.getPendingBlockUpdates(EVERYTHING, true);
        check(pending.isEmpty() && hashed.isEmpty(), "block ticks were left behind");
    }
}
