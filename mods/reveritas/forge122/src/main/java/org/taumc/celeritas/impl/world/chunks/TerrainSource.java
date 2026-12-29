package org.taumc.celeritas.impl.world.chunks;

/** Implemented by generators whose terrain can be shaped on other threads. */
public interface TerrainSource {
    /** Null when other mods take part in shaping the terrain, which then stays on the server thread. */
    TerrainWorkers celeritas$workers();

    Terrain celeritas$shape(int x, int z);
}
