package net.nostalgica.benchmark;

/** Prints what the client thread is doing whenever a frame takes unusually long. */
final class Stalls extends Thread {
    private static final long LIMIT_NANOS = 25_000_000;
    private static final int SAMPLE_MILLIS = 4;
    private static final int DEPTH = 14;

    private final Thread client = Thread.currentThread();
    private volatile long frameStart = System.nanoTime();
    private volatile boolean running = true;

    Stalls() {
        super("Benchmark stalls");
        setDaemon(true);
    }

    void frame() {
        frameStart = System.nanoTime();
    }

    void finish() {
        running = false;
    }

    @Override
    public void run() {
        long limit = LIMIT_NANOS;
        long lastStart = 0;
        while (running) {
            try {
                Thread.sleep(SAMPLE_MILLIS);
            } catch (InterruptedException e) {
                return;
            }
            long start = frameStart;
            if (start != lastStart) limit = LIMIT_NANOS;
            lastStart = start;
            long passed = System.nanoTime() - start;
            if (passed < limit) continue;
            limit = passed * 2;
            StringBuilder text = new StringBuilder("stall after ").append(passed / 1_000_000).append("ms:");
            StackTraceElement[] stack = client.getStackTrace();
            for (int index = 0; index < Math.min(DEPTH, stack.length); index++) text.append("\n    ").append(stack[index]);
            Benchmark.log(text.toString());
        }
    }
}
