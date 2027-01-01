package net.nostalgica.reveritas.vulkan.gl;

import static org.lwjgl.system.MemoryUtil.memGetDouble;
import static org.lwjgl.system.MemoryUtil.memGetFloat;
import static org.lwjgl.system.MemoryUtil.memGetInt;
import static org.lwjgl.system.MemoryUtil.memGetShort;
import static org.lwjgl.system.MemoryUtil.memPutFloat;
import static org.lwjgl.system.MemoryUtil.memPutInt;
import static org.lwjgl.system.MemoryUtil.nmemAllocChecked;
import static org.lwjgl.system.MemoryUtil.nmemFree;
import static org.lwjgl.system.MemoryUtil.nmemReallocChecked;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL11C;

public final class GlImmediate {
    public static boolean active;

    private static final long LETTER = nmemAllocChecked(4 * 20);
    private static final long TEMPLATE = nmemAllocChecked(Attr.COUNT * 16L);
    private static long scratch = nmemAllocChecked(1 << 16);
    private static long limit = scratch + (1 << 16);
    private static long position;
    private static int mode, count;
    private static VertexLayout layout = VertexLayout.POSITION;
    private static int stride, positionOffset;
    private static int texCoordOffset;
    private static boolean plainPosition;

    private GlImmediate() {
    }

    public static void glBegin(int primitive) {
        if (active) {
            GlFixed.error(GL11C.GL_INVALID_OPERATION);
            return;
        }
        if (primitive < 0 || primitive > GL11.GL_POLYGON) {
            GlFixed.error(GL11C.GL_INVALID_ENUM);
            return;
        }
        active = true;
        mode = primitive;
        count = 0;
        position = scratch;
        select(VertexLayout.POSITION);
    }

    private static void select(VertexLayout next) {
        layout = next;
        stride = next.stride;
        positionOffset = next.offsets[Attr.VERTEX];
        texCoordOffset = next.size(Attr.TEXCOORD0) == 2 ? next.offsets[Attr.TEXCOORD0] : -1;
        plainPosition = positionOffset == 0 && next.size(Attr.VERTEX) == 3;
    }

    public static void glEnd() {
        if (!active) {
            GlFixed.error(GL11C.GL_INVALID_OPERATION);
            return;
        }
        active = false;
        int vertices = complete(mode, count);
        if (GlLists.recording) {
            GlLists.record(layout, mode, vertices, scratch);
            recordCurrent();
            if (GlLists.compileOnly) return;
        } else {
            keepCurrent();
        }
        if (vertices > 0) GlDraw.immediate(layout, mode, vertices, scratch);
    }

    public static void letter(long corners) {
        if (GlLists.recording || active) {
            glBegin(GL11C.GL_TRIANGLE_STRIP);
            for (int i = 0; i < 4; i++) {
                long at = corners + i * 20L;
                GlCurrent.set(Attr.TEXCOORD0, memGetFloat(at + 12), memGetFloat(at + 16), 0f, 1f);
                vertex(memGetFloat(at), memGetFloat(at + 4), memGetFloat(at + 8), 1f);
            }
            glEnd();
            return;
        }
        GlCurrent.set(Attr.TEXCOORD0, memGetFloat(corners + 72), memGetFloat(corners + 76), 0f, 1f);
        GlDraw.immediate(GlDraw.LETTER, GL11C.GL_TRIANGLE_STRIP, 4, corners);
    }

