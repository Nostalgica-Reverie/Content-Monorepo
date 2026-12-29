package net.nostalgica.reveritas.vulkan.gl;

import static org.lwjgl.system.MemoryUtil.memCopy;
import static org.lwjgl.system.MemoryUtil.memGetInt;
import static org.lwjgl.system.MemoryUtil.memPutAddress;
import static org.lwjgl.system.MemoryUtil.memPutInt;
import static org.lwjgl.system.MemoryUtil.memPutLong;
import static org.lwjgl.system.MemoryUtil.nmemAlloc;
import static org.lwjgl.system.MemoryUtil.nmemFree;

import java.util.ArrayDeque;
import java.util.Arrays;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL21C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL31C;
import org.lwjgl.opengl.GL40C;
import org.lwjgl.opengl.GL43C;
import org.lwjgl.opengl.GL44C;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VK12;
import org.lwjgl.vulkan.VkBufferCopy;
import org.lwjgl.vulkan.VkCommandBuffer;
import net.nostalgica.reveritas.vulkan.vk.Frames;
import net.nostalgica.reveritas.vulkan.vk.Memory;
import net.nostalgica.reveritas.vulkan.vk.Ring;
import net.nostalgica.reveritas.vulkan.vk.Vk;

/** Buffer objects. */
public final class GlBuffers {
    private static final int MIN_CLASS = 8;
    private static final int MAX_CLASS = 24;
    /** Bytes of idle host-visible storage kept per size class. */
    private static final long KEEP_BYTES = 16L << 20;

    private record Storage(long buffer, long allocation, long mapped, long size) {
    }

    // Java can't create arrays of a generic type
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static final ArrayDeque<Storage>[] POOL = new ArrayDeque[MAX_CLASS + 1];

    private static GlBuffer[] table = new GlBuffer[256];
    private static final ArrayDeque<Integer> FREE_NAMES = new ArrayDeque<>();
    private static int nextName = 1;
    /** Bumped by each barrier in the upload command buffer. */
    private static long epoch;

    static {
        for (int i = MIN_CLASS; i <= MAX_CLASS; i++) POOL[i] = new ArrayDeque<>();
    }

    private GlBuffers() {
    }

    public static GlBuffer get(int name) {
        return name > 0 && name < table.length ? table[name] : null;
    }

    private static int newName() {
        Integer reused = FREE_NAMES.poll();
        return reused != null ? reused : nextName++;
    }

    private static GlBuffer getOrCreate(int name) {
        if (name == 0) return null;
        if (name >= table.length) table = Arrays.copyOf(table, Math.max(name + 1, table.length * 2));
        GlBuffer buffer = table[name];
        if (buffer == null) {
            buffer = table[name] = new GlBuffer(name);
            // Compat GL lets callers invent names.
            if (name >= nextName) nextName = name + 1;
        }
        return buffer;
    }

    /** Unnamed device buffer filled with a copy of {@code size} bytes at {@code address}, for display lists. */
    public static GlBuffer createStatic(long address, long size) {
        GlBuffer buffer = new GlBuffer(0);
        buffer.usage = GL15C.GL_STATIC_DRAW;
        data(buffer, size, address, GL15C.GL_STATIC_DRAW);
        return buffer;
    }

    /** Frees the storage once the GPU is done with it. */
    public static void destroy(GlBuffer buffer) {
        release(buffer);
        buffer.size = 0;
    }

    private static void attach(GlBuffer buffer, long size, boolean host, boolean cached) {
        int sizeClass = Math.max(MIN_CLASS, 64 - Long.numberOfLeadingZeros(Math.max(size, 1) - 1));
        if (host && !cached && sizeClass <= MAX_CLASS) {
            Storage storage = POOL[sizeClass].poll();
            if (storage == null) {
                long capacity = 1L << sizeClass;
                Memory.createBuffer(capacity, true, false);
                storage = new Storage(Memory.handle, Memory.allocation, Memory.mapped, capacity);
            }
            buffer.vkBuffer = storage.buffer;
            buffer.allocation = storage.allocation;
            buffer.mapped = storage.mapped;
            buffer.capacity = storage.size;
        } else {
            Memory.createBuffer(size, host, cached);
            buffer.vkBuffer = Memory.handle;
            buffer.allocation = Memory.allocation;
            buffer.mapped = Memory.mapped;
            buffer.capacity = Math.max(size, 4);
        }
        buffer.hostCached = cached;
        buffer.offset = 0;
        buffer.lastUsed = buffer.uploadSerial = buffer.gpuWritten = 0;
        buffer.uploadEpoch = -1;
        moved(buffer);
    }

