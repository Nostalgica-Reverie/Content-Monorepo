package net.nostalgica.reveritas.memory;

import java.lang.reflect.Field;

final class Fields {
    private Fields() {
    }

    static Field find(Class<?> type, String name) throws NoSuchFieldException {
        Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    @SuppressWarnings("unchecked")
    static <T> T read(Class<?> type, String name, Object owner) throws ReflectiveOperationException {
        return (T) find(type, name).get(owner);
    }
}
