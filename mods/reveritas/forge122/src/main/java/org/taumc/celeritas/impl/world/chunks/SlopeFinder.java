package org.taumc.celeritas.impl.world.chunks;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

/** Finds the way to the nearest edge for one flowing block, and asks only once about each position. */
public final class SlopeFinder {
    public static final int CLOSED = 1;
    public static final int OPEN = 2;
    public static final int EDGE = 3;
    /** Water looks four blocks further than its neighbours. */
    private static final int REACH = 5;
    private static final int WIDTH = 2 * REACH + 1;
    private static final EnumFacing[] HORIZONTALS = {EnumFacing.NORTH, EnumFacing.EAST, EnumFacing.SOUTH, EnumFacing.WEST};
    private static final int NOTHING = 1000;

    private final byte[] kinds = new byte[WIDTH * WIDTH];
    private final BlockPos origin;
    private final int limit;
    private final Kinds world;

    public SlopeFinder(BlockPos origin, int limit, Kinds world) {
        this.origin = origin;
        this.limit = limit;
        this.world = world;
    }

    /** The same search, in the same order, as the game's own method. */
    public int distance(BlockPos from, int distance, EnumFacing back) {
        return distance(from.getX() - origin.getX(), from.getZ() - origin.getZ(), distance, back);
    }

    private int distance(int x, int z, int distance, EnumFacing back) {
        int shortest = NOTHING;
        for (EnumFacing facing : HORIZONTALS) {
            if (facing == back) continue;
            int nextX = x + facing.getXOffset(), nextZ = z + facing.getZOffset();
            int kind = kind(nextX, nextZ);
            if (kind == EDGE) return distance;
            if (kind == OPEN && distance < limit) shortest = Math.min(shortest, distance(nextX, nextZ, distance + 1, facing.getOpposite()));
        }
        return shortest;
    }

    private int kind(int x, int z) {
        int index = (x + REACH) * WIDTH + z + REACH;
        int kind = kinds[index];
        if (kind == 0) kinds[index] = (byte) (kind = world.kind(origin.add(x, 0, z)));
        return kind;
    }

    public interface Kinds {
        int kind(BlockPos pos);
    }
}
