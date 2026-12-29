package net.nostalgica.reveritas.vulkan.vk;

import java.util.concurrent.locks.LockSupport;

/**
 * Submits and presents a frame while the render thread records the next one. It owns {@link Vk#queue} while it has a frame, so
 * everything else that uses the queue or the swapchain calls {@link #drain()} first.
 */
final class PresentThread {
    private static final int SPINS = 1024;

    private static volatile Thread worker;
    private static volatile boolean running;
    private static volatile Runnable job;
    private static volatile Thread waiting;
    private static volatile boolean workerParked;
    private static volatile Throwable failure;

    private PresentThread() {
    }

    /** Runs {@code frame} here or on the present thread, whichever {@link FramePath} picked, once the previous one is done. */
    static void handOff(Runnable frame) {
        drain();
        VulkanHooks.frameHandedOff();
        if (!FramePath.frameUsesWorker()) {
            frame.run();
            return;
        }
        Thread thread = worker;
        if (thread == null) {
            running = true;
            worker = thread = Threads.daemon("Reveritas Vulkan Present", 0, PresentThread::work);
            thread.setPriority(Thread.MAX_PRIORITY);
            thread.start();
        }
        job = frame;
        if (workerParked) LockSupport.unpark(thread);
    }

    /** Whether the present thread still has a frame. */
    static boolean busy() {
        return job != null;
    }

    /** Waits until the present thread is done with its frame. Throws when that frame failed or the driver never returns. */
    static void drain() {
        if (job != null) await();
        Throwable thrown = failure;
        if (thrown == null) return;
        failure = null;
        if (thrown instanceof RuntimeException runtime) throw runtime;
        if (thrown instanceof Error error) throw error;
        throw new IllegalStateException("The present thread failed", thrown);
    }

    private static void await() {
        for (int i = 0; i < SPINS; i++) {
            if (job == null) return;
            Thread.onSpinWait();
        }
        long waited = 0, last = System.nanoTime();
        waiting = Thread.currentThread();
        while (job != null) {
            if (Frames.hung || waited > Frames.HANG_NANOS) {
                Frames.hung = true;
                throw new IllegalStateException("The present thread did not finish its frame");
            }
            LockSupport.parkNanos(PresentThread.class, 1_000_000);
            long now = System.nanoTime();
            // Some clocks go on while the computer sleeps, which is no hang.
            waited += Math.min(now - last, 100_000_000);
            last = now;
        }
        waiting = null;
    }

    static void stop() {
        Thread thread = worker;
        try {
            drain();
        } finally {
            running = false;
            worker = null;
            // A thread that is stuck in the driver never ends. It does not keep the process alive.
            if (thread != null && !Frames.hung) join(thread);
        }
    }

    private static void join(Thread thread) {
        LockSupport.unpark(thread);
        boolean interrupted = false;
        while (thread.isAlive()) {
            try {
                thread.join();
            } catch (InterruptedException e) {
                interrupted = true;
            }
        }
        if (interrupted) Thread.currentThread().interrupt();
    }

    private static void work() {
        while (running) {
            Runnable next = job;
            if (next == null) {
                workerParked = true;
                if (job == null && running) LockSupport.park(PresentThread.class);
                workerParked = false;
                continue;
            }
            try {
                VulkanHooks.presentingHandedOffFrame();
                next.run();
            } catch (Throwable thrown) {
                failure = thrown;
            }
            job = null;
            Thread parked = waiting;
            if (parked != null) LockSupport.unpark(parked);
        }
    }
}
