package net.nostalgica.reveritas.vulkan.vk;

import java.util.ArrayDeque;
import org.lwjgl.util.vma.Vma;

public final class Ring {
    private static final long BLOCK = 8L << 20;
    private static final int KEEP = 12;

    private record Block(long buffer, long allocation, long address, long size) {
    }

    private static final ArrayDeque<Block> FREE = new ArrayDeque<>();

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

    public static long alloc(long size, int alignment) {
        long start = position + alignment - 1 & -alignment;
        if (start + size > limit) return allocSlow(size);
        position = start + size;
        buffer = current.buffer;
        offset = start;
        return address + start;
    }

    public static long position() {
        return position;
    }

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
