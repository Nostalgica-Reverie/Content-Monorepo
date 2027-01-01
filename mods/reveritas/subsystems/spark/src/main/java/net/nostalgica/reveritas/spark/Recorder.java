package net.nostalgica.reveritas.spark;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodType;
import org.lwjgl.opengl.GL11;
import org.taumc.celeritas.core.VulkanLaunch;

public final class Recorder {
    private static final int MAX_MISSES = 3;
    private static final int PAUSE_TICKS = 40;
    private static final long TICK = 50_000_000;
    private static final long SPREAD = 30_902_113;

    private static final boolean ENABLED = VulkanLaunch.isActive() && !"false".equals(System.getProperty("reveritas.spark"));
    private static final MethodHandle KEY = find("traceKey", long.class);
    private static final MethodHandle START = find("traceStart", void.class, long.class, boolean.class);
    private static final MethodHandle PAUSE = find("tracePause", void.class, boolean.class);
    private static final MethodHandle LIVE = find("traceLive", void.class, Runnable.class);
    private static final MethodHandle STOP = find("traceStop", long.class);
    private static final MethodHandle LIST = find("traceList", int.class);
    private static final MethodHandle PENDING = find("tracePending", long.class);
    private static final MethodHandle TRACED = find("isTraced", boolean.class, long.class);
    private static final MethodHandle HASH = find("traceHash", long.class, long.class);

    private static boolean running;
    private static long nextPhase;

    private Recorder() {
    }

    private static MethodHandle find(String name, Class<?> result, Class<?>... parameters) {
        return ENABLED ? VulkanLaunch.find(name, MethodType.methodType(result, parameters)) : null;
    }

    public static boolean isEnabled() {
        return ENABLED;
    }

    public static boolean isRunning() {
        return running;
    }

    public static long key() {
        try {
            return (long) KEY.invokeExact();
        } catch (Throwable e) {
            throw new IllegalStateException(e);
        }
    }

    public static void pause(boolean paused) {
        if (!running) return;
        try {
            PAUSE.invokeExact(paused);
        } catch (Throwable e) {
            throw new IllegalStateException(e);
        }
    }

    public static void startLive(Runnable part) {
        if (!running) return;
        try {
            LIVE.invokeExact(part);
        } catch (Throwable e) {
            throw new IllegalStateException(e);
        }
        pause(true);
    }

    public static final class Recording {
        private final Kind kind;
        private final long phase = nextPhase = (nextPhase + SPREAD) % TICK;
        private int list, tick, misses, resumeAt;
        private long key, hash;
        private boolean trusted;
        private long pending = -1;
        private int pendingList;

        public Recording(Kind kind) {
            this.kind = kind;
        }

        public int tick() {
            return (int) ((System.nanoTime() + phase) / TICK);
        }

        public boolean canReplay(long key, int tick) {
            return settled() && trusted && this.key == key && this.tick == tick;
        }

        public boolean canRecord(long key, int tick) {
            if (running || key == 0 || tick - resumeAt < 0 || !settled()) return false;
            if (list == 0 || this.key == key) return true;
            if (trusted && tick != this.tick) missed(tick);
            return false;
        }

        public void replay() {
            GL11.glCallList(list);
        }

        public void start(long key) {
            try {
                START.invokeExact(key, list == 0);
            } catch (Throwable e) {
                throw new IllegalStateException(e);
            }
            this.key = key;
            running = true;
        }

        public void stop(int tick) {
            running = false;
            long found;
            int kept;
            try {
                found = (long) STOP.invokeExact();
                kept = (int) LIST.invokeExact();
                pending = (long) PENDING.invokeExact();
            } catch (Throwable e) {
                throw new IllegalStateException(e);
            }
            this.tick = tick;
            if (pending < 0) finish(found, kept);
            else pendingList = kept;
        }

        public boolean isPending() {
            return !settled();
        }

        private boolean settled() {
            if (pending < 0) return true;
            long found;
            try {
                if (!(boolean) TRACED.invokeExact(pending)) return false;
                found = (long) HASH.invokeExact(pending);
            } catch (Throwable e) {
                throw new IllegalStateException(e);
            }
            pending = -1;
            if (found == 0 && pendingList != 0) GL11.glDeleteLists(pendingList, 1);
            finish(found, found == 0 ? 0 : pendingList);
            return true;
        }

        private void finish(long found, int kept) {
            if (list == 0) {
                list = kept;
                hash = found;
                trusted = false;
                if (found == 0) missed(tick);
            } else if (found != hash) {
                missed(tick);
            } else {
                trusted = true;
                misses = 0;
                kind.recorded();
            }
        }

        private void missed(int tick) {
            free();
            if (++misses < MAX_MISSES) return;
            misses = 0;
            resumeAt = tick + PAUSE_TICKS;
            kind.gaveUp();
        }

        public void free() {
            if (pending >= 0 && pendingList != 0) GL11.glDeleteLists(pendingList, 1);
            pending = -1;
            if (list != 0) GL11.glDeleteLists(list, 1);
            list = 0;
            trusted = false;
        }
    }
}
