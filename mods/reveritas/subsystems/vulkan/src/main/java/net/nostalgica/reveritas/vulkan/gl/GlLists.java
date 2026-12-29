package net.nostalgica.reveritas.vulkan.gl;

import static org.lwjgl.system.MemoryUtil.memCopy;
import static org.lwjgl.system.MemoryUtil.memGetByte;
import static org.lwjgl.system.MemoryUtil.memGetFloat;
import static org.lwjgl.system.MemoryUtil.memGetInt;
import static org.lwjgl.system.MemoryUtil.memGetShort;
import static org.lwjgl.system.MemoryUtil.nmemAllocChecked;
import static org.lwjgl.system.MemoryUtil.nmemReallocChecked;

import java.util.ArrayList;
import java.util.Arrays;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL11C;

/** Display lists. */
public final class GlLists {
    /** True between glNewList and glEndList, false while a list is being played back. */
    public static boolean recording;
    /** Recording with GL_COMPILE: calls must leave the GL state alone. */
    static boolean compileOnly;

    private static final int MAX_NESTING = 64;
    private static final Runnable[] EMPTY = {};

    /** Calls per name, null = no such list. */
    private static Runnable[][] table = new Runnable[256][];
    private static int firstFree = 1;
    private static int nesting;
    static int listBase;

    static int name;
    private static final ArrayList<Runnable> CALLS = new ArrayList<>();

    // Vertices of the draw being merged.
    private static VertexLayout pendingLayout;
    private static int pendingMode, pendingCount;
    private static long pending = nmemAllocChecked(1 << 16), pendingCapacity = 1 << 16;

    private GlLists() {
    }

    /**
     * Adds a call to the list being recorded. Returns true when the caller must not execute it now, which with
     * GL_COMPILE_AND_EXECUTE is because it already ran here.
     * Listable entry points start with {@code if (GlLists.recording && GlLists.add(() -> glFoo(a, b))) return;}
     */
    public static boolean add(Runnable call) {
        if (!recording) return false;
        flush();
        CALLS.add(call);
        if (!compileOnly) {
            recording = false;
            try {
                call.run();
            } finally {
                recording = true;
            }
        }
        return true;
    }

    public static int glGenLists(int range) {
        if (range <= 0) {
            if (range < 0) GlFixed.error(GL11C.GL_INVALID_VALUE);
            return 0;
        }
        int start = firstFree;
        for (int i = start; i < start + range; i++) if (i < table.length && table[i] != null) start = i + 1;
        reserve(start + range);
        Arrays.fill(table, start, start + range, EMPTY);
        if (start == firstFree) firstFree += range;
        return start;
    }

    private static void reserve(int size) {
        if (size > table.length) table = Arrays.copyOf(table, Math.max(size, table.length * 2));
    }

    public static void glDeleteLists(int first, int range) {
        if (range < 0) {
            GlFixed.error(GL11C.GL_INVALID_VALUE);
            return;
        }
        int end = (int) Math.min((long) first + range, table.length);
        for (int i = Math.max(first, 1); i < end; i++) {
            if (table[i] == null) continue;
            free(table[i]);
            table[i] = null;
            firstFree = Math.min(firstFree, i);
        }
    }

    private static void free(Runnable[] calls) {
        for (Runnable call : calls) if (call instanceof VertexLayout.Draw draw) draw.free();
    }

    public static boolean glIsList(int list) {
        return list > 0 && list < table.length && table[list] != null;
    }

    public static void glNewList(int list, int mode) {
        if (recording || GlImmediate.active) {
            GlFixed.error(GL11C.GL_INVALID_OPERATION);
        } else if (list <= 0) {
            GlFixed.error(GL11C.GL_INVALID_VALUE);
        } else if (mode != GL11.GL_COMPILE && mode != GL11.GL_COMPILE_AND_EXECUTE) {
            GlFixed.error(GL11C.GL_INVALID_ENUM);
        } else {
            name = list;
            recording = true;
            compileOnly = mode == GL11.GL_COMPILE;
        }
    }

    public static void glEndList() {
        if (!recording || GlImmediate.active) {
            GlFixed.error(GL11C.GL_INVALID_OPERATION);
            return;
        }
        flush();
        recording = compileOnly = false;
        reserve(name + 1);
        if (table[name] != null) free(table[name]);
        table[name] = CALLS.toArray(EMPTY);
        CALLS.clear();
        name = 0;
    }

