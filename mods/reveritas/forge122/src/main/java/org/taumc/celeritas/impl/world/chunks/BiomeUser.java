package org.taumc.celeritas.impl.world.chunks;

import net.minecraft.world.biome.BiomeProvider;

/** Implemented by cave generators, which ask the world for biomes. */
public interface BiomeUser {
    void celeritas$useBiomes(BiomeProvider biomes);

    BiomeProvider celeritas$biomes();
}
