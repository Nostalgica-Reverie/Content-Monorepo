package net.nostalgica.celeritas.tweaks;

import java.util.concurrent.locks.LockSupport;
import org.lwjgl.opengl.Display;

/** Waits for the next frame without drifting. Display.sync oversleeps and then waits a full interval again. */
public final class FrameLimiter {
    private static final long SPIN_NANOS = 500_000L;
    private static long lastFrame = System.nanoTime();

    private FrameLimiter() {
    }

    /** Returns whether it had to wait. */
    public static boolean limit(int fps) {
        if (fps <= 0) return false;
        long interval = 1_000_000_000L / fps, due = lastFrame + interval, now = System.nanoTime();
        if (now - due > interval) due = now;
        boolean waited = false;
        for (long left = due - now; left > 0; left = due - System.nanoTime()) {
            waited = true;
            if (left > SPIN_NANOS) LockSupport.parkNanos(left - SPIN_NANOS);
        }
        lastFrame = due;
        return waited;
    }
}
