package org.taumc.celeritas.lwjgl;

import java.lang.invoke.MethodHandle;

/** LWJGL 2 has no glMultiDrawElementsBaseVertex. A renderer that replaces OpenGL can offer its own here. */
public final class NativeMultiDraw {
    private static MethodHandle handle;

    private NativeMultiDraw() {
    }

    /** Takes the arguments of glMultiDrawElementsBaseVertex, with addresses for the arrays. */
    public static void provide(MethodHandle multiDraw) {
        handle = multiDraw;
    }

    public static boolean isAvailable() {
        return handle != null;
    }

    public static void draw(int mode, long counts, int type, long indices, int drawCount, long baseVertices) {
        try {
            handle.invokeExact(mode, counts, type, indices, drawCount, baseVertices);
        } catch (Throwable e) {
            throw new IllegalStateException(e);
        }
    }
}