    public static void line(long corners, int letters) {
        if (Trace.active && GlLists.recording && !active && GlDraw.fitsLine(letters)) {
            GlLists.recordLetters(corners, letters, VertexLayout.Draw.LETTERS);
            GlDraw.line(corners, letters);
            long last = corners + letters * 4L * GlDraw.LETTERS.stride - 8;
            float u = memGetFloat(last), v = memGetFloat(last + 4);
            GlLists.add(() -> GlCurrent.set(Attr.TEXCOORD0, u, v, 0f, 1f));
            return;
        }
        if (GlLists.recording || active || !GlDraw.line(corners, letters)) {
            for (int i = 0; i < letters; i++) {
                long from = corners + i * 4L * GlDraw.LETTERS.stride;
                GlCurrent.glColor4f(memGetFloat(from + 12), memGetFloat(from + 16), memGetFloat(from + 20), memGetFloat(from + 24));
                for (int v = 0; v < 4; v++) {
                    long at = from + (long) v * GlDraw.LETTERS.stride, to = LETTER + v * 20L;
                    for (int c = 0; c < 12; c += 4) memPutFloat(to + c, memGetFloat(at + c));
                    memPutFloat(to + 12, memGetFloat(at + 28));
                    memPutFloat(to + 16, memGetFloat(at + 32));
                }
                letter(LETTER);
            }
            return;
        }
        long last = corners + letters * 4L * GlDraw.LETTERS.stride - 8;
        GlCurrent.set(Attr.TEXCOORD0, memGetFloat(last), memGetFloat(last + 4), 0f, 1f);
    }

    private static void keepCurrent() {
        for (int left = layout.enabled & ~(1 << Attr.VERTEX); left != 0; left &= left - 1) {
            int source = Integer.numberOfTrailingZeros(left), size = layout.size(source);
            long at = TEMPLATE + layout.offsets[source];
            GlCurrent.set(source, memGetFloat(at), size > 1 ? memGetFloat(at + 4) : 0f, size > 2 ? memGetFloat(at + 8) : 0f, size > 3 ? memGetFloat(at + 12) : 1f);
        }
    }

    private static void recordCurrent() {
        for (int left = layout.enabled & ~(1 << Attr.VERTEX); left != 0; left &= left - 1) {
            int source = Integer.numberOfTrailingZeros(left), size = layout.size(source);
            long at = TEMPLATE + layout.offsets[source];
            float x = memGetFloat(at), y = size > 1 ? memGetFloat(at + 4) : 0f, z = size > 2 ? memGetFloat(at + 8) : 0f, w = size > 3 ? memGetFloat(at + 12) : 1f;
            GlLists.add(() -> GlCurrent.set(source, x, y, z, w));
        }
    }

    static int complete(int mode, int count) {
        return switch (mode) {
            case GL11C.GL_POINTS -> count;
            case GL11C.GL_LINES -> count & ~1;
            case GL11C.GL_LINE_LOOP, GL11C.GL_LINE_STRIP -> count < 2 ? 0 : count;
            case GL11C.GL_TRIANGLES -> count - count % 3;
            case GL11.GL_QUADS -> count & ~3;
            case GL11.GL_QUAD_STRIP -> count < 4 ? 0 : count & ~1;
            default -> count < 3 ? 0 : count;
        };
    }

    static void vertex(float x, float y, float z, float w) {
        if (!active) return;
        if (w != 1f && layout.size(Attr.VERTEX) < 4) widen(Attr.VERTEX, 4);
        if (plainPosition && position + stride <= limit) {
            long to = position;
            memPutFloat(to, x);
            memPutFloat(to + 4, y);
            memPutFloat(to + 8, z);
            for (int i = 12; i < stride; i += 4) memPutInt(to + i, memGetInt(TEMPLATE + i));
            position = to + stride;
            count++;
            return;
        }
        long from = TEMPLATE, at = from + positionOffset;
        memPutFloat(at, x);
        memPutFloat(at + 4, y);
        memPutFloat(at + 8, z);
        if (layout.size(Attr.VERTEX) == 4) memPutFloat(at + 12, w);
        long to = position, end = to + stride;
        if (end > limit) {
            grow((limit - scratch) * 2);
            to = position;
            end = to + stride;
        }
        for (; to < end; to += 4, from += 4) memPutInt(to, memGetInt(from));
        position = end;
        count++;
    }

    private static void grow(long size) {
        long used = position - scratch;
        scratch = nmemReallocChecked(scratch, size);
        limit = scratch + size;
        position = scratch + used;
    }

