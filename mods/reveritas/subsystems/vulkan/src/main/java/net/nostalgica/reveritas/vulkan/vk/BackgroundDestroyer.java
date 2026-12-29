package net.nostalgica.reveritas.vulkan.vk;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Frees buffers, images and views off the render thread, in the order they were added. */
final class BackgroundDestroyer {
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "Reveritas Vulkan GPU destroyer");
        thread.setDaemon(true);
        return thread;
    });
    private static CompletableFuture<Void> pending = CompletableFuture.completedFuture(null);
    private static List<Runnable> batch = new ArrayList<>();

    private BackgroundDestroyer() {
    }

    static void add(Runnable action) {
        batch.add(action);
    }

    /** Hands everything added so far to the thread. Throws when an earlier batch failed. */
    static void flush() {
        if (batch.isEmpty()) return;
        if (pending.isCompletedExceptionally()) pending.join();
        List<Runnable> actions = batch;
        batch = new ArrayList<>();
        pending = pending.thenRunAsync(() -> actions.forEach(Runnable::run), EXECUTOR);
    }

    /** Waits until everything added so far is gone. */
    static void drain() {
        flush();
        pending.join();
    }
}
