package org.taumc.celeritas.impl.world.chunks;

import java.util.Random;

/** Gives the same numbers as {@link Random}, for one thread. */
public final class PlainRandom extends Random {
    private static final long MULTIPLIER = 0x5DEECE66DL;
    private static final long MASK = (1L << 48) - 1;

    private long state;
    private double nextGaussian;
    private boolean hasGaussian;

    public PlainRandom() {
    }

    public PlainRandom(long seed) {
        super(seed);
    }

    /** Also called by the constructor of {@link Random}. */
    @Override
    public void setSeed(long seed) {
        state = (seed ^ MULTIPLIER) & MASK;
        hasGaussian = false;
    }

    /** Lets another generator continue with the same numbers. */
    public long state() {
        return state;
    }

    public void continueFrom(long state) {
        this.state = state;
        hasGaussian = false;
    }

    @Override
    protected int next(int bits) {
        state = state * MULTIPLIER + 0xBL & MASK;
        return (int) (state >>> 48 - bits);
    }

    @Override
    public double nextGaussian() {
        if (hasGaussian) {
            hasGaussian = false;
            return nextGaussian;
        }
        double first, second, square;
        do {
            first = 2 * nextDouble() - 1;
            second = 2 * nextDouble() - 1;
            square = first * first + second * second;
        } while (square >= 1 || square == 0);
        double factor = StrictMath.sqrt(-2 * StrictMath.log(square) / square);
        nextGaussian = second * factor;
        hasGaussian = true;
        return first * factor;
    }
}
