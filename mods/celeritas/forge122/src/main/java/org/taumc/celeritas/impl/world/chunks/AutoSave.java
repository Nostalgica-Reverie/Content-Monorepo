package org.taumc.celeritas.impl.world.chunks;

/** Marks the save that the server starts by itself every 45 seconds. Only used by the server thread. */
public final class AutoSave {
    /** Time per tick and dimension for saving chunks. */
    public static final long TICK_NANOS = 2_000_000;

    public static boolean running;

    private AutoSave() {
    }
}
