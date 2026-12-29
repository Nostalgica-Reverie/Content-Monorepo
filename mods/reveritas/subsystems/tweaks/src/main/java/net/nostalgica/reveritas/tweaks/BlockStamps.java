package net.nostalgica.reveritas.tweaks;

import net.minecraft.init.Blocks;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;

/** Tells whether any block in a few chunks changed since the last look. */
public final class BlockStamps {
    private static long counter;

    private BlockStamps() {
    }

    public static long next() {
        return ++counter;
    }

    /** The newest change in the given chunks, or -1 when one of them can't be asked. */
    public static long newest(World world, int minChunkX, int minChunkZ, int maxChunkX, int maxChunkZ) {
        long newest = 0;
        for (int x = minChunkX; x <= maxChunkX; x++) {
            for (int z = minChunkZ; z <= maxChunkZ; z++) {
                Chunk chunk = world.getChunk(x, z);
                if (chunk.isEmpty()) return -1;
                newest = Math.max(newest, ((StampedChunk) chunk).reveritas$stamp());
            }
        }
        return newest;
    }

    public static boolean onlyAir(World world, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        int fromY = Math.max(minY, 0), toY = Math.min(maxY, 255);
        for (int chunkX = minX >> 4; chunkX <= maxX >> 4; chunkX++) {
            for (int chunkZ = minZ >> 4; chunkZ <= maxZ >> 4; chunkZ++) {
                ExtendedBlockStorage[] sections = world.getChunk(chunkX, chunkZ).getBlockStorageArray();
                int x0 = Math.max(minX, chunkX << 4), x1 = Math.min(maxX, (chunkX << 4) + 15);
                int z0 = Math.max(minZ, chunkZ << 4), z1 = Math.min(maxZ, (chunkZ << 4) + 15);
                for (int y = fromY; y <= toY; y++) {
                    ExtendedBlockStorage section = sections[y >> 4];
                    if (section == Chunk.NULL_BLOCK_STORAGE || section.isEmpty()) {
                        y |= 15;
                        continue;
                    }
                    for (int z = z0; z <= z1; z++) {
                        for (int x = x0; x <= x1; x++) {
                            if (section.get(x & 15, y & 15, z & 15).getBlock() != Blocks.AIR) return false;
                        }
                    }
                }
            }
        }
        return true;
    }
}