    private static void moved(GlBuffer buffer) {
        buffer.version++;
        GlState.dirty |= Dirty.VERTEX | Dirty.DESCRIPTORS;
    }

    private static void release(GlBuffer buffer) {
        if (buffer.allocation == 0) return;
        long size = buffer.capacity;
        boolean pooled = buffer.mapped != 0 && !buffer.hostCached && Long.bitCount(size) == 1 && size >= 1L << MIN_CLASS && size <= 1L << MAX_CLASS;
        if (!pooled) {
            Memory.destroyBuffer(buffer.vkBuffer, buffer.allocation);
        } else {
            Storage storage = new Storage(buffer.vkBuffer, buffer.allocation, buffer.mapped, size);
            if (busy(buffer)) Frames.defer(() -> recycle(storage));
            else recycle(storage);
        }
        buffer.vkBuffer = buffer.allocation = buffer.mapped = buffer.capacity = 0;
        moved(buffer);
    }

    private static void recycle(Storage storage) {
        ArrayDeque<Storage> pool = POOL[63 - Long.numberOfLeadingZeros(storage.size)];
        if (pool.size() * storage.size >= KEEP_BYTES && pool.size() > 1) Memory.destroyBuffer(storage.buffer, storage.allocation);
        else pool.push(storage);
    }

    /** Whether commands that are not known to be finished touch the storage. */
    private static boolean busy(GlBuffer buffer) {
        long last = Math.max(buffer.lastUsed, buffer.uploadSerial);
        return last >= Frames.serial || last > Frames.completed();
    }

    /** Replaces the storage: the GL way to avoid a stall. */
    static void data(GlBuffer buffer, long size, long data, int usage) {
        buffer.usage = usage;
        boolean host = Vk.unifiedMemory || usage != GL15C.GL_STATIC_DRAW || size <= 4096;
        boolean fits = buffer.allocation != 0 && buffer.capacity >= size && buffer.capacity <= Math.max(size * 4, 1 << MIN_CLASS)
                && buffer.mapped != 0 == host && !buffer.hostCached;
        if (!fits || busy(buffer)) {
            release(buffer);
            attach(buffer, size, host, false);
        } else if (buffer.size != size) {
            moved(buffer);
        }
        buffer.size = size;
        buffer.clientMap = 0;
        if (data != 0 && size > 0) write(buffer, 0, size, data);
    }

    /** Writes bytes so that recorded commands still see the old ones. */
    private static void write(GlBuffer buffer, long offset, long size, long data) {
        if (buffer.mapped != 0) {
            if (!busy(buffer)) {
                memCopy(data, buffer.mapped + offset, size);
                return;
            }
            if (offset == 0 && size == buffer.size && !buffer.immutable) {
                release(buffer);
                attach(buffer, size, true, false);
                memCopy(data, buffer.mapped, size);
                return;
            }
        }
        long staging = Ring.alloc(size, 16);
        memCopy(data, staging, size);
        copy(Ring.buffer, Ring.offset, null, buffer, offset, size);
    }

