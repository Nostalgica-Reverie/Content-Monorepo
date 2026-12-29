package net.nostalgica.reveritas.vulkan.gl;

import static org.lwjgl.system.MemoryUtil.memCopy;
import static org.lwjgl.system.MemoryUtil.memGetByte;
import static org.lwjgl.system.MemoryUtil.memGetDouble;
import static org.lwjgl.system.MemoryUtil.memGetFloat;
import static org.lwjgl.system.MemoryUtil.memGetInt;
import static org.lwjgl.system.MemoryUtil.memGetShort;
import static org.lwjgl.system.MemoryUtil.memPutByte;
import static org.lwjgl.system.MemoryUtil.memPutFloat;
import static org.lwjgl.system.MemoryUtil.memPutInt;
import static org.lwjgl.system.MemoryUtil.memPutShort;

import java.nio.LongBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import org.lwjgl.PointerBuffer;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL31C;
import org.lwjgl.opengl.GL33C;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.vma.Vma;
import org.lwjgl.util.vma.VmaVirtualAllocationCreateInfo;
import org.lwjgl.util.vma.VmaVirtualBlockCreateInfo;
import net.nostalgica.reveritas.vulkan.vk.Frames;
import net.nostalgica.reveritas.vulkan.vk.Vk;

/** Interned interleaved vertex layout for immediate mode and display lists, with the pages that hold list vertices. */
final class VertexLayout {
    private static final long MIN_PAGE = 256L << 10, MAX_PAGE = 4L << 20;
    private static final ArrayList<VertexLayout> ALL = new ArrayList<>();
    /** glVertex3f and nothing else. */
    static final VertexLayout POSITION = floats(new int[Attr.COUNT], Attr.VERTEX, 3);

    /** Per source, 0 = absent: size, type << 3, normalized << 20, integer << 21. */
    final int[] formats;
    final int[] offsets = new int[Attr.COUNT];
    final int enabled;
    final int stride;

    private final VertexLayout[] wider = new VertexLayout[Attr.COUNT * 5];
    private GlVertexArray clientArray;
    private long clientAddress;
    private final ArrayList<Page> pages = new ArrayList<>();

    /** Vertices of one layout start at multiples of its stride, so lists in a page differ only in the first vertex. */
    record Page(VertexLayout layout, GlBuffer buffer, GlVertexArray array, long block) {
    }

    /** A recorded draw. */
    static final class Draw implements Runnable {
        final Page page;
        final long allocation;
        final GlVertexArray array;
        final int mode, first, count;

        Draw(Page page, long allocation, int mode, int first, int count) {
            this.page = page;
            this.allocation = allocation;
            this.array = page.array;
            this.mode = mode;
            this.first = first;
            this.count = count;
        }

        @Override
        public void run() {
            GlDraw.arrays(array, mode, first, count, 1, 0);
        }

        void free() {
            Frames.defer(() -> {
                Vma.vmaVirtualFree(page.block, allocation);
                ArrayList<Page> pages = page.layout.pages;
                if (pages.size() > 1 && Vma.vmaIsVirtualBlockEmpty(page.block)) {
                    pages.remove(page);
                    Vma.vmaDestroyVirtualBlock(page.block);
                    GlBuffers.destroy(page.buffer);
                }
            });
        }
    }

    private VertexLayout(int[] formats) {
        this.formats = formats;
        int mask = 0, at = 0;
        for (int source = 0; source < Attr.COUNT; source++) {
            if (formats[source] == 0) continue;
            mask |= 1 << source;
            offsets[source] = at;
            at += bytes(formats[source]) + 3 & -4;
        }
        enabled = mask;
        stride = at;
    }

    private static VertexLayout of(int[] formats) {
        for (VertexLayout layout : ALL) if (Arrays.equals(layout.formats, formats)) return layout;
        VertexLayout created = new VertexLayout(formats);
        ALL.add(created);
        return created;
    }

    private static VertexLayout floats(int[] base, int source, int size) {
        int[] formats = base.clone();
        formats[source] = format(size, GL11C.GL_FLOAT, false, false);
        return of(formats);
    }

    /** This layout with {@code size} floats for {@code source}. */
    VertexLayout with(int source, int size) {
        int slot = source * 5 + size;
        VertexLayout next = wider[slot];
        return next != null ? next : (wider[slot] = floats(formats, source, size));
    }

    private static int format(int size, int type, boolean normalized, boolean integer) {
        return size | type << 3 | (normalized ? 1 << 20 : 0) | (integer ? 1 << 21 : 0);
    }

    int size(int source) {
        return formats[source] & 7;
    }

    private static int type(int format) {
        return format >> 3 & 0xFFFF;
    }

