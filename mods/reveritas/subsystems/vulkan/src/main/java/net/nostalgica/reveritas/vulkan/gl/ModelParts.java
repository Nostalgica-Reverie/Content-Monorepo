package net.nostalgica.reveritas.vulkan.gl;

import static org.lwjgl.system.MemoryUtil.memGetFloat;
import static org.lwjgl.system.MemoryUtil.memGetInt;
import static org.lwjgl.system.MemoryUtil.memPutFloat;

import org.lwjgl.opengl.GL11;

public final class ModelParts {
    private static final int STRIDE = 32;
    static final int POSE_SIZE = 32;
    public static final int POSES = 16384 / POSE_SIZE;

    private static final VertexLayout.Draw[] DRAWS = new VertexLayout.Draw[POSES];

    private ModelParts() {
    }

    public static boolean draw(long parts, int count) {
        if (GlLists.recording || GlImmediate.active || Matrices.mode != GL11.GL_MODELVIEW || GlState.program != null || count > POSES) return false;
        for (int i = 0; i < count; i++) {
            Runnable[] calls = GlLists.calls(memGetInt(parts + (long) i * STRIDE));
            if (calls == null || calls.length > 1) return false;
            DRAWS[i] = null;
            if (calls.length == 0) continue;
            if (!(calls[0] instanceof VertexLayout.Draw draw) || draw.mode != GL11.GL_QUADS || draw.count < 4 || draw.count > GlDraw.SMALL_VERTICES) return false;
            DRAWS[i] = draw;
        }
        GlDraw.posed(DRAWS, parts, count);
        return true;
    }

    public static boolean item(int list, int color) {
        if (GlLists.recording || GlImmediate.active) return false;
        float r = GlState.colorR, g = GlState.colorG, b = GlState.colorB, a = GlState.colorA;
        GlCurrent.color((color >> 16 & 0xFF) / 255f, (color >> 8 & 0xFF) / 255f, (color & 0xFF) / 255f, (color >>> 24) / 255f);
        GlLists.glCallList(list);
        GlCurrent.color(r, g, b, a);
        return true;
    }

    static void putPoses(long parts, int count, long target, int first, int slot) {
        for (int i = 0; i < count; i++) {
            long from = parts + (long) i * STRIDE, to = target + (long) (first + i) * POSE_SIZE;
            int parent = memGetInt(from + 4);
            memPutFloat(to, memGetFloat(from + 8));
            memPutFloat(to + 4, memGetFloat(from + 12));
            memPutFloat(to + 8, memGetFloat(from + 16));
            memPutFloat(to + 12, slot);
            memPutFloat(to + 16, memGetFloat(from + 20));
            memPutFloat(to + 20, memGetFloat(from + 24));
            memPutFloat(to + 24, memGetFloat(from + 28));
            memPutFloat(to + 28, parent < 0 ? -1 : first + parent);
        }
    }
}
