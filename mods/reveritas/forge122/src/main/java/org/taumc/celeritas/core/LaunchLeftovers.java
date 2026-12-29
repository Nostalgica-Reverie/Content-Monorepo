package org.taumc.celeritas.core;

import java.lang.reflect.Field;
import java.util.Collection;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.ModAPIManager;
import net.minecraftforge.fml.common.discovery.ContainerType;
import org.apache.logging.log4j.LogManager;

public final class LaunchLeftovers {
    private LaunchLeftovers() {
    }

    public static void drop() {
        try {
            Object discoverer = field(Loader.instance(), "discoverer").get(Loader.instance());
            take(ModAPIManager.INSTANCE, "dataTable");
            take(discoverer, "dataTable");
            for (Object candidate : (Collection<?>) field(discoverer, "candidates").get(discoverer)) take(candidate, "table");
            dropLastJar(field(ContainerType.JAR, "discoverer").get(ContainerType.JAR));
        } catch (ReflectiveOperationException | RuntimeException e) {
            LogManager.getLogger("Reveritas").warn("Couldn't free what Forge kept from launching", e);
        }
    }

    private static void dropLastJar(Object discoverer) throws ReflectiveOperationException {
        for (Field field : discoverer.getClass().getDeclaredFields()) {
            if (!field.getName().endsWith("lastCMI")) continue;
            field.setAccessible(true);
            field.set(discoverer, null);
        }
    }

    private static void take(Object owner, String name) throws ReflectiveOperationException {
        field(owner, name).set(owner, null);
    }

    private static Field field(Object owner, String name) throws ReflectiveOperationException {
        Field field = (owner instanceof Enum ? ((Enum<?>) owner).getDeclaringClass() : owner.getClass()).getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }
}