    private static int bytes(int format) {
        return GlArrays.elementSize(format & 7, type(format));
    }

    private GlVertexArray array(GlBuffer buffer, long address) {
        GlVertexArray array = new GlVertexArray(0);
        array.enabled = enabled;
        for (int source = 0; source < Attr.COUNT; source++) {
            int format = formats[source];
            if (format == 0) continue;
            array.size[source] = format & 7;
            array.type[source] = type(format);
            array.normalized[source] = (format & 1 << 20) != 0;
            array.integer[source] = (format & 1 << 21) != 0;
            array.stride[source] = stride;
            array.buffer[source] = buffer;
            array.pointer[source] = address + offsets[source];
        }
        return array;
    }

    /** Vertex array for client memory at {@code address}. */
    GlVertexArray client(long address) {
        if (clientArray == null || clientAddress != address) {
            clientArray = array(null, address);
            clientAddress = address;
        }
        return clientArray;
    }

    /** Layout for a copy of the enabled arrays: the same types, except where the GPU could not fetch them. */
    static VertexLayout copyOf(GlVertexArray vertices) {
        int[] formats = new int[Attr.COUNT];
        for (int left = vertices.enabled; left != 0; left &= left - 1) {
            int source = Integer.numberOfTrailingZeros(left);
            int type = vertices.type[source];
            int size = vertices.size[source] == GL12C.GL_BGRA ? 4 : vertices.size[source];
            boolean normalized = vertices.normalized[source], integer = vertices.integer[source];
            // Three small components are rarely fetchable, four always are.
            boolean small = type != GL11C.GL_FLOAT && type != GL11C.GL_INT && type != GL11C.GL_UNSIGNED_INT && type != GL11C.GL_DOUBLE;
            if (size == 3 && small) size = 4;
            boolean fetchable = Pipelines.attributeFormat(size, type, normalized, !integer ? 0 : type == GL11C.GL_BYTE || type == GL11C.GL_SHORT || type == GL11C.GL_INT ? 1 : 2) != 0;
            formats[source] = fetchable ? format(size, type, normalized, integer) : format(size, GL11C.GL_FLOAT, false, false);
        }
        return of(formats);
    }

    /** Address of element 0 of an array on the CPU. */
    static long data(GlVertexArray vertices, int source) {
        GlBuffer buffer = vertices.buffer[source];
        return buffer == null ? vertices.pointer[source] : GlBuffers.readable(buffer) + vertices.pointer[source];
    }

    /** Copies vertices into this layout. With {@code indexType} 0 they are consecutive, else looked up in {@code indices}. */
    void copy(GlVertexArray vertices, int first, int count, int indexType, long indices, long target) {
        for (int left = enabled; left != 0; left &= left - 1) {
            int source = Integer.numberOfTrailingZeros(left);
            int format = formats[source], type = type(format), size = format & 7;
            int fromType = vertices.type[source], fromSize = vertices.size[source], fromStride = vertices.stride[source];
            boolean normalized = vertices.normalized[source];
            boolean same = fromType == type && fromSize == size;
            int bytes = bytes(format);
            long from = data(vertices, source);
            long to = target + offsets[source];
            for (int i = 0; i < count; i++, to += stride) {
                long element = from + (long) (indexType == 0 ? first + i : index(indices, indexType, i)) * fromStride;
                if (same) {
                    if (bytes == 12) {
                        memPutInt(to, memGetInt(element));
                        memPutInt(to + 4, memGetInt(element + 4));
                        memPutInt(to + 8, memGetInt(element + 8));
                    } else {
                        memCopy(element, to, bytes);
                    }
                } else if (type == GL11C.GL_FLOAT) {
                    for (int c = 0; c < size; c++) memPutFloat(to + c * 4L, component(element, fromSize, fromType, normalized, c));
                } else {
                    widen(element, fromSize, type, normalized, to);
                }
            }
        }
    }

    /** BGRA bytes to RGBA, or three small components to four. */
    private static void widen(long from, int size, int type, boolean normalized, long to) {
        if (size == GL12C.GL_BGRA) {
            memPutByte(to, memGetByte(from + 2));
            memPutByte(to + 1, memGetByte(from + 1));
            memPutByte(to + 2, memGetByte(from));
            memPutByte(to + 3, memGetByte(from + 3));
            return;
        }
        if (type == GL11C.GL_BYTE || type == GL11C.GL_UNSIGNED_BYTE) {
            for (int c = 0; c < 3; c++) memPutByte(to + c, memGetByte(from + c));
            memPutByte(to + 3, (byte) (!normalized ? 1 : type == GL11C.GL_BYTE ? 127 : 255));
            return;
        }
        for (int c = 0; c < 3; c++) memPutShort(to + c * 2L, memGetShort(from + c * 2L));
        int one = type == GL30C.GL_HALF_FLOAT ? 0x3C00 : !normalized ? 1 : type == GL11C.GL_SHORT ? 32767 : 65535;
        memPutShort(to + 6, (short) one);
    }

