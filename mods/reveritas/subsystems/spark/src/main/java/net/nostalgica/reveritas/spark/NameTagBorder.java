package net.nostalgica.reveritas.spark;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.minecraft.client.gui.FontRenderer;
import org.jetbrains.annotations.Nullable;

final class NameTagBorder {
    private static final MethodHandle THICKNESS = find("getThickness", float.class, float.class, float.class, float.class);
    private static final MethodHandle DRAW = find("renderBorder", void.class, FontRenderer.class, String.class, float.class, float.class, float.class, int.class);

    private NameTagBorder() {
    }

    @Nullable
    private static MethodHandle find(String name, Class<?> result, Class<?>... parameters) {
        try {
            return MethodHandles.publicLookup().findStatic(Class.forName("wily.legacy.client.LegacyNameTag"), name, MethodType.methodType(result, parameters));
        } catch (ReflectiveOperationException | LinkageError e) {
            return null;
        }
    }

    static boolean isThick(float x, float y, float z) {
        if (THICKNESS == null) return false;
        try {
            return (float) THICKNESS.invokeExact(x, y, z) >= 1;
        } catch (Throwable e) {
            throw new IllegalStateException(e);
        }
    }

    static void draw(FontRenderer font, String text, float x, float y, float z, int shift) {
        try {
            DRAW.invokeExact(font, text, x, y, z, shift);
        } catch (Throwable e) {
            throw new IllegalStateException(e);
        }
    }
}
