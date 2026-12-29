package org.taumc.celeritas.impl.world.chunks;

import net.minecraft.world.biome.BiomeProvider;

/** Implemented by the overworld generator. */
public interface OverworldSource extends TerrainSource {
    /** Whether the generator only has parts of the game itself. */
    boolean celeritas$isVanilla();

    /** Makes this copy independent of the biomes that the server thread uses. */
    void celeritas$useBiomes(BiomeProvider biomes);
}