    static boolean texCoord(float s, float t) {
        if (!active || texCoordOffset < 0) return false;
        memPutFloat(TEMPLATE + texCoordOffset, s);
        memPutFloat(TEMPLATE + texCoordOffset + 4, t);
        return true;
    }

    static void attribute(int source, int size, float x, float y, float z, float w) {
        if (layout.size(source) < size) widen(source, size);
        size = layout.size(source);
        long at = TEMPLATE + layout.offsets[source];
        memPutFloat(at, x);
        if (size > 1) memPutFloat(at + 4, y);
        if (size > 2) memPutFloat(at + 8, z);
        if (size > 3) memPutFloat(at + 12, w);
    }

    private static void widen(int source, int size) {
        VertexLayout from = layout, to = from.with(source, size);
        if (count == 0 && from == VertexLayout.POSITION) {
            select(to);
            return;
        }
        long vertex = nmemAllocChecked(to.stride);
        convert(from, TEMPLATE, to, vertex);
        for (int i = 0; i < to.stride; i += 4) memPutInt(TEMPLATE + i, memGetInt(vertex + i));
        nmemFree(vertex);
        if (count > 0) {
            long capacity = Math.max(limit - scratch, (count + 16L) * to.stride);
            long converted = nmemAllocChecked(capacity);
            for (int i = 0; i < count; i++) convert(from, scratch + (long) i * from.stride, to, converted + (long) i * to.stride);
            nmemFree(scratch);
            scratch = converted;
            limit = scratch + capacity;
            position = scratch + (long) count * to.stride;
        }
        select(to);
    }

    private static void convert(VertexLayout from, long source, VertexLayout to, long target) {
        for (int left = to.enabled; left != 0; left &= left - 1) {
            int attribute = Integer.numberOfTrailingZeros(left);
            int had = from.size(attribute);
            for (int c = 0; c < to.size(attribute); c++) {
                float value = c < had ? memGetFloat(source + from.offsets[attribute] + c * 4L)
                        : had > 0 || attribute == Attr.VERTEX ? c == 3 ? 1f : 0f : GlCurrent.get(attribute, c);
                memPutFloat(target + to.offsets[attribute] + c * 4L, value);
            }
        }
    }

    public static void glArrayElement(int index) {
        GlVertexArray vertices = GlState.vertexArray;
        for (int left = vertices.enabled & ~(1 << Attr.VERTEX | 1); left != 0; left &= left - 1) element(vertices, Integer.numberOfTrailingZeros(left), index);
        if ((vertices.enabled & 1) != 0) element(vertices, 0, index);
        else if ((vertices.enabled & 1 << Attr.VERTEX) != 0) element(vertices, Attr.VERTEX, index);
    }

    private static void element(GlVertexArray vertices, int source, int index) {
        long at = VertexLayout.data(vertices, source) + (long) index * vertices.stride[source];
        int size = vertices.size[source], type = vertices.type[source];
        boolean normalized = vertices.normalized[source];
        float x = VertexLayout.component(at, size, type, normalized, 0), y = VertexLayout.component(at, size, type, normalized, 1);
        float z = VertexLayout.component(at, size, type, normalized, 2), w = VertexLayout.component(at, size, type, normalized, 3);
        if (source == Attr.VERTEX) vertex(x, y, z, w);
        else GlCurrent.set(source, x, y, z, w);
    }

    public static void glRectf(float x1, float y1, float x2, float y2) {
        glBegin(GL11.GL_QUADS);
        vertex(x1, y1, 0f, 1f);
        vertex(x2, y1, 0f, 1f);
        vertex(x2, y2, 0f, 1f);
        vertex(x1, y2, 0f, 1f);
        glEnd();
    }

    public static void glRectd(double x1, double y1, double x2, double y2) {
        glRectf((float) x1, (float) y1, (float) x2, (float) y2);
    }

