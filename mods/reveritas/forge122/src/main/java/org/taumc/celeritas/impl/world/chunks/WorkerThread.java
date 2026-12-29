package org.taumc.celeritas.impl.world.chunks;

import java.util.ArrayList;
import java.util.List;

/** Has its own arrays for the biome layers, which share one set in the game. */
public final class WorkerThread extends Thread {
    private final List<int[]> arrays = new ArrayList<>();
    private int used;

    WorkerThread(Runnable work, int number) {
        super(work, "Reveritas terrain " + number);
        setDaemon(true);
        setPriority(NORM_PRIORITY - 1);
    }

    public int[] array(int size) {
        if (used == arrays.size()) arrays.add(new int[Math.max(size, 256)]);
        int[] array = arrays.get(used);
        if (array.length < size) arrays.set(used, array = new int[size]);
        used++;
        return array;
    }

    public void releaseArrays() {
        used = 0;
    }
}
