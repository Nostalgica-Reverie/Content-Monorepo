package org.taumc.celeritas.impl.world.chunks;

import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.ChunkPrimer;

/** The part of a chunk that depends on nothing but the seed. */
public final class Terrain {
    public final ChunkPrimer blocks;
    public final Biome[] biomes;
    /** Whether the surface, caves and ravines are done too. */
    public final boolean finished;

    public Terrain(ChunkPrimer blocks, Biome[] biomes, boolean finished) {
        this.blocks = blocks;
        this.biomes = biomes;
        this.finished = finished;
    }
}
