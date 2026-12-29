package net.nostalgica.reveritas.vulkan;

import static org.lwjgl.system.MemoryUtil.NULL;
import static org.lwjgl.system.MemoryUtil.memAddress;
import static org.lwjgl.system.MemoryUtil.memByteBuffer;
import static org.lwjgl.system.MemoryUtil.memGetInt;
import static org.lwjgl.system.MemoryUtil.memUTF8;

import java.nio.ByteBuffer;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import net.nostalgica.reveritas.vulkan.gl.GlBuffers;
import net.nostalgica.reveritas.vulkan.gl.GlPrograms;

/** The LWJGL 2 natives whose arguments or results differ from the C functions. */
public final class LwjglTwo {
    private LwjglTwo() {
    }

    public static String text(long address) {
        return address == NULL ? null : memUTF8(address);
    }

    public static ByteBuffer nglMapBuffer(int target, int access, long size, ByteBuffer old) {
        return mapped(GlBuffers.nglMapBuffer(target, access), size, old);
    }

    public static ByteBuffer nglMapBufferRange(int target, long offset, long length, int access, ByteBuffer old) {
        return mapped(GlBuffers.nglMapBufferRange(target, offset, length, access), length, old);
    }

    private static ByteBuffer mapped(long address, long size, ByteBuffer old) {
        if (address == NULL) return null;
        return old != null && old.capacity() == size && memAddress(old, 0) == address ? old : memByteBuffer(address, (int) size);
    }

    public static void nglShaderSource(int shader, int count, long string, int length) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            GlPrograms.nglShaderSource(shader, 1, memAddress(stack.pointers(string)), memAddress(stack.ints(length)));
        }
    }

    /** LWJGL 2 passes several sources as one block of text. */
    public static void nglShaderSource3(int shader, int count, long strings, long lengths) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            PointerBuffer starts = stack.mallocPointer(count);
            long next = strings;
            for (int i = 0; i < count; i++) {
                starts.put(i, next);
                next += memGetInt(lengths + 4L * i);
            }
            GlPrograms.nglShaderSource(shader, count, memAddress(starts), lengths);
        }
    }
}
