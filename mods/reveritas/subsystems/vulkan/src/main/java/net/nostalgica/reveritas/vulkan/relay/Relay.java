package net.nostalgica.reveritas.vulkan.relay;

import static org.lwjgl.system.MemoryUtil.memCopy;
import static org.lwjgl.system.MemoryUtil.memGetDouble;
import static org.lwjgl.system.MemoryUtil.memGetFloat;
import static org.lwjgl.system.MemoryUtil.memGetInt;
import static org.lwjgl.system.MemoryUtil.memGetLong;
import static org.lwjgl.system.MemoryUtil.memPutDouble;
import static org.lwjgl.system.MemoryUtil.memPutFloat;
import static org.lwjgl.system.MemoryUtil.memPutInt;
import static org.lwjgl.system.MemoryUtil.memPutLong;
import static org.lwjgl.system.MemoryUtil.nmemAllocChecked;

import java.util.concurrent.locks.LockSupport;
import net.nostalgica.reveritas.vulkan.gl.RelayCommands;
import net.nostalgica.reveritas.vulkan.gl.RelayState;
import net.nostalgica.reveritas.vulkan.vk.Threads;

public final class Relay {
    public static final boolean WANTED = Boolean.getBoolean("reveritas.vulkan.thread");
    public static final int HEADER = 8;
    public static final int FIRST_ENTRY = 32;
    public static final int MAX_COPY = 4 << 20;

    private static final int CAPACITY = 1 << 24;
    private static final long MASK = CAPACITY - 1;
    private static final int BATCH_COMMANDS = 64;
    private static final int BATCH_BYTES = 1 << 15;
    private static final int RELEASE_BYTES = 1 << 16;
    private static final int TASKS = 256;
    private static final int SPINS = 2000;
    private static final long NAP_NANOS = 200_000;
    private static final long STACK_BYTES = 16L << 20;

    public interface Runner {
        void run(int command, long at);
    }

    private static final class Cursor {
        long before0, before1, before2, before3, before4, before5, before6;
        volatile long value;
        long after0, after1, after2, after3, after4, after5, after6;
    }

    public static boolean direct = true;

    private static final Cursor SENT = new Cursor(), DONE = new Cursor(), TASKS_DONE = new Cursor(), PRESENTED = new Cursor(), WANTED_BY_WAITER = new Cursor();
    private static final Object[] QUEUE = new Object[TASKS];
    private static long ring;
    private static long written, sent, limit, tasks, presents;
    private static int queued;

    private static Runner runner;
    private static Thread worker;
    private static volatile boolean asleep;
    private static volatile Thread waiter;
    private static volatile Throwable failure;

    private Relay() {
    }

    public static boolean running() {
        return worker != null;
    }

    public static void start(Runner entries) {
        if (worker != null) return;
        if (ring == 0) ring = nmemAllocChecked(CAPACITY);
        runner = entries;
        limit = written + CAPACITY - (written & MASK);
        RelayState.reset();
        direct = false;
        worker = Threads.daemon("Reveritas Vulkan", STACK_BYTES, Relay::work);
        worker.start();
    }

