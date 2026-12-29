package net.nostalgica.celeritas.vulkan.vk;

import java.util.ArrayDeque;
import org.lwjgl.util.vma.Vma;

/**
 * Streaming memory for data used by the submission being recorded: vertices, indices, uniforms, texture staging.
 * Persistently mapped, usable as vertex, index, uniform, texel, storage, indirect and transfer source buffer.
 */
public final class Ring {
    private static final long BLOCK = 8L << 20;
    /** Free blocks kept beyond this are returned to the driver. */
    private static final int KEEP = 12;

    private record Block(long buffer, long allocation, long address, long size) {
    }

    private static final ArrayDeque<Block> FREE = new ArrayDeque<>();

    /** Where the last {@link #alloc} landed. */
    public static long buffer;
    public static long offset;

    private static Block current;
    private static long address;
    private static long position;
    private static long limit;

    private Ring() {
    }

    static void init() {
        nextBlock();
    }

    /** Returns the host address and sets {@link #buffer} and {@link #offset}. Valid until this submission completes. */
    public static long alloc(long size, int alignment) {
        long start = position + alignment - 1 & -alignment;
        if (start + size > limit) return allocSlow(size);
        position = start + size;
        buffer = current.buffer;
        offset = start;
        return address + start;
    }

    /** Where the next allocation starts at the earliest. */
    public static long position() {
        return position;
    }

    /** Continues the last allocation at {@code end}, which may lie before {@link #position()}. Returns the host address, or 0 when it can't. */
    public static long extend(long buffer, long end, long size) {
        if (buffer != current.buffer || end + size > limit) return 0;
        position = Math.max(position, end + size);
        return address + end;
    }

    private static long allocSlow(long size) {
        if (size > BLOCK / 2) {
            Memory.createStreamBuffer(size);
            long mapped = Memory.mapped;
            buffer = Memory.handle;
            offset = 0;
            Memory.destroyBuffer(Memory.handle, Memory.allocation);
            return mapped;
        }
        Block full = current;
        Frames.defer(() -> recycle(full));
        nextBlock();
        return alloc(size, 1);
    }

    private static void recycle(Block block) {
        if (FREE.size() >= KEEP) BackgroundDestroyer.add(() -> Vma.vmaDestroyBuffer(Vk.vma, block.buffer, block.allocation));
        else FREE.push(block);
    }

    private static void nextBlock() {
        Block next = FREE.poll();
        if (next == null) {
            Memory.createStreamBuffer(BLOCK);
            next = new Block(Memory.handle, Memory.allocation, Memory.mapped, BLOCK);
        }
        current = next;
        address = next.address;
        position = 0;
        limit = next.size;
    }

    static void destroy() {
        FREE.push(current);
        for (Block block : FREE) Vma.vmaDestroyBuffer(Vk.vma, block.buffer, block.allocation);
        FREE.clear();
        current = null;
    }
}
