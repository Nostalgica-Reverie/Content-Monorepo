package net.nostalgica.benchmark;

import java.lang.reflect.Field;
import java.util.Collection;
import java.util.Map;

/** How much memory is really in use, and how much of Mixin's class data belongs to classes without mixins. */
final class MemoryUse {
    private MemoryUse() {
    }

    static void report() {
        Runtime runtime = Runtime.getRuntime();
        long used = Long.MAX_VALUE;
        for (int i = 0; i < 4; i++) {
            System.gc();
            used = Math.min(used, runtime.totalMemory() - runtime.freeMemory());
        }
        Benchmark.log("memory in use: " + used / 1024 / 1024 + " MB");
        try {
            reportMixin(Class.forName("org.spongepowered.asm.mixin.transformer.ClassInfo"));
        } catch (ReflectiveOperationException e) {
            Benchmark.log("no Mixin class data: " + e);
        }
    }

    private static void reportMixin(Class<?> type) throws ReflectiveOperationException {
        int[] classes = new int[3], members = new int[3];
        for (Object info : ((Map<?, ?>) read(type, "cache", null)).values()) {
            if (info == null) continue;
            int kind = (Boolean) read(type, "isMixin", info) ? 0 : ((Collection<?>) read(type, "mixins", info)).isEmpty() ? 2 : 1;
            classes[kind]++;
            members[kind] += ((Collection<?>) read(type, "methods", info)).size() + ((Collection<?>) read(type, "fields", info)).size();
        }
        String[] names = {"mixins", "classes with mixins", "other classes"};
        for (int kind = 0; kind < 3; kind++) Benchmark.log("Mixin data: " + classes[kind] + " " + names[kind] + ", " + members[kind] + " members");
    }

    private static Object read(Class<?> type, String name, Object owner) throws ReflectiveOperationException {
        Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(owner);
    }
}
