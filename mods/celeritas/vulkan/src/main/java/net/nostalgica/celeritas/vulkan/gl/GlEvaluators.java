package net.nostalgica.celeritas.vulkan.gl;

import static org.lwjgl.system.MemoryUtil.memGetDouble;
import static org.lwjgl.system.MemoryUtil.memGetFloat;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL11C;

/** One-dimensional evaluators, which mods use to draw Bezier curves. */
public final class GlEvaluators {
    private static final int VERTEX_3 = 0, VERTEX_4 = 1;

    /** Control points per map as x, y, z, w. */
    private static final float[][] points = new float[2][];
    private static final float[] starts = new float[2], ends = {1f, 1f};
    private static final boolean[] enabled = new boolean[2];
    private static int gridSteps = 1;
    private static float gridStart, gridEnd = 1f;

    private GlEvaluators() {
    }

    // shortcut: only vertex maps, add the colour, normal and texture coordinate maps when a mod uses them
    private static int index(int target) {
        return target == GL11.GL_MAP1_VERTEX_3 ? VERTEX_3 : target == GL11.GL_MAP1_VERTEX_4 ? VERTEX_4 : -1;
    }

    static void enable(int target, boolean on) {
        enabled[index(target)] = on;
    }

    static boolean isEnabled(int target) {
        return enabled[index(target)];
    }

    public static void nglMap1f(int target, float from, float to, int stride, int order, long data) {
        map(target, from, to, stride, order, data, false);
    }

    public static void nglMap1d(int target, double from, double to, int stride, int order, long data) {
        map(target, (float) from, (float) to, stride, order, data, true);
    }

    private static void map(int target, float from, float to, int stride, int order, long data, boolean doubles) {
        int map = index(target);
        int size = map == VERTEX_4 ? 4 : 3;
        if (map < 0) {
            GlState.error = GL11C.GL_INVALID_ENUM;
            return;
        }
        if (from == to || stride < size || order < 1) {
            GlState.error = GL11C.GL_INVALID_VALUE;
            return;
        }
        float[] control = new float[order * 4];
        for (int i = 0; i < order; i++) {
            control[i * 4 + 3] = 1f;
            for (int j = 0; j < size; j++) {
                long at = (long) i * stride + j;
                control[i * 4 + j] = doubles ? (float) memGetDouble(data + at * 8) : memGetFloat(data + at * 4);
            }
        }
        define(map, from, to, control);
    }

    private static void define(int map, float from, float to, float[] control) {
        if (GlLists.recording && GlLists.add(() -> define(map, from, to, control))) return;
        points[map] = control;
        starts[map] = from;
        ends[map] = to;
    }

    public static void glEvalCoord1f(float u) {
        if (GlLists.recording && GlLists.add(() -> glEvalCoord1f(u))) return;
        int map = enabled[VERTEX_4] ? VERTEX_4 : VERTEX_3;
        if (!enabled[map] || points[map] == null) return;
        float[] p = points[map].clone();
        float t = (u - starts[map]) / (ends[map] - starts[map]);
        for (int last = p.length - 4; last > 0; last -= 4) {
            for (int i = 0; i < last; i++) p[i] += (p[i + 4] - p[i]) * t;
        }
        GlImmediate.glVertex4f(p[0], p[1], p[2], p[3]);
    }

    public static void glEvalCoord1d(double u) {
        glEvalCoord1f((float) u);
    }

    public static void nglEvalCoord1fv(long u) {
        glEvalCoord1f(memGetFloat(u));
    }

    public static void nglEvalCoord1dv(long u) {
        glEvalCoord1f((float) memGetDouble(u));
    }

    public static void glMapGrid1f(int steps, float from, float to) {
        if (GlLists.recording && GlLists.add(() -> glMapGrid1f(steps, from, to))) return;
        gridSteps = Math.max(1, steps);
        gridStart = from;
        gridEnd = to;
    }

    public static void glMapGrid1d(int steps, double from, double to) {
        glMapGrid1f(steps, (float) from, (float) to);
    }

    public static void glEvalPoint1(int step) {
        if (GlLists.recording && GlLists.add(() -> glEvalPoint1(step))) return;
        glEvalCoord1f(gridStart + (gridEnd - gridStart) * step / gridSteps);
    }

    public static void glEvalMesh1(int mode, int first, int last) {
        if (GlLists.recording && GlLists.add(() -> glEvalMesh1(mode, first, last))) return;
        GlImmediate.glBegin(mode == GL11.GL_POINT ? GL11C.GL_POINTS : GL11C.GL_LINE_STRIP);
        for (int i = first; i <= last; i++) glEvalPoint1(i);
        GlImmediate.glEnd();
    }
}