    public static void glCallList(int list) {
        if (recording && add(() -> glCallList(list))) return;
        if (list <= 0 || list >= table.length) return;
        Runnable[] calls = table[list];
        if (calls == null) return;
        if (calls.length == 1 && calls[0] instanceof VertexLayout.Draw draw) {
            draw.run();
            return;
        }
        if (nesting >= MAX_NESTING) return;
        nesting++;
        try {
            for (Runnable call : calls) call.run();
        } finally {
            nesting--;
        }
    }

    public static void nglCallLists(int count, int type, long lists) {
        if (count < 0) {
            GlFixed.error(GL11C.GL_INVALID_VALUE);
            return;
        }
        if (recording) {
            int[] names = new int[count];
            for (int i = 0; i < count; i++) names[i] = listName(type, lists, i);
            add(() -> {
                int base = listBase;
                for (int list : names) glCallList(base + list);
            });
            return;
        }
        int base = listBase;
        for (int i = 0; i < count; i++) glCallList(base + listName(type, lists, i));
    }

    private static int listName(int type, long lists, int i) {
        return switch (type) {
            case GL11C.GL_BYTE -> memGetByte(lists + i);
            case GL11C.GL_UNSIGNED_BYTE -> memGetByte(lists + i) & 0xFF;
            case GL11C.GL_SHORT -> memGetShort(lists + i * 2L);
            case GL11C.GL_UNSIGNED_SHORT -> memGetShort(lists + i * 2L) & 0xFFFF;
            case GL11C.GL_INT, GL11C.GL_UNSIGNED_INT -> memGetInt(lists + i * 4L);
            case GL11C.GL_FLOAT -> (int) memGetFloat(lists + i * 4L);
            case GL11.GL_2_BYTES -> bigEndian(lists, i, 2);
            case GL11.GL_3_BYTES -> bigEndian(lists, i, 3);
            case GL11.GL_4_BYTES -> bigEndian(lists, i, 4);
            default -> {
                GlFixed.error(GL11C.GL_INVALID_ENUM);
                yield -1;
            }
        };
    }

    private static int bigEndian(long lists, int i, int bytes) {
        int value = 0;
        for (int b = 0; b < bytes; b++) value = value << 8 | memGetByte(lists + (long) i * bytes + b) & 0xFF;
        return value;
    }

    public static void glListBase(int base) {
        if (recording && add(() -> glListBase(base))) return;
        listBase = base;
    }

    /** Records glDrawArrays. True = consumed, false = the caller also has to draw. */
    public static boolean recordArrays(GlVertexArray vertices, int mode, int first, int count) {
        return recordCopy(vertices, mode, first, count, 0, 0);
    }

    /** Records glDrawElements, resolving the indices. True = consumed, false = the caller also has to draw. */
    public static boolean recordElements(GlVertexArray vertices, int mode, int count, int type, long indices) {
        long address = vertices.elementBuffer == null ? indices : GlBuffers.readable(vertices.elementBuffer) + indices;
        return recordCopy(vertices, mode, 0, count, type, address);
    }

    private static boolean recordCopy(GlVertexArray vertices, int mode, int first, int count, int indexType, long indices) {
        int complete = GlImmediate.complete(mode, count);
        if (complete > 0 && (vertices.enabled & (1 << Attr.VERTEX | 1)) != 0) {
            VertexLayout layout = VertexLayout.copyOf(vertices);
            layout.copy(vertices, first, complete, indexType, indices, space(layout, mode, complete));
        }
        return compileOnly;
    }

    /** Records vertices that already have their layout. */
    static void record(VertexLayout layout, int mode, int count, long data) {
        if (count > 0) memCopy(data, space(layout, mode, count), (long) count * layout.stride);
    }

    /** Address for {@code count} more vertices. Vanilla draws every quad of a model on its own, so equal draws merge. */
    private static long space(VertexLayout layout, int mode, int count) {
        boolean merges = mode == GL11C.GL_POINTS || mode == GL11C.GL_LINES || mode == GL11C.GL_TRIANGLES || mode == GL11.GL_QUADS;
        if (layout != pendingLayout || mode != pendingMode || !merges) flush();
        pendingLayout = layout;
        pendingMode = mode;
        long used = (long) pendingCount * layout.stride, needed = used + (long) count * layout.stride;
        if (needed > pendingCapacity) {
            pendingCapacity = Math.max(needed, pendingCapacity * 2);
            pending = nmemReallocChecked(pending, pendingCapacity);
        }
        pendingCount += count;
        return pending + used;
    }

    private static void flush() {
        if (pendingCount == 0) return;
        CALLS.add(pendingLayout.store(pendingMode, pendingCount, pending));
        pendingCount = 0;
        pendingLayout = null;
    }
}