    private static int index(long indices, int type, int i) {
        return switch (type) {
            case GL11C.GL_UNSIGNED_BYTE -> memGetByte(indices + i) & 0xFF;
            case GL11C.GL_UNSIGNED_SHORT -> memGetShort(indices + i * 2L) & 0xFFFF;
            default -> memGetInt(indices + i * 4L);
        };
    }

    /** Component {@code c} of an array element as GL converts it to float. */
    static float component(long element, int size, int type, boolean normalized, int c) {
        if (size == GL12C.GL_BGRA) return GlCurrent.unorm8(memGetByte(element + (c == 3 ? 3 : 2 - c)));
        if (c >= size) return c == 3 ? 1f : 0f;
        return switch (type) {
            case GL11C.GL_FLOAT -> memGetFloat(element + c * 4L);
            case GL11C.GL_DOUBLE -> (float) memGetDouble(element + c * 8L);
            case GL30C.GL_HALF_FLOAT -> Float.float16ToFloat(memGetShort(element + c * 2L));
            case GL11C.GL_BYTE -> normalized ? GlCurrent.snorm8(memGetByte(element + c)) : memGetByte(element + c);
            case GL11C.GL_UNSIGNED_BYTE -> normalized ? GlCurrent.unorm8(memGetByte(element + c)) : memGetByte(element + c) & 0xFF;
            case GL11C.GL_SHORT -> normalized ? GlCurrent.snorm16(memGetShort(element + c * 2L)) : memGetShort(element + c * 2L);
            case GL11C.GL_UNSIGNED_SHORT -> normalized ? GlCurrent.unorm16(memGetShort(element + c * 2L)) : memGetShort(element + c * 2L) & 0xFFFF;
            case GL11C.GL_INT -> normalized ? GlCurrent.snorm32(memGetInt(element + c * 4L)) : memGetInt(element + c * 4L);
            case GL11C.GL_UNSIGNED_INT -> normalized ? GlCurrent.unorm32(memGetInt(element + c * 4L)) : memGetInt(element + c * 4L) & 0xFFFFFFFFL;
            case GL12C.GL_UNSIGNED_INT_2_10_10_10_REV, GL33C.GL_INT_2_10_10_10_REV -> GlCurrent.packed(type, memGetInt(element), c, normalized);
            default -> 0f;
        };
    }

    /** Copies {@code count} vertices at {@code data} into a page. */
    Draw store(int mode, int count, long data) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            PointerBuffer allocation = stack.mallocPointer(1);
            LongBuffer first = stack.mallocLong(1);
            VmaVirtualAllocationCreateInfo request = VmaVirtualAllocationCreateInfo.calloc(stack).size(count);
            Page page = null;
            for (int i = pages.size() - 1; i >= 0 && page == null; i--) {
                if (Vma.vmaVirtualAllocate(pages.get(i).block, request, allocation, first) == 0) page = pages.get(i);
            }
            if (page == null) {
                long capacity = Math.max(count, Math.min(MAX_PAGE, MIN_PAGE << Math.min(pages.size() * 2, 8)) / stride);
                PointerBuffer block = stack.mallocPointer(1);
                Vk.check(Vma.vmaCreateVirtualBlock(VmaVirtualBlockCreateInfo.calloc(stack).size(capacity), block), "create a display list page");
                GlBuffer buffer = GlBuffers.createStatic(0, capacity * stride);
                page = new Page(this, buffer, array(buffer, 0), block.get(0));
                pages.add(page);
                Vk.check(Vma.vmaVirtualAllocate(page.block, request, allocation, first), "place display list vertices");
            }
            write(page.buffer, first.get(0) * stride, (long) count * stride, data);
            return new Draw(page, allocation.get(0), mode, (int) first.get(0), count);
        }
    }

    private static void write(GlBuffer page, long offset, long size, long data) {
        GlBuffer bound = GlState.copyWriteBuffer;
        long lastUsed = page.lastUsed;
        // Ranges are only reused once the GPU is done with them, so draws from other parts of the page do not matter.
        page.lastUsed = 0;
        GlState.copyWriteBuffer = page;
        GlBuffers.nglBufferSubData(GL31C.GL_COPY_WRITE_BUFFER, offset, size, data);
        GlState.copyWriteBuffer = bound;
        page.lastUsed = lastUsed;
    }
}
