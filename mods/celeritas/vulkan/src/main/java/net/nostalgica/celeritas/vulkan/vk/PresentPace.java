package net.nostalgica.celeritas.vulkan.vk;

/**
 * Decides which frames of an uncapped window are shown. Some drivers take over a millisecond to present to a window, and the queue
 * takes no other work meanwhile, so presents that slow only get a part of the time. Quick ones never leave a frame out.
 */
final class PresentPace {
    /** Time from one present to the next, in durations of a present. */
    private static final int SHARE = 3;
    private static final int UNKNOWN_REFRESH_RATE = 60;
    /** An estimate halves in about 350 presents. */
    private static final int DECAY_SHIFT = 9;

    private static long lastNanos;
    private static long slowNanos;
    private static long due = Long.MIN_VALUE;

    private PresentPace() {
    }

    static boolean due(long now) {
        return due == Long.MIN_VALUE || now - due >= 0;
    }

    /**
     * Takes the shorter of two presents in a row, so a single slow one changes nothing. Leaving frames out makes some of the next presents
     * quick, so the estimate only falls slowly. Otherwise those would bring all frames back.
     */
    static void presented(long start, long end, int refreshRate) {
        long nanos = end - start;
        slowNanos = Math.max(Math.min(nanos, lastNanos), slowNanos - (slowNanos >> DECAY_SHIFT));
        lastNanos = nanos;
        // Stays above the refresh rate, so the display still gets a new frame every time.
        long longest = 750_000_000L / (refreshRate > 0 ? refreshRate : UNKNOWN_REFRESH_RATE);
        due = start + Math.min(slowNanos * SHARE, longest);
    }

    static void reset() {
        lastNanos = 0;
        slowNanos = 0;
        due = Long.MIN_VALUE;
    }
}