    /** Buffer to buffer copy, placed before the frame's draws when nothing drew from the destination yet. */
    private static void copy(long source, long sourceOffset, GlBuffer sourceObject, GlBuffer target, long offset, long size) {
        boolean early = target.lastUsed < Frames.serial && target.gpuWritten < Frames.serial
                && (sourceObject == null || sourceObject.gpuWritten < Frames.serial);
        VkCommandBuffer cmd;
        if (early) {
            cmd = Frames.uploadCmd();
            boolean overlaps = target.uploadSerial == Frames.serial && target.uploadEpoch == epoch
                    && offset < target.uploadEnd && offset + size > target.uploadStart;
            boolean readsUpload = sourceObject != null && sourceObject.uploadSerial == Frames.serial && sourceObject.uploadEpoch == epoch;
            if (overlaps || readsUpload) {
                Frames.fullBarrier(cmd);
                epoch++;
            }
            if (target.uploadSerial == Frames.serial && target.uploadEpoch == epoch) {
                target.uploadStart = Math.min(target.uploadStart, offset);
                target.uploadEnd = Math.max(target.uploadEnd, offset + size);
            } else {
                target.uploadStart = offset;
                target.uploadEnd = offset + size;
            }
            target.uploadSerial = Frames.serial;
            target.uploadEpoch = epoch;
            if (sourceObject != null) sourceObject.uploadSerial = Math.max(sourceObject.uploadSerial, Frames.serial);
        } else {
            Passes.end();
            cmd = Frames.cmd;
            Frames.fullBarrier(cmd);
            target.lastUsed = target.gpuWritten = Frames.serial;
            if (sourceObject != null) sourceObject.lastUsed = Frames.serial;
        }
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkBufferCopy.Buffer region = VkBufferCopy.malloc(1, stack);
            region.srcOffset(sourceOffset).dstOffset(target.offset + offset).size(size);
            VK12.vkCmdCopyBuffer(cmd, source, target.vkBuffer, region);
        }
        if (!early) Frames.fullBarrier(cmd);
    }

    /** Makes the storage host visible, keeping its contents. */
    private static void makeHostVisible(GlBuffer buffer, boolean cached) {
        if (buffer.mapped != 0) return;
        long source = buffer.vkBuffer;
        long allocation = buffer.allocation;
        GlBuffer old = new GlBuffer(0);
        old.gpuWritten = buffer.gpuWritten;
        old.uploadSerial = buffer.uploadSerial;
        old.uploadEpoch = buffer.uploadEpoch;
        attach(buffer, buffer.size, true, cached);
        copy(source, 0, old, buffer, 0, buffer.size);
        Memory.destroyBuffer(source, allocation);
        Frames.finish(Frames.serial);
    }

    static GlBuffer bound(int target) {
        return switch (target) {
            case GL15C.GL_ARRAY_BUFFER -> GlState.arrayBuffer;
            case GL15C.GL_ELEMENT_ARRAY_BUFFER -> GlState.vertexArray.elementBuffer;
            case GL21C.GL_PIXEL_PACK_BUFFER -> GlState.pixelPackBuffer;
            case GL21C.GL_PIXEL_UNPACK_BUFFER -> GlState.pixelUnpackBuffer;
            case GL31C.GL_COPY_READ_BUFFER -> GlState.copyReadBuffer;
            case GL31C.GL_COPY_WRITE_BUFFER -> GlState.copyWriteBuffer;
            case GL40C.GL_DRAW_INDIRECT_BUFFER -> GlState.drawIndirectBuffer;
            case GL31C.GL_UNIFORM_BUFFER -> GlState.uniformBuffer;
            case GL43C.GL_SHADER_STORAGE_BUFFER -> GlState.storageBuffer;
            case GL31C.GL_TEXTURE_BUFFER -> GlState.textureBuffer;
            case GL44C.GL_QUERY_BUFFER -> GlState.queryBuffer;
            default -> {
                GlState.error = GL11C.GL_INVALID_ENUM;
                yield null;
            }
        };
    }

    private static GlBuffer boundOrError(int target) {
        GlBuffer buffer = bound(target);
        if (buffer == null && GlState.error == 0) GlState.error = GL11C.GL_INVALID_OPERATION;
        return buffer;
    }

    public static void glBindBuffer(int target, int name) {
        GlBuffer buffer = getOrCreate(name);
        switch (target) {
            case GL15C.GL_ARRAY_BUFFER -> GlState.arrayBuffer = buffer;
            case GL15C.GL_ELEMENT_ARRAY_BUFFER -> GlState.vertexArray.elementBuffer = buffer;
            case GL21C.GL_PIXEL_PACK_BUFFER -> GlState.pixelPackBuffer = buffer;
            case GL21C.GL_PIXEL_UNPACK_BUFFER -> GlState.pixelUnpackBuffer = buffer;
            case GL31C.GL_COPY_READ_BUFFER -> GlState.copyReadBuffer = buffer;
            case GL31C.GL_COPY_WRITE_BUFFER -> GlState.copyWriteBuffer = buffer;
            case GL40C.GL_DRAW_INDIRECT_BUFFER -> GlState.drawIndirectBuffer = buffer;
            case GL31C.GL_UNIFORM_BUFFER -> GlState.uniformBuffer = buffer;
            case GL43C.GL_SHADER_STORAGE_BUFFER -> GlState.storageBuffer = buffer;
            case GL31C.GL_TEXTURE_BUFFER -> GlState.textureBuffer = buffer;
            case GL44C.GL_QUERY_BUFFER -> GlState.queryBuffer = buffer;
            default -> GlState.error = GL11C.GL_INVALID_ENUM;
        }
    }

    public static void glBindBufferBase(int target, int index, int name) {
        bindIndexed(target, index, name, 0, 0);
    }

    public static void glBindBufferRange(int target, int index, int name, long offset, long size) {
        bindIndexed(target, index, name, offset, size);
    }

    private static void bindIndexed(int target, int index, int name, long offset, long size) {
        glBindBuffer(target, name);
        GlBuffer buffer = get(name);
        GlBuffer[] buffers;
        long[] offsets, sizes;
        if (target == GL31C.GL_UNIFORM_BUFFER) {
            buffers = GlState.uniformBuffers;
            offsets = GlState.uniformOffsets;
            sizes = GlState.uniformSizes;
        } else if (target == GL43C.GL_SHADER_STORAGE_BUFFER) {
            buffers = GlState.storageBuffers;
            offsets = GlState.storageOffsets;
            sizes = GlState.storageSizes;
        } else {
            return;
        }
        if (index < 0 || index >= buffers.length) {
            GlState.error = GL11C.GL_INVALID_VALUE;
            return;
        }
        if (buffers[index] == buffer && offsets[index] == offset && sizes[index] == size) return;
        buffers[index] = buffer;
        offsets[index] = offset;
        sizes[index] = size;
        GlState.dirty |= Dirty.DESCRIPTORS;
    }

    public static void nglGenBuffers(int count, long names) {
        for (int i = 0; i < count; i++) memPutInt(names + i * 4L, newName());
    }

    public static void nglCreateBuffers(int count, long names) {
        nglGenBuffers(count, names);
        for (int i = 0; i < count; i++) getOrCreate(memGetInt(names + i * 4L));
    }

    public static boolean glIsBuffer(int name) {
        return get(name) != null;
    }

    public static void nglDeleteBuffers(int count, long names) {
        for (int i = 0; i < count; i++) {
            int name = memGetInt(names + i * 4L);
            if (name <= 0) continue;
            GlBuffer buffer = get(name);
            if (buffer != null) {
                unbind(buffer);
                freeClientMap(buffer);
                destroy(buffer);
                table[name] = null;
                FREE_NAMES.add(name);
            } else if (name < nextName && !FREE_NAMES.contains(name)) {
                FREE_NAMES.add(name);
            }
        }
    }

    private static void unbind(GlBuffer buffer) {
        if (GlState.arrayBuffer == buffer) GlState.arrayBuffer = null;
        if (GlState.pixelPackBuffer == buffer) GlState.pixelPackBuffer = null;
        if (GlState.pixelUnpackBuffer == buffer) GlState.pixelUnpackBuffer = null;
        if (GlState.copyReadBuffer == buffer) GlState.copyReadBuffer = null;
        if (GlState.copyWriteBuffer == buffer) GlState.copyWriteBuffer = null;
        if (GlState.drawIndirectBuffer == buffer) GlState.drawIndirectBuffer = null;
        if (GlState.uniformBuffer == buffer) GlState.uniformBuffer = null;
        if (GlState.storageBuffer == buffer) GlState.storageBuffer = null;
        if (GlState.textureBuffer == buffer) GlState.textureBuffer = null;
        if (GlState.queryBuffer == buffer) GlState.queryBuffer = null;
        for (int i = 0; i < GlState.uniformBuffers.length; i++) if (GlState.uniformBuffers[i] == buffer) GlState.uniformBuffers[i] = null;
        for (int i = 0; i < GlState.storageBuffers.length; i++) if (GlState.storageBuffers[i] == buffer) GlState.storageBuffers[i] = null;
        GlVertexArray array = GlState.vertexArray;
        if (array.elementBuffer == buffer) array.elementBuffer = null;
        for (int i = 0; i < Attr.COUNT; i++) {
            if (array.buffer[i] == buffer) {
                array.buffer[i] = null;
                array.pointer[i] = 0;
                array.layoutVersion++;
            }
        }
    }

    public static void nglBufferData(int target, long size, long data, int usage) {
        GlBuffer buffer = boundOrError(target);
        if (buffer == null) return;
        if (buffer.immutable || size < 0) {
            GlState.error = size < 0 ? GL11C.GL_INVALID_VALUE : GL11C.GL_INVALID_OPERATION;
            return;
        }
        freeClientMap(buffer);
        data(buffer, size, data, usage);
    }

    public static void nglBufferSubData(int target, long offset, long size, long data) {
        GlBuffer buffer = boundOrError(target);
        if (buffer == null || size <= 0 || data == 0) return;
        if (offset < 0 || offset + size > buffer.size) {
            GlState.error = GL11C.GL_INVALID_VALUE;
            return;
        }
        write(buffer, offset, size, data);
    }

    public static void nglBufferStorage(int target, long size, long data, int flags) {
        GlBuffer buffer = boundOrError(target);
        if (buffer == null) return;
        release(buffer);
        boolean host = Vk.unifiedMemory || (flags & (GL30C.GL_MAP_READ_BIT | GL30C.GL_MAP_WRITE_BIT)) != 0;
        attach(buffer, size, host, (flags & GL30C.GL_MAP_READ_BIT) != 0);
        buffer.size = size;
        buffer.immutable = true;
        buffer.usage = GL15C.GL_DYNAMIC_DRAW;
        if (data != 0) write(buffer, 0, size, data);
    }

    public static void nglGetBufferSubData(int target, long offset, long size, long data) {
        GlBuffer buffer = boundOrError(target);
        if (buffer == null || size <= 0 || offset < 0 || offset + size > buffer.size) return;
        waitForWrites(buffer);
        makeHostVisible(buffer, true);
        memCopy(buffer.mapped + offset, data, size);
    }

    private static void waitForWrites(GlBuffer buffer) {
        long last = Math.max(buffer.gpuWritten, buffer.uploadEpoch >= 0 ? buffer.uploadSerial : 0);
        if (last > 0) Frames.finish(last);
    }

    public static void glCopyBufferSubData(int read, int write, long readOffset, long writeOffset, long size) {
        GlBuffer source = boundOrError(read);
        GlBuffer target = boundOrError(write);
        if (source == null || target == null || size <= 0) return;
        if (readOffset < 0 || writeOffset < 0 || readOffset + size > source.size || writeOffset + size > target.size) {
            GlState.error = GL11C.GL_INVALID_VALUE;
            return;
        }
        copy(source.vkBuffer, source.offset + readOffset, source, target, writeOffset, size);
    }

    public static long nglMapBuffer(int target, int access) {
        GlBuffer buffer = boundOrError(target);
        if (buffer == null) return 0;
        int bits = switch (access) {
            case GL15C.GL_READ_ONLY -> GL30C.GL_MAP_READ_BIT;
            case GL15C.GL_WRITE_ONLY -> GL30C.GL_MAP_WRITE_BIT;
            default -> GL30C.GL_MAP_READ_BIT | GL30C.GL_MAP_WRITE_BIT;
        };
        return map(buffer, 0, buffer.size, bits);
    }

    public static long nglMapBufferRange(int target, long offset, long length, int access) {
        GlBuffer buffer = boundOrError(target);
        if (buffer == null) return 0;
        if (offset < 0 || length <= 0 || offset + length > buffer.size) {
            GlState.error = GL11C.GL_INVALID_VALUE;
            return 0;
        }
        return map(buffer, offset, length, access);
    }

    private static long map(GlBuffer buffer, long offset, long length, int access) {
        if (buffer.mapLength != 0) {
            GlState.error = GL11C.GL_INVALID_OPERATION;
            return 0;
        }
        boolean read = (access & GL30C.GL_MAP_READ_BIT) != 0;
        if ((access & GL30C.GL_MAP_INVALIDATE_BUFFER_BIT) != 0 && !buffer.immutable && (buffer.mapped == 0 || busy(buffer))) {
            long size = buffer.size;
            release(buffer);
            attach(buffer, size, true, false);
        }
        makeHostVisible(buffer, read);
        buffer.mapOffset = offset;
        buffer.mapLength = length;
        buffer.mapAccess = access;
        if (read) waitForWrites(buffer);
        boolean direct = (access & (GL30C.GL_MAP_UNSYNCHRONIZED_BIT | GL44C.GL_MAP_PERSISTENT_BIT)) != 0
                || (access & GL30C.GL_MAP_WRITE_BIT) == 0 || !busy(buffer);
        if (direct) return buffer.mapped + offset;
        buffer.clientMap = nmemAlloc(length);
        if ((access & GL30C.GL_MAP_INVALIDATE_RANGE_BIT) == 0) memCopy(buffer.mapped + offset, buffer.clientMap, length);
        return buffer.clientMap;
    }

    public static long nglMapBufferARB(int target, int access) {
        return nglMapBuffer(target, access);
    }

    public static void glFlushMappedBufferRange(int target, long offset, long length) {
        GlBuffer buffer = boundOrError(target);
        if (buffer != null && buffer.clientMap != 0) write(buffer, buffer.mapOffset + offset, length, buffer.clientMap + offset);
    }

    public static boolean glUnmapBuffer(int target) {
        GlBuffer buffer = boundOrError(target);
        if (buffer == null) return false;
        if (buffer.mapLength == 0) {
            GlState.error = GL11C.GL_INVALID_OPERATION;
            return false;
        }
        if (buffer.clientMap != 0 && (buffer.mapAccess & GL30C.GL_MAP_FLUSH_EXPLICIT_BIT) == 0) {
            write(buffer, buffer.mapOffset, buffer.mapLength, buffer.clientMap);
        }
        freeClientMap(buffer);
        return true;
    }

    private static void freeClientMap(GlBuffer buffer) {
        if (buffer.clientMap != 0) nmemFree(buffer.clientMap);
        buffer.clientMap = 0;
        buffer.mapLength = 0;
    }

    public static void glInvalidateBufferData(int name) {
    }

    public static void glInvalidateBufferSubData(int name, long offset, long length) {
    }

    private static long parameter(GlBuffer buffer, int name) {
        return switch (name) {
            case GL15C.GL_BUFFER_SIZE -> buffer.size;
            case GL15C.GL_BUFFER_USAGE -> buffer.usage;
            case GL15C.GL_BUFFER_MAPPED -> buffer.mapLength != 0 ? 1 : 0;
            case GL15C.GL_BUFFER_ACCESS -> GL15C.GL_READ_WRITE;
            case GL30C.GL_BUFFER_ACCESS_FLAGS -> buffer.mapAccess;
            case GL30C.GL_BUFFER_MAP_OFFSET -> buffer.mapOffset;
            case GL30C.GL_BUFFER_MAP_LENGTH -> buffer.mapLength;
            case GL44C.GL_BUFFER_IMMUTABLE_STORAGE -> buffer.immutable ? 1 : 0;
            default -> 0;
        };
    }

    public static void nglGetBufferParameteriv(int target, int name, long out) {
        GlBuffer buffer = boundOrError(target);
        if (buffer != null) memPutInt(out, (int) parameter(buffer, name));
    }

    public static void nglGetBufferParameteri64v(int target, int name, long out) {
        GlBuffer buffer = boundOrError(target);
        if (buffer != null) memPutLong(out, parameter(buffer, name));
    }

    public static void nglGetBufferPointerv(int target, int name, long out) {
        GlBuffer buffer = boundOrError(target);
        if (buffer == null) return;
        long address = buffer.mapLength == 0 ? 0 : buffer.clientMap != 0 ? buffer.clientMap : buffer.mapped + buffer.mapOffset;
        memPutAddress(out, address);
    }

    /** Address the CPU can read the current contents from; waits for the GPU only when it wrote them. */
    static long readable(GlBuffer buffer) {
        waitForWrites(buffer);
        makeHostVisible(buffer, true);
        return buffer.mapped;
    }
}
