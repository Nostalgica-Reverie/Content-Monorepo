package org.taumc.celeritas.impl.world.chunks;

import net.minecraft.world.biome.BiomeProvider;

/** Implemented by the overworld generator. */
public interface TerrainSource {
    /** Null when other mods take part in shaping the terrain, which then stays on the server thread. */
    TerrainWorkers celeritas$workers();

    /** Whether the generator only has parts of the game itself. */
    boolean celeritas$isVanilla();

    /** Makes this copy independent of the biomes that the server thread uses. */
    void celeritas$useBiomes(BiomeProvider biomes);

    Terrain celeritas$shape(int x, int z);
}