    public static void stop() {
        if (worker == null) return;
        if (!direct) {
            post(() -> {
                throw new Stopped();
            });
            publish();
            try {
                worker.join();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        direct = true;
        worker = null;
        failure = null;
        sent = written;
        queued = 0;
        SENT.value = written;
        DONE.value = written;
        TASKS_DONE.value = tasks;
        PRESENTED.value = presents;
    }

    private static final class Stopped extends RuntimeException {
        Stopped() {
            super(null, null, false, false);
        }
    }

    public static long begin(int command, int size) {
        if (written + size > limit) makeRoom(size);
        long at = ring + (written & MASK);
        memPutInt(at, command);
        memPutInt(at + 4, size);
        written += size;
        return at;
    }

    public static long begin(int command, int size, int copied) {
        return begin(command, size + (copied + 7 & -8));
    }

    public static void end() {
        if (++queued >= BATCH_COMMANDS || written - sent > BATCH_BYTES) publish();
    }

    private static void makeRoom(int size) {
        long lap = (written | MASK) + 1;
        if (written + size > lap) {
            await(written + HEADER - CAPACITY);
            long at = ring + (written & MASK);
            memPutInt(at, RelayCommands.SKIP);
            memPutInt(at + 4, (int) (lap - written));
            written = lap;
            lap += CAPACITY;
        }
        await(written + size - CAPACITY);
        limit = Math.min(lap, DONE.value + CAPACITY);
    }

    private static void publish() {
        if (failure != null) fail();
        queued = 0;
        if (sent == written) return;
        sent = written;
        SENT.value = written;
        if (asleep) LockSupport.unpark(worker);
    }

    public static void drain() {
        if (direct) return;
        if (sent != written || DONE.value != written) await(written);
        else if (failure != null) fail();
    }

    public static void waitFor(String reason) {
        if (direct) return;
        if (!RelayStats.ENABLED) {
            drain();
            return;
        }
        long start = System.nanoTime();
        drain();
        RelayStats.waited(reason, System.nanoTime() - start);
    }

    private static void await(long target) {
        if (Thread.currentThread() == worker) return;
        publish();
        if (DONE.value >= target) return;
        WANTED_BY_WAITER.value = target;
        for (int spins = 0; DONE.value < target; spins++) {
            if (failure != null) fail();
            if (spins < SPINS) Thread.onSpinWait();
            else nap(DONE, target);
        }
        if (failure != null) fail();
    }

    private static void nap(Cursor cursor, long target) {
        waiter = Thread.currentThread();
        if (cursor.value < target && failure == null) LockSupport.parkNanos(NAP_NANOS);
        waiter = null;
    }

    private static void fail() {
        direct = true;
        Throwable problem = failure;
        problem.addSuppressed(new Throwable("The game was here"));
        Relay.<RuntimeException>rethrow(problem);
    }

    @SuppressWarnings("unchecked")
    private static <T extends Throwable> void rethrow(Throwable problem) throws T {
        throw (T) problem;
    }

    public static int task(Object task) {
        if (tasks - TASKS_DONE.value >= TASKS) drain();
        int at = (int) tasks++ & TASKS - 1;
        QUEUE[at] = task;
        return at;
    }

    public static Object takeTask(int at) {
        Object task = QUEUE[at];
        QUEUE[at] = null;
        TASKS_DONE.value++;
        return task;
    }

    public static void post(Runnable task) {
        if (direct) {
            task.run();
            return;
        }
        int slot = task(task);
        long at = begin(RelayCommands.TASK, 16);
        memPutInt(at + 8, slot);
        end();
    }

    public static void present(Runnable frame) {
        if (direct) {
            frame.run();
            return;
        }
        post(frame);
        long previous = presents++;
        post(Relay::presented);
        publish();
        if (RelayStats.ENABLED) RelayStats.frame();
        WANTED_BY_WAITER.value = Long.MAX_VALUE;
        long start = RelayStats.ENABLED ? System.nanoTime() : 0;
        for (int spins = 0; PRESENTED.value < previous; spins++) {
            if (failure != null) fail();
            if (spins < SPINS) Thread.onSpinWait();
            else nap(PRESENTED, previous);
        }
        if (RelayStats.ENABLED) RelayStats.waited("previous frame", System.nanoTime() - start);
    }

    private static void presented() {
        PRESENTED.value++;
        LockSupport.unpark(waiter);
    }

    private static void work() {
        long at = DONE.value, released = at;
        int spins = 0;
        try {
            while (true) {
                long end = SENT.value;
                if (at == end) {
                    if (++spins < SPINS) {
                        Thread.onSpinWait();
                        continue;
                    }
                    asleep = true;
                    if (SENT.value == at) LockSupport.park();
                    asleep = false;
                    spins = 0;
                    continue;
                }
                spins = 0;
                while (at < end) {
                    long command = ring + (at & MASK);
                    int id = memGetInt(command), size = memGetInt(command + 4);
                    if (id >= FIRST_ENTRY) runner.run(id - FIRST_ENTRY, command);
                    else RelayCommands.run(id, command);
                    at += size;
                    if (at - released < RELEASE_BYTES) continue;
                    DONE.value = released = at;
                    wake(at);
                }
                DONE.value = released = at;
                wake(at);
            }
        } catch (Stopped e) {
            return;
        } catch (Throwable e) {
            failure = e;
            LockSupport.unpark(waiter);
        }
    }

    private static void wake(long at) {
        Thread waiting = waiter;
        if (waiting != null && at >= WANTED_BY_WAITER.value) LockSupport.unpark(waiting);
    }

    public static void putInt(long at, int value) {
        memPutInt(at, value);
    }

    public static void putLong(long at, long value) {
        memPutLong(at, value);
    }

    public static void putFloat(long at, float value) {
        memPutFloat(at, value);
    }

    public static void putDouble(long at, double value) {
        memPutDouble(at, value);
    }

    public static void putCopy(long at, long source, long target, int bytes) {
        if (bytes > 0) {
            memCopy(source, target, bytes);
            source = target;
        }
        memPutLong(at, source);
    }

    public static int getInt(long at) {
        return memGetInt(at);
    }

    public static long getLong(long at) {
        return memGetLong(at);
    }

    public static float getFloat(long at) {
        return memGetFloat(at);
    }

    public static double getDouble(long at) {
        return memGetDouble(at);
    }
}
