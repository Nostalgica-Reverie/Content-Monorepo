package net.nostalgica.reveritas.text;

import static org.taumc.celeritas.lwjgl.LWJGLServiceProvider.LWJGL;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodType;
import org.lwjgl.opengl.GL11;
import org.taumc.celeritas.core.VulkanLaunch;

public final class VulkanLetters {
    private static final int STRIDE = 20;
    private static final int CORNERS = 4;

    private static final MethodHandle DRAW = find();
    private static final long LETTER = DRAW == null ? 0 : LWJGL.nmemAlignedAlloc(32, CORNERS * STRIDE);

    private static boolean collecting;
    private static int corner;
    private static float u, v;

    private VulkanLetters() {
    }

    private static MethodHandle find() {
        if ("false".equals(System.getProperty("reveritas.vulkan.text")) || !VulkanLaunch.isActive()) return null;
        return VulkanLaunch.find("drawLetter", MethodType.methodType(void.class, long.class));
    }

    static boolean isActive() {
        return DRAW != null;
    }

    public static boolean begin(int mode) {
        if (DRAW == null || mode != GL11.GL_TRIANGLE_STRIP) return false;
        corner = 0;
        return collecting = true;
    }

    public static boolean texture(float s, float t) {
        if (!collecting) return false;
        u = s;
        v = t;
        return true;
    }

    public static boolean corner(float x, float y, float z) {
        if (!collecting) return false;
        if (corner == CORNERS) return true;
        long at = LETTER + corner++ * STRIDE;
        LWJGL.memPutFloat(at, x);
        LWJGL.memPutFloat(at + 4, y);
        LWJGL.memPutFloat(at + 8, z);
        LWJGL.memPutFloat(at + 12, u);
        LWJGL.memPutFloat(at + 16, v);
        return true;
    }

    public static boolean end() {
        if (!collecting) return false;
        collecting = false;
        if (corner != CORNERS) return true;
        SavedLines.letter(LETTER);
        try {
            DRAW.invokeExact(LETTER);
        } catch (Throwable e) {
            throw new IllegalStateException(e);
        }
        return true;
    }
}