    public static void glRecti(int x1, int y1, int x2, int y2) {
        glRectf(x1, y1, x2, y2);
    }

    public static void glRects(short x1, short y1, short x2, short y2) {
        glRectf(x1, y1, x2, y2);
    }

    public static void nglRectfv(long a, long b) {
        glRectf(memGetFloat(a), memGetFloat(a + 4), memGetFloat(b), memGetFloat(b + 4));
    }

    public static void nglRectdv(long a, long b) {
        glRectd(memGetDouble(a), memGetDouble(a + 8), memGetDouble(b), memGetDouble(b + 8));
    }

    public static void nglRectiv(long a, long b) {
        glRectf(memGetInt(a), memGetInt(a + 4), memGetInt(b), memGetInt(b + 4));
    }

    public static void nglRectsv(long a, long b) {
        glRectf(memGetShort(a), memGetShort(a + 2), memGetShort(b), memGetShort(b + 2));
    }

    public static void nglInterleavedArrays(int format, int stride, long pointer) {
        int texture = 0, color = 0, vertex = 3;
        boolean normal = false, bytes = false;
        switch (format) {
            case GL11.GL_V2F -> vertex = 2;
            case GL11.GL_V3F -> {
            }
            case GL11.GL_C4UB_V2F -> {
                bytes = true;
                color = 4;
                vertex = 2;
            }
            case GL11.GL_C4UB_V3F -> {
                bytes = true;
                color = 4;
            }
            case GL11.GL_C3F_V3F -> color = 3;
            case GL11.GL_N3F_V3F -> normal = true;
            case GL11.GL_C4F_N3F_V3F -> {
                color = 4;
                normal = true;
            }
            case GL11.GL_T2F_V3F -> texture = 2;
            case GL11.GL_T4F_V4F -> texture = vertex = 4;
            case GL11.GL_T2F_C4UB_V3F -> {
                texture = 2;
                color = 4;
                bytes = true;
            }
            case GL11.GL_T2F_C3F_V3F -> {
                texture = 2;
                color = 3;
            }
            case GL11.GL_T2F_N3F_V3F -> {
                texture = 2;
                normal = true;
            }
            case GL11.GL_T2F_C4F_N3F_V3F -> {
                texture = 2;
                color = 4;
                normal = true;
            }
            case GL11.GL_T4F_C4F_N3F_V4F -> {
                texture = color = vertex = 4;
                normal = true;
            }
            default -> {
                GlFixed.error(GL11C.GL_INVALID_ENUM);
                return;
            }
        }
        long colorAt = pointer + texture * 4L;
        long normalAt = colorAt + (bytes ? 4 : color * 4L);
        long vertexAt = normalAt + (normal ? 12 : 0);
        int step = stride != 0 ? stride : (int) (vertexAt - pointer) + vertex * 4;
        GlArrays.enable(Attr.TEXCOORD0 + GlState.clientActiveTexture, texture != 0);
        GlArrays.enable(Attr.COLOR, color != 0);
        GlArrays.enable(Attr.NORMAL, normal);
        GlArrays.enable(Attr.VERTEX, true);
        if (texture != 0) GlArrays.nglTexCoordPointer(texture, GL11C.GL_FLOAT, step, pointer);
        if (color != 0) GlArrays.nglColorPointer(color, bytes ? GL11C.GL_UNSIGNED_BYTE : GL11C.GL_FLOAT, step, colorAt);
        if (normal) GlArrays.nglNormalPointer(GL11C.GL_FLOAT, step, normalAt);
        GlArrays.nglVertexPointer(vertex, GL11C.GL_FLOAT, step, vertexAt);
    }

    public static void glVertex2s(short x, short y) {
        vertex(x, y, 0f, 1f);
    }

    public static void nglVertex2sv(long p) {
        vertex(memGetShort(p), memGetShort(p + 2), 0f, 1f);
    }

    public static void glVertex2i(int x, int y) {
        vertex(x, y, 0f, 1f);
    }

