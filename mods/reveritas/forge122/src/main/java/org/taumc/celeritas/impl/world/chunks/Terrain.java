package org.taumc.celeritas.impl.world.chunks;

import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.ChunkPrimer;

/** The part of a chunk that depends on nothing but the seed. */
public final class Terrain {
    public final ChunkPrimer blocks;
    public final Biome[] biomes;
    /** Whether the surface, caves and ravines are done too. */
    public final boolean finished;
    /** See {@link PlainRandom#state()}. */
    public final long randomState;

    /** Finished terrain of a dimension that asks for its biomes later. */
    public Terrain(ChunkPrimer blocks, long randomState) {
        this.blocks = blocks;
        this.biomes = null;
        this.finished = true;
        this.randomState = randomState;
    }

    public Terrain(ChunkPrimer blocks, Biome[] biomes, boolean finished) {
        this.randomState = 0;
        this.blocks = blocks;
        this.biomes = biomes;
        this.finished = finished;
    }
}
