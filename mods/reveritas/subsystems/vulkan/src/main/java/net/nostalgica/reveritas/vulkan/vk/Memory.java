package net.nostalgica.reveritas.vulkan.vk;

import java.nio.LongBuffer;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.vma.Vma;
import org.lwjgl.util.vma.VmaAllocationCreateInfo;
import org.lwjgl.util.vma.VmaAllocationInfo;
import org.lwjgl.vulkan.VK12;
import org.lwjgl.vulkan.VkBufferCreateInfo;
import org.lwjgl.vulkan.VkImageCreateInfo;
import org.lwjgl.vulkan.VkPhysicalDeviceMemoryProperties;

/** VMA allocations. Results are returned through the static fields, which the next call overwrites. */
public final class Memory {
    /** Vertex, index, uniform, storage, texel, indirect and both transfer directions. */
    public static final int BUFFER_USAGE = 0x1F7;

    public static long handle;
    public static long allocation;
    /** Host address when the allocation is host visible, else 0. */
    public static long mapped;

    private Memory() {
    }

    static void init() {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkPhysicalDeviceMemoryProperties memory = VkPhysicalDeviceMemoryProperties.malloc(stack);
            VK12.vkGetPhysicalDeviceMemoryProperties(Vk.physicalDevice, memory);
            Vk.unifiedMemory = Vk.integrated;
            for (int i = 0; i < memory.memoryHeapCount(); i++) {
                if ((memory.memoryHeaps(i).flags() & VK12.VK_MEMORY_HEAP_DEVICE_LOCAL_BIT) == 0) Vk.unifiedMemory = false;
            }
        }
    }

    /** Buffer in device memory, usable for every purpose. Host visible and mapped when {@code hostVisible}. */
    public static void createBuffer(long size, boolean hostVisible, boolean hostCached) {
        createBuffer(size, hostVisible, hostCached, false);
    }

    /** Mapped buffer that shares its memory block with others, for one that is replaced often. */
    static void createStreamBuffer(long size) {
        createBuffer(size, true, false, true);
    }

    private static void createBuffer(long size, boolean hostVisible, boolean hostCached, boolean stream) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkBufferCreateInfo info = VkBufferCreateInfo.calloc(stack).sType$Default().size(Math.max(size, 4)).usage(BUFFER_USAGE);
            VmaAllocationCreateInfo create = VmaAllocationCreateInfo.calloc(stack);
            if (hostVisible) {
                create.flags(Vma.VMA_ALLOCATION_CREATE_MAPPED_BIT
                        | (hostCached ? Vma.VMA_ALLOCATION_CREATE_HOST_ACCESS_RANDOM_BIT : Vma.VMA_ALLOCATION_CREATE_HOST_ACCESS_SEQUENTIAL_WRITE_BIT))
                        .requiredFlags(VK12.VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT | VK12.VK_MEMORY_PROPERTY_HOST_COHERENT_BIT)
                        .preferredFlags(hostCached ? VK12.VK_MEMORY_PROPERTY_HOST_CACHED_BIT : VK12.VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT);
            } else {
                create.requiredFlags(VK12.VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT);
            }
            LongBuffer buffer = stack.mallocLong(1);
            PointerBuffer memory = stack.mallocPointer(1);
            VmaAllocationInfo result = VmaAllocationInfo.calloc(stack);
            int status = stream ? Vma.vmaCreateBuffer(Vk.vma, info, create, buffer, memory, result)
                    : VmaPolicy.create(Vk.vma, size, create.flags(), flags -> Vma.vmaCreateBuffer(Vk.vma, info, create.flags(flags), buffer, memory, result));
            Vk.check(status, "allocate a buffer of " + size + " bytes");
            handle = buffer.get(0);
            allocation = memory.get(0);
            mapped = hostVisible ? result.pMappedData() : 0;
        }
    }

    public static void createImage(int imageType, int format, int texelBits, int width, int height, int depth, int layers, int levels, int usage, int flags) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkImageCreateInfo info = VkImageCreateInfo.calloc(stack).sType$Default().flags(flags).imageType(imageType).format(format)
                    .mipLevels(levels).arrayLayers(layers).samples(1).tiling(VK12.VK_IMAGE_TILING_OPTIMAL).usage(usage);
            info.extent().set(width, height, depth);
            VmaAllocationCreateInfo create = VmaAllocationCreateInfo.calloc(stack).requiredFlags(VK12.VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT);
            LongBuffer image = stack.mallocLong(1);
            PointerBuffer memory = stack.mallocPointer(1);
            long bytes = VmaPolicy.imageBytes(texelBits, width, height, layers * depth, levels) / 8;
            Vk.check(VmaPolicy.create(Vk.vma, bytes, 0, flagsToTry -> Vma.vmaCreateImage(Vk.vma, info, create.flags(flagsToTry), image, memory, null)),
                    "allocate a " + width + "x" + height + " image");
            handle = image.get(0);
            allocation = memory.get(0);
            mapped = 0;
        }
    }

    /** Destroys once the submission being recorded has finished. */
    public static void destroyBuffer(long buffer, long memory) {
        destroy(() -> Vma.vmaDestroyBuffer(Vk.vma, buffer, memory));
    }

    public static void destroyImage(long image, long memory) {
        destroy(() -> Vma.vmaDestroyImage(Vk.vma, image, memory));
    }

    /** Runs {@code action} on the destroyer thread once the submission being recorded has finished. */
    public static void destroy(Runnable action) {
        Frames.defer(() -> BackgroundDestroyer.add(action));
    }
}