    public static void nglVertex2iv(long p) {
        vertex(memGetInt(p), memGetInt(p + 4), 0f, 1f);
    }

    public static void glVertex2f(float x, float y) {
        vertex(x, y, 0f, 1f);
    }

    public static void nglVertex2fv(long p) {
        vertex(memGetFloat(p), memGetFloat(p + 4), 0f, 1f);
    }

    public static void glVertex2d(double x, double y) {
        vertex((float) x, (float) y, 0f, 1f);
    }

    public static void nglVertex2dv(long p) {
        vertex((float) memGetDouble(p), (float) memGetDouble(p + 8), 0f, 1f);
    }

    public static void glVertex3s(short x, short y, short z) {
        vertex(x, y, z, 1f);
    }

    public static void nglVertex3sv(long p) {
        vertex(memGetShort(p), memGetShort(p + 2), memGetShort(p + 4), 1f);
    }

    public static void glVertex3i(int x, int y, int z) {
        vertex(x, y, z, 1f);
    }

    public static void nglVertex3iv(long p) {
        vertex(memGetInt(p), memGetInt(p + 4), memGetInt(p + 8), 1f);
    }

    public static void glVertex3f(float x, float y, float z) {
        vertex(x, y, z, 1f);
    }

    public static void nglVertex3fv(long p) {
        vertex(memGetFloat(p), memGetFloat(p + 4), memGetFloat(p + 8), 1f);
    }

    public static void glVertex3d(double x, double y, double z) {
        vertex((float) x, (float) y, (float) z, 1f);
    }

    public static void nglVertex3dv(long p) {
        vertex((float) memGetDouble(p), (float) memGetDouble(p + 8), (float) memGetDouble(p + 16), 1f);
    }

    public static void glVertex4s(short x, short y, short z, short w) {
        vertex(x, y, z, w);
    }

    public static void nglVertex4sv(long p) {
        vertex(memGetShort(p), memGetShort(p + 2), memGetShort(p + 4), memGetShort(p + 6));
    }

    public static void glVertex4i(int x, int y, int z, int w) {
        vertex(x, y, z, w);
    }

    public static void nglVertex4iv(long p) {
        vertex(memGetInt(p), memGetInt(p + 4), memGetInt(p + 8), memGetInt(p + 12));
    }

    public static void glVertex4f(float x, float y, float z, float w) {
        vertex(x, y, z, w);
    }

    public static void nglVertex4fv(long p) {
        vertex(memGetFloat(p), memGetFloat(p + 4), memGetFloat(p + 8), memGetFloat(p + 12));
    }

    public static void glVertex4d(double x, double y, double z, double w) {
        vertex((float) x, (float) y, (float) z, (float) w);
    }

    public static void nglVertex4dv(long p) {
        vertex((float) memGetDouble(p), (float) memGetDouble(p + 8), (float) memGetDouble(p + 16), (float) memGetDouble(p + 24));
    }

    public static void glVertexP2ui(int type, int v) {
        vertex(GlCurrent.packed(type, v, 0, false), GlCurrent.packed(type, v, 1, false), 0f, 1f);
    }

    public static void nglVertexP2uiv(int type, long p) {
        glVertexP2ui(type, memGetInt(p));
    }

    public static void glVertexP3ui(int type, int v) {
        vertex(GlCurrent.packed(type, v, 0, false), GlCurrent.packed(type, v, 1, false), GlCurrent.packed(type, v, 2, false), 1f);
    }

    public static void nglVertexP3uiv(int type, long p) {
        glVertexP3ui(type, memGetInt(p));
    }

    public static void glVertexP4ui(int type, int v) {
        vertex(GlCurrent.packed(type, v, 0, false), GlCurrent.packed(type, v, 1, false), GlCurrent.packed(type, v, 2, false), GlCurrent.packed(type, v, 3, false));
    }

    public static void nglVertexP4uiv(int type, long p) {
        glVertexP4ui(type, memGetInt(p));
    }
}
