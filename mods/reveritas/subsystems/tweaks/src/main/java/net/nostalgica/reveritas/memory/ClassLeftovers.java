package net.nostalgica.reveritas.memory;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Map;
import net.minecraft.launchwrapper.Launch;
import net.minecraft.launchwrapper.LaunchClassLoader;
import org.apache.logging.log4j.LogManager;

public final class ClassLeftovers {
    private ClassLeftovers() {
    }

    public static void shareNames() {
        run("share the names of classes", () -> {
            SharedNames names = new SharedNames(loadedClasses());
            names.shareForge();
            names.shareMixin(mixinClasses());
        });
    }

    public static void packMixins() {
        run("pack finished mixins", () -> FinishedMixins.pack(mixinClasses(), loadedClasses()));
    }

    private static Collection<?> mixinClasses() throws ReflectiveOperationException {
        Map<?, ?> classes = Fields.read(Class.forName("org.spongepowered.asm.mixin.transformer.ClassInfo"), "cache", null);
        return new ArrayList<>(classes.values());
    }

    private static Map<String, Class<?>> loadedClasses() throws ReflectiveOperationException {
        return Fields.read(LaunchClassLoader.class, "cachedClasses", Launch.classLoader);
    }

    private static void run(String task, Task work) {
        long start = System.nanoTime();
        synchronized (Launch.classLoader) {
            try {
                work.run();
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                LogManager.getLogger("Reveritas").warn("Couldn't {} to save memory", task, e);
            }
        }
        LogManager.getLogger("Reveritas").debug("Took {} ms to {}", (System.nanoTime() - start) / 1_000_000, task);
    }

    private interface Task {
        void run() throws ReflectiveOperationException;
    }
}
