package net.nostalgica.celeritas.vulkan.vk;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class Threads {
    private Threads() {
    }

    public static Thread daemon(String name, long stackBytes, Runnable task) {
        Thread thread = new Thread(null, task, name, stackBytes);
        thread.setDaemon(true);
        return thread;
    }

    public static ExecutorService worker(String name, long stackBytes) {
        return Executors.newSingleThreadExecutor(task -> daemon(name, stackBytes, task));
    }
}
