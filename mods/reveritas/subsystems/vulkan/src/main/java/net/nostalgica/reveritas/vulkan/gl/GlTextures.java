package net.nostalgica.reveritas.vulkan.gl;

import static org.lwjgl.system.MemoryUtil.memAddress;
import static org.lwjgl.system.MemoryUtil.memGetFloat;
import static org.lwjgl.system.MemoryUtil.memGetInt;
import static org.lwjgl.system.MemoryUtil.memPutByte;
import static org.lwjgl.system.MemoryUtil.memPutFloat;
import static org.lwjgl.system.MemoryUtil.memPutInt;

import java.nio.LongBuffer;
import java.util.ArrayDeque;
import java.util.Arrays;
import org.lwjgl.opengl.ARBTextureFilterAnisotropic;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL14C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL31C;
import org.lwjgl.opengl.GL32C;
import org.lwjgl.opengl.GL33C;
import org.lwjgl.opengl.GL42C;
import org.lwjgl.opengl.GL44C;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.KHRSynchronization2;
import org.lwjgl.vulkan.VK12;
import org.lwjgl.vulkan.VkBufferViewCreateInfo;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.lwjgl.vulkan.VkDependencyInfo;
import org.lwjgl.vulkan.VkImageCopy;
import org.lwjgl.vulkan.VkImageMemoryBarrier2;
import org.lwjgl.vulkan.VkImageViewCreateInfo;
import org.lwjgl.vulkan.VkPhysicalDeviceFeatures2;
import org.lwjgl.vulkan.VkPhysicalDevicePortabilitySubsetFeaturesKHR;
import org.lwjgl.vulkan.VkSamplerCreateInfo;
import net.nostalgica.reveritas.vulkan.vk.Frames;
import net.nostalgica.reveritas.vulkan.vk.Memory;
import net.nostalgica.reveritas.vulkan.vk.Vk;
import net.nostalgica.reveritas.vulkan.vk.VulkanSync;

/** Texture and sampler objects. */
public final class GlTextures {
    /** Sampler for the texture the last {@link #resolve} returned. */
    public static long resolvedSampler;

    private static GlTexture[] textures = new GlTexture[1024];
    private static final ArrayDeque<Integer> FREE_TEXTURES = new ArrayDeque<>();
    private static int nextTexture = 1;
    private static GlSampler[] samplers = new GlSampler[64];
    private static final ArrayDeque<Integer> FREE_SAMPLERS = new ArrayDeque<>();
    private static int nextSampler = 1;

    /** Texture 0 of each target slot. */
    private static final GlTexture[] DEFAULTS = new GlTexture[GlState.TARGETS];
    /** Results of the last glTexImage on a proxy target. */
    private static final GlTexture PROXY = new GlTexture(0);
    /** Stand-ins for incomplete textures: black at the slot, white at slot + TARGETS. */
    private static final GlTexture[] MISSING = new GlTexture[GlState.TARGETS * 2];

    /** Sampler cache: two key words per entry. */
    private static long[] samplerKeys = new long[64];
    private static long[] samplerHandles = new long[32];
    private static int samplerCount;
    /** Bits added to a sampler key by the texture it samples. */
    private static final int UNFILTERED = 1, NOT_DEPTH = 2, INTEGER = 4;

    private static final boolean LOD_BIAS, SLICE_VIEWS;
    private static long dummyTexelView;

    static {
        boolean bias = true, slices = true;
        if (Vk.moltenVk) {
            try (MemoryStack stack = MemoryStack.stackPush()) {
                VkPhysicalDevicePortabilitySubsetFeaturesKHR portability = VkPhysicalDevicePortabilitySubsetFeaturesKHR.calloc(stack).sType$Default();
                VK12.vkGetPhysicalDeviceFeatures2(Vk.physicalDevice, VkPhysicalDeviceFeatures2.calloc(stack).sType$Default().pNext(portability));
                bias = portability.samplerMipLodBias();
                slices = portability.imageView2DOn3DImage();
            }
        }
        LOD_BIAS = bias;
        SLICE_VIEWS = slices;
        int[] targets = {GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_1D, GL12C.GL_TEXTURE_3D, GL13C.GL_TEXTURE_CUBE_MAP, GL30C.GL_TEXTURE_2D_ARRAY, GL31C.GL_TEXTURE_BUFFER, GL31C.GL_TEXTURE_RECTANGLE};
        for (int slot = 0; slot < targets.length; slot++) {
            DEFAULTS[slot] = new GlTexture(0);
            target(DEFAULTS[slot], targets[slot]);
        }
    }

    private GlTextures() {
    }

    private static void error(int code) {
        if (GlState.error == 0) GlState.error = code;
    }

    /** Index into the per-unit bindings, -1 for enums that are not texture targets. */
    static int slot(int target) {
        return switch (target) {
            case GL11C.GL_TEXTURE_2D, GL32C.GL_TEXTURE_2D_MULTISAMPLE -> GlState.T_2D;
            case GL11C.GL_TEXTURE_1D -> GlState.T_1D;
            case GL12C.GL_TEXTURE_3D -> GlState.T_3D;
            case GL30C.GL_TEXTURE_2D_ARRAY, GL32C.GL_TEXTURE_2D_MULTISAMPLE_ARRAY -> GlState.T_2D_ARRAY;
            case GL31C.GL_TEXTURE_BUFFER -> GlState.T_BUFFER;
            case GL31C.GL_TEXTURE_RECTANGLE -> GlState.T_RECT;
            default -> target >= GL13C.GL_TEXTURE_CUBE_MAP && target <= GL13C.GL_TEXTURE_CUBE_MAP_NEGATIVE_Z ? GlState.T_CUBE : -1;
        };
    }

    /** Null for unknown names. */
    static GlTexture get(int name) {
        return name > 0 && name < textures.length ? textures[name] : null;
    }

    private static GlTexture named(int name) {
        GlTexture texture = get(name);
        if (texture == null) error(GL11C.GL_INVALID_OPERATION);
        return texture;
    }

    /** Texture that calls with a target work on, null (with an error) for bad targets. */
    private static GlTexture bound(int target) {
        int slot = slot(target);
        if (slot < 0) {
            error(GL11C.GL_INVALID_ENUM);
            return null;
        }
        GlTexture texture = GlState.textures[GlState.activeTexture * GlState.TARGETS + slot];
        return texture == null ? DEFAULTS[slot] : texture;
    }

    private static void target(GlTexture texture, int target) {
        texture.target = switch (target) {
            case GL32C.GL_TEXTURE_2D_MULTISAMPLE -> GL11C.GL_TEXTURE_2D;
            case GL32C.GL_TEXTURE_2D_MULTISAMPLE_ARRAY -> GL30C.GL_TEXTURE_2D_ARRAY;
            default -> target;
        };
        if (target == GL31C.GL_TEXTURE_RECTANGLE) {
            texture.minFilter = GL11C.GL_LINEAR;
            texture.wrapS = texture.wrapT = texture.wrapR = GL12C.GL_CLAMP_TO_EDGE;
        }
    }

    private static GlTexture create(int name) {
        if (name >= textures.length) textures = Arrays.copyOf(textures, Math.max(name + 1, textures.length * 2));
        return textures[name] = new GlTexture(name);
    }

    public static void nglGenTextures(int count, long names) {
        for (int i = 0; i < count; i++) {
            Integer free = FREE_TEXTURES.poll();
            int name = free != null ? free : nextTexture++;
            // A name may already be in use because GL lets callers bind names they made up.
            while (get(name) != null) name = nextTexture++;
            create(name);
            memPutInt(names + i * 4L, name);
        }
    }

    public static void nglCreateTextures(int target, int count, long names) {
        if (slot(target) < 0) {
            error(GL11C.GL_INVALID_ENUM);
            return;
        }
        nglGenTextures(count, names);
        for (int i = 0; i < count; i++) target(get(memGetInt(names + i * 4L)), target);
    }

    public static void nglDeleteTextures(int count, long names) {
        for (int i = 0; i < count; i++) {
            int name = memGetInt(names + i * 4L);
            GlTexture texture = get(name);
            if (texture == null) continue;
            if (texture.target != 0) {
                for (int at = slot(texture.target); at < GlState.textures.length; at += GlState.TARGETS) {
                    if (GlState.textures[at] != texture) continue;
                    GlState.textures[at] = null;
                    GlState.dirty |= Dirty.DESCRIPTORS | Dirty.PROGRAM;
                }
                if (texture.attached) GlFramebuffers.detach(texture);
                release(texture);
                if (texture.texelView != 0) destroyTexelView(texture);
            }
            textures[name] = null;
            FREE_TEXTURES.add(name);
        }
    }

    public static boolean glIsTexture(int name) {
        GlTexture texture = get(name);
        return texture != null && texture.target != 0;
    }

    public static boolean nglAreTexturesResident(int count, long names, long residences) {
        for (int i = 0; i < count; i++) memPutByte(residences + i, (byte) 1);
        return true;
    }

    public static void nglPrioritizeTextures(int count, long names, long priorities) {
    }

    public static void glActiveTexture(int unit) {
        if (GlLists.recording && GlLists.add(() -> glActiveTexture(unit))) return;
        int index = unit - GL13C.GL_TEXTURE0;
        if (index < 0 || index >= GlState.UNITS) error(GL11C.GL_INVALID_ENUM);
        else GlState.activeTexture = index;
    }

    public static void glBindTexture(int target, int name) {
        if (GlLists.recording && GlLists.add(() -> glBindTexture(target, name))) return;
        int slot = slot(target);
        if (slot < 0 || name < 0) {
            error(slot < 0 ? GL11C.GL_INVALID_ENUM : GL11C.GL_INVALID_VALUE);
            return;
        }
        GlTexture texture = null;
        if (name != 0) {
            texture = get(name);
            if (texture == null) texture = create(name);
            if (texture.target == 0) {
                target(texture, target);
            } else if (slot(texture.target) != slot) {
                error(GL11C.GL_INVALID_OPERATION);
                return;
            }
        }
        bind(GlState.activeTexture * GlState.TARGETS + slot, texture);
    }

    private static void bind(int index, GlTexture texture) {
        GlTexture previous = GlState.textures[index];
        if (previous == texture) return;
        GlState.textures[index] = texture;
        GlState.dirty |= previous == null || texture == null || previous.internalFormat != texture.internalFormat || previous.width == 0 || texture.width == 0
                ? Dirty.DESCRIPTORS | Dirty.PROGRAM : Dirty.DESCRIPTORS;
    }

    public static void glBindTextureUnit(int unit, int name) {
        if (unit < 0 || unit >= GlState.UNITS) {
            error(GL11C.GL_INVALID_VALUE);
        } else if (name == 0) {
            for (int slot = 0; slot < GlState.TARGETS; slot++) bind(unit * GlState.TARGETS + slot, null);
        } else {
            GlTexture texture = named(name);
            if (texture == null) return;
            if (texture.target == 0) error(GL11C.GL_INVALID_OPERATION);
            else bind(unit * GlState.TARGETS + slot(texture.target), texture);
        }
    }

    public static void nglBindTextures(int first, int count, long names) {
        for (int i = 0; i < count; i++) glBindTextureUnit(first + i, names == 0 ? 0 : memGetInt(names + i * 4L));
    }

    public static void glBindMultiTexture(int unit, int target, int name) {
        int active = GlState.activeTexture;
        glActiveTexture(unit);
        glBindTexture(target, name);
        GlState.activeTexture = active;
    }

    // shortcut: image units are ignored, shaders with image load/store do not translate either
    public static void glBindImageTexture(int unit, int texture, int level, boolean layered, int layer, int access, int format) {
    }

    private static void changed(GlTexture texture) {
        texture.version++;
        GlState.dirty |= Dirty.DESCRIPTORS;
    }

    static void levelsChanged(GlTexture texture) {
        texture.viewDirty = true;
        changed(texture);
    }

    static boolean attachable(GlTexture texture) {
        return PixelFormats.renderable(texture.format) && (SLICE_VIEWS || texture.target != GL12C.GL_TEXTURE_3D);
    }

    static int componentType(PixelFormats.Format format) {
        if (format.planes() != PixelFormats.COLOR) return GL11C.GL_FLOAT;
        int type = PixelFormats.storageType(format.vk());
        if (format.integer()) return type == GL11C.GL_BYTE || type == GL11C.GL_SHORT || type == GL11C.GL_INT ? GL11C.GL_INT : GL11C.GL_UNSIGNED_INT;
        return switch (type) {
            case GL11C.GL_FLOAT, GL30C.GL_HALF_FLOAT, GL30C.GL_UNSIGNED_INT_10F_11F_11F_REV, GL30C.GL_UNSIGNED_INT_5_9_9_9_REV -> GL11C.GL_FLOAT;
            case GL11C.GL_BYTE, GL11C.GL_SHORT -> GL31C.GL_SIGNED_NORMALIZED;
            default -> GL30C.GL_UNSIGNED_NORMALIZED;
        };
    }

    /** Drops the images and views. Commands already recorded keep them until the GPU is done. */
    static void release(GlTexture texture) {
        if (texture.image == 0) return;
        if (Passes.renders(texture)) Passes.end();
        PixelTransfer.flush(texture);
        long sampleView = texture.sampleView, attachmentView = texture.attachmentView;
        long[] others = texture.attachmentViews;
        Memory.destroy(() -> {
            VK12.vkDestroyImageView(Vk.device, sampleView, null);
            VK12.vkDestroyImageView(Vk.device, attachmentView, null);
            if (others != null) for (long view : others) VK12.vkDestroyImageView(Vk.device, view, null);
        });
        Memory.destroyImage(texture.image, texture.allocation);
        texture.image = texture.allocation = texture.sampleView = texture.attachmentView = texture.viewKey = 0;
        texture.attachmentViews = null;
        texture.width = texture.height = texture.levels = texture.definedLevels = texture.pendingClear = 0;
        texture.depth = texture.layers = 1;
        texture.lastUsed = texture.uploadEpoch = 0;
        texture.immutable = false;
        GlState.dirty |= Dirty.PROGRAM;
        storageChanged(texture);
    }

    private static void storageChanged(GlTexture texture) {
        if (texture.attached) GlFramebuffers.storageVersion++;
        texture.samplerDirty = true;
        levelsChanged(texture);
    }

    static void storage(GlTexture texture, int internalFormat, int width, int height, int slices, int levels) {
        storage(texture, internalFormat, 0, width, height, slices, levels);
    }

    /**
     * Gives the texture a new image that reads as zero (depth as one). {@code slices} is the depth or the number of layers;
     * {@code clientFormat} the format of coming uploads.
     */
    static void storage(GlTexture texture, int internalFormat, int clientFormat, int width, int height, int slices, int levels) {
        release(texture);
        PixelFormats.Format format = PixelFormats.of(internalFormat);
        texture.format = format;
        texture.internalFormat = internalFormat;
        texture.vkFormat = PixelFormats.preferred(format, clientFormat);
        texture.width = width;
        texture.height = height;
        texture.depth = texture.target == GL12C.GL_TEXTURE_3D ? slices : 1;
        texture.layers = texture.target == GL13C.GL_TEXTURE_CUBE_MAP ? 6 : texture.target == GL12C.GL_TEXTURE_3D ? 1 : slices;
        texture.levels = levels;
        allocate(texture);
        GlState.dirty |= Dirty.PROGRAM;
        storageChanged(texture);
    }

    private static void allocate(GlTexture texture) {
        PixelFormats.Format format = texture.format;
        boolean color = format.planes() == PixelFormats.COLOR, renderable = PixelFormats.renderable(format);
        int usage = VK12.VK_IMAGE_USAGE_SAMPLED_BIT | VK12.VK_IMAGE_USAGE_TRANSFER_SRC_BIT | VK12.VK_IMAGE_USAGE_TRANSFER_DST_BIT;
        if (renderable) usage |= color ? VK12.VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT : VK12.VK_IMAGE_USAGE_DEPTH_STENCIL_ATTACHMENT_BIT;
        int flags = PixelFormats.viewFormat(texture) != texture.vkFormat ? VK12.VK_IMAGE_CREATE_MUTABLE_FORMAT_BIT : 0;
        int type = switch (texture.target) {
            case GL11C.GL_TEXTURE_1D -> VK12.VK_IMAGE_TYPE_1D;
            case GL12C.GL_TEXTURE_3D -> VK12.VK_IMAGE_TYPE_3D;
            default -> VK12.VK_IMAGE_TYPE_2D;
        };
        if (texture.target == GL13C.GL_TEXTURE_CUBE_MAP) flags |= VK12.VK_IMAGE_CREATE_CUBE_COMPATIBLE_BIT;
        if (texture.target == GL12C.GL_TEXTURE_3D && renderable && SLICE_VIEWS) flags |= VK12.VK_IMAGE_CREATE_2D_ARRAY_COMPATIBLE_BIT;
        Memory.createImage(type, texture.vkFormat, format.texelBits(), texture.width, texture.height, texture.depth, texture.layers, texture.levels, usage, flags);
        texture.image = Memory.handle;
        texture.allocation = Memory.allocation;
        texture.layout = VK12.VK_IMAGE_LAYOUT_GENERAL;
        texture.lastUsed = texture.uploadEpoch = 0;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkImageMemoryBarrier2.Buffer barrier = VkImageMemoryBarrier2.calloc(1, stack).sType$Default()
                    .dstStageMask(KHRSynchronization2.VK_PIPELINE_STAGE_2_ALL_COMMANDS_BIT_KHR)
                    .dstAccessMask(KHRSynchronization2.VK_ACCESS_2_MEMORY_READ_BIT_KHR | KHRSynchronization2.VK_ACCESS_2_MEMORY_WRITE_BIT_KHR)
                    .newLayout(VK12.VK_IMAGE_LAYOUT_GENERAL)
                    .srcQueueFamilyIndex(VK12.VK_QUEUE_FAMILY_IGNORED).dstQueueFamilyIndex(VK12.VK_QUEUE_FAMILY_IGNORED).image(texture.image);
            barrier.subresourceRange().set(format.planes(), 0, texture.levels, 0, texture.layers);
            VulkanSync.pipelineBarrier(Frames.uploadCmd(), VkDependencyInfo.calloc(stack).sType$Default().pImageMemoryBarriers(barrier));
        }
        // Block formats cannot be cleared; their contents stay undefined until uploaded.
        texture.pendingClear = format.block() == 0 ? format.planes() : 0;
        texture.clearLevel = -1;
        Arrays.fill(texture.clearColor, 0);
        texture.clearDepth = 1f;
        texture.clearStencil = 0;
    }

    /** Swaps in a fresh image of the same kind because the old one is in use and about to be overwritten completely. */
    static void orphan(GlTexture texture) {
        int width = texture.width, height = texture.height, depth = texture.depth, layers = texture.layers, levels = texture.levels, defined = texture.definedLevels;
        boolean immutable = texture.immutable;
        release(texture);
        texture.width = width;
        texture.height = height;
        texture.depth = depth;
        texture.layers = layers;
        texture.levels = levels;
        allocate(texture);
        texture.definedLevels = defined;
        texture.immutable = immutable;
    }

    /** Changes the number of levels and keeps the contents. */
    static void reallocate(GlTexture texture, int levels) {
        Passes.flushClear(texture);
        PixelTransfer.flush(texture);
        Passes.general(texture);
        long source = texture.image, used = texture.lastUsed;
        int kept = Math.min(levels, texture.levels), defined = texture.definedLevels, width = texture.width, height = texture.height, depth = texture.depth, layers = texture.layers;
        release(texture);
        texture.width = width;
        texture.height = height;
        texture.depth = depth;
        texture.layers = layers;
        texture.levels = levels;
        allocate(texture);
        texture.definedLevels = defined;
        Passes.flushClear(texture);
        boolean early = used < Frames.serial;
        VkCommandBuffer cmd = Frames.uploadCmd();
        if (early) Frames.fullBarrier(cmd);
        else cmd = Passes.transfer();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkImageCopy.Buffer regions = VkImageCopy.calloc(kept, stack);
            for (int level = 0; level < kept; level++) {
                VkImageCopy region = regions.get(level);
                region.srcSubresource().set(texture.format.planes(), level, 0, layers);
                region.dstSubresource().set(texture.format.planes(), level, 0, layers);
                region.extent().set(Math.max(1, width >> level), Math.max(1, height >> level), Math.max(1, depth >> level));
            }
            VK12.vkCmdCopyImage(cmd, source, VK12.VK_IMAGE_LAYOUT_GENERAL, texture.image, VK12.VK_IMAGE_LAYOUT_GENERAL, regions);
            if (early) Frames.fullBarrier(cmd);
        }
        if (!early) texture.lastUsed = Frames.serial;
    }

    /** View of one level and layer (or 3D slice) for rendering. */
    static long attachmentView(GlTexture texture, int level, int layer) {
        if (level == 0 && layer == 0) {
            if (texture.attachmentView == 0) texture.attachmentView = createAttachmentView(texture, 0, 0);
            return texture.attachmentView;
        }
        int perLevel = Math.max(texture.layers, texture.depth), index = level * perLevel + layer;
        if (texture.attachmentViews == null) texture.attachmentViews = new long[texture.levels * perLevel];
        long view = texture.attachmentViews[index];
        return view != 0 ? view : (texture.attachmentViews[index] = createAttachmentView(texture, level, layer));
    }

    /** View of the first level and layer for sampling, which takes one aspect. Attachment views of combined formats have both. */
    static long interopView(GlTexture texture) {
        if (texture.format.planes() != (PixelFormats.DEPTH | PixelFormats.STENCIL)) return attachmentView(texture, 0, 0);
        if (texture.viewDirty) updateView(texture);
        return texture.sampleView;
    }

    private static long createAttachmentView(GlTexture texture, int level, int layer) {
        int type = texture.target == GL11C.GL_TEXTURE_1D ? VK12.VK_IMAGE_VIEW_TYPE_1D : VK12.VK_IMAGE_VIEW_TYPE_2D;
        return createView(texture, type, texture.vkFormat, texture.format.planes(), PixelFormats.IDENTITY, level, 1, layer, 1);
    }

    private static int component(int swizzle, int channel) {
        return switch (swizzle >> channel * 3 & 7) {
            case 0 -> VK12.VK_COMPONENT_SWIZZLE_R;
            case 1 -> VK12.VK_COMPONENT_SWIZZLE_G;
            case 2 -> VK12.VK_COMPONENT_SWIZZLE_B;
            case 3 -> VK12.VK_COMPONENT_SWIZZLE_A;
            case 4 -> VK12.VK_COMPONENT_SWIZZLE_ZERO;
            default -> VK12.VK_COMPONENT_SWIZZLE_ONE;
        };
    }

    private static long createView(GlTexture texture, int type, int format, int aspect, int swizzle, int level, int levels, int layer, int layers) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkImageViewCreateInfo info = VkImageViewCreateInfo.calloc(stack).sType$Default().image(texture.image).viewType(type).format(format);
            // Attachments need the literal identity swizzle.
            if (swizzle != PixelFormats.IDENTITY) info.components().set(component(swizzle, 0), component(swizzle, 1), component(swizzle, 2), component(swizzle, 3));
            info.subresourceRange().set(aspect, level, levels, layer, layers);
            LongBuffer out = stack.mallocLong(1);
            Vk.check(VK12.vkCreateImageView(Vk.device, info, null, out), "create an image view");
            return out.get(0);
        }
    }

    /**
     * Texture a shader sees on a unit, with a valid {@link GlTexture#sampleView}. Sets {@link #resolvedSampler}.
     * Missing levels do not make a texture incomplete, it samples the ones that exist, like drivers do with GL_TEXTURE_MAX_LEVEL.
     */
    public static GlTexture resolve(int unit, int target) {
        int slot = slot(target);
        GlTexture texture = GlState.textures[unit * GlState.TARGETS + slot];
        if (texture == null) texture = DEFAULTS[slot];
        if (texture.viewDirty) updateView(texture);
        if (texture.sampleView == 0) texture = missing(slot);
        GlSampler bound = GlState.samplers[unit];
        if (bound != null) {
            resolvedSampler = sampler(bound.parameters, texture.format);
        } else {
            if (texture.samplerDirty) {
                texture.sampler = 0;
                texture.sampler = sampler(texture, texture.format);
                texture.samplerDirty = false;
            }
            resolvedSampler = texture.sampler;
        }
        return texture;
    }

    private static void updateView(GlTexture texture) {
        texture.viewDirty = false;
        int first = texture.immutable ? Math.min(texture.baseLevel, texture.levels - 1) : texture.baseLevel;
        int count = 0;
        if (texture.image != 0 && first < texture.levels) {
            while (first + count < texture.levels && first + count <= Math.max(first, texture.maxLevel) && (texture.definedLevels >> first + count & 1) != 0) count++;
        }
        int swizzle = count == 0 ? 0 : PixelFormats.compose(texture.swizzle, PixelFormats.formatSwizzle(texture));
        long key = count == 0 ? 0 : first | (long) count << 8 | (long) swizzle << 16;
        if (key == texture.viewKey) return;
        destroyView(texture.sampleView);
        texture.viewKey = key;
        texture.sampleView = 0;
        if (count == 0) return;
        int type = switch (texture.target) {
            case GL11C.GL_TEXTURE_1D -> VK12.VK_IMAGE_VIEW_TYPE_1D;
            case GL12C.GL_TEXTURE_3D -> VK12.VK_IMAGE_VIEW_TYPE_3D;
            case GL13C.GL_TEXTURE_CUBE_MAP -> VK12.VK_IMAGE_VIEW_TYPE_CUBE;
            case GL30C.GL_TEXTURE_2D_ARRAY -> VK12.VK_IMAGE_VIEW_TYPE_2D_ARRAY;
            default -> VK12.VK_IMAGE_VIEW_TYPE_2D;
        };
        int aspect = texture.format.planes() == PixelFormats.COLOR ? PixelFormats.COLOR : PixelFormats.DEPTH;
        texture.sampleView = createView(texture, type, PixelFormats.viewFormat(texture), aspect, swizzle, first, count, 0, texture.layers);
    }

    private static void destroyView(long view) {
        if (view != 0) Memory.destroy(() -> VK12.vkDestroyImageView(Vk.device, view, null));
    }

    /** Incomplete textures read as opaque black in shaders and switch texturing off in the fixed pipeline, which white does too. */
    private static GlTexture missing(int slot) {
        boolean white = GlState.program == null;
        int index = white ? slot + GlState.TARGETS : slot;
        GlTexture texture = MISSING[index];
        if (texture == null) {
            texture = MISSING[index] = new GlTexture(0);
            target(texture, DEFAULTS[slot].target);
            storage(texture, GL11C.GL_RGBA8, 1, 1, 1, 1);
            texture.definedLevels = 1;
            int one = Float.floatToRawIntBits(1f), color = white ? one : 0;
            texture.clearColor[0] = texture.clearColor[1] = texture.clearColor[2] = color;
            texture.clearColor[3] = one;
            updateView(texture);
        }
        return texture;
    }

    private static int wrap(int mode) {
        return switch (mode) {
            case GL14C.GL_MIRRORED_REPEAT -> VK12.VK_SAMPLER_ADDRESS_MODE_MIRRORED_REPEAT;
            // shortcut: GL_CLAMP ignores the half border texel of linear filtering, blend with the border in the shader if a mod shows it
            case GL11.GL_CLAMP, GL12C.GL_CLAMP_TO_EDGE, GL44C.GL_MIRROR_CLAMP_TO_EDGE -> VK12.VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE;
            case GL13C.GL_CLAMP_TO_BORDER -> VK12.VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_BORDER;
            default -> VK12.VK_SAMPLER_ADDRESS_MODE_REPEAT;
        };
    }

    private static long sampler(GlTexture p, PixelFormats.Format format) {
        int kind = format.planes() == PixelFormats.COLOR ? NOT_DEPTH : 0;
        if (format.integer()) kind |= INTEGER | UNFILTERED;
        else if ((PixelFormats.features(format.vk()) & VK12.VK_FORMAT_FEATURE_SAMPLED_IMAGE_FILTER_LINEAR_BIT) == 0) kind |= UNFILTERED;
        boolean common = kind == NOT_DEPTH;
        if (common && !p.samplerDirty && p.sampler != 0) return p.sampler;

        boolean filtered = (kind & UNFILTERED) == 0;
        int minFilter = p.minFilter;
        boolean mipmapped = minFilter >= GL11C.GL_NEAREST_MIPMAP_NEAREST;
        boolean linearMin = filtered && (minFilter == GL11C.GL_LINEAR || minFilter == GL11C.GL_LINEAR_MIPMAP_NEAREST || minFilter == GL11C.GL_LINEAR_MIPMAP_LINEAR);
        boolean linearMip = filtered && minFilter >= GL11C.GL_NEAREST_MIPMAP_LINEAR;
        boolean linearMag = filtered && p.magFilter == GL11C.GL_LINEAR;
        boolean compare = p.compareMode != 0 && (kind & NOT_DEPTH) == 0;
        int anisotropy = filtered && mipmapped ? (int) Math.clamp(p.anisotropy, 1f, Math.max(1f, Vk.maxAnisotropy)) : 1;
        // Vulkan has no unmipmapped mode; this range always picks the base level and still tells magnification from minification.
        float minLod = mipmapped ? Math.max(0f, p.minLod) : 0f, maxLod = mipmapped ? Math.max(minLod, p.maxLod) : 0.25f;
        float bias = mipmapped && LOD_BIAS ? Math.clamp(p.lodBias, -15f, 15f) : 0f;
        int s = wrap(p.wrapS), t = wrap(p.wrapT), r = wrap(p.wrapR);
        int edge = VK12.VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_BORDER, border = 0;
        // shortcut: only the three colors every Vulkan device has, use VK_EXT_custom_border_color if a mod needs others
        if ((s == edge || t == edge || r == edge) && p.borderColor[3] >= 0.5f) border = p.borderColor[0] + p.borderColor[1] + p.borderColor[2] >= 1.5f ? 2 : 1;

        int bits = (linearMin ? 1 : 0) | (linearMip ? 2 : 0) | (linearMag ? 4 : 0) | s << 3 | t << 6 | r << 9 | (compare ? 8 | p.compareFunc & 7 : 0) << 12 | anisotropy << 16
                | border << 21 | ((kind & INTEGER) != 0 ? 1 << 23 : 0);
        long key = (long) bits << 32 | Float.floatToRawIntBits(bias) & 0xFFFFFFFFL;
        long lods = (long) Float.floatToRawIntBits(minLod) << 32 | Float.floatToRawIntBits(maxLod) & 0xFFFFFFFFL;
        long handle = 0;
        for (int i = 0; i < samplerCount; i++) {
            if (samplerKeys[i * 2] == key && samplerKeys[i * 2 + 1] == lods) {
                handle = samplerHandles[i];
                break;
            }
        }
        if (handle == 0) {
            try (MemoryStack stack = MemoryStack.stackPush()) {
                VkSamplerCreateInfo info = VkSamplerCreateInfo.calloc(stack).sType$Default()
                        .minFilter(linearMin ? VK12.VK_FILTER_LINEAR : VK12.VK_FILTER_NEAREST).magFilter(linearMag ? VK12.VK_FILTER_LINEAR : VK12.VK_FILTER_NEAREST)
                        .mipmapMode(linearMip ? VK12.VK_SAMPLER_MIPMAP_MODE_LINEAR : VK12.VK_SAMPLER_MIPMAP_MODE_NEAREST)
                        .addressModeU(s).addressModeV(t).addressModeW(r).mipLodBias(bias).minLod(minLod).maxLod(maxLod)
                        .anisotropyEnable(anisotropy > 1).maxAnisotropy(anisotropy)
                        .compareEnable(compare).compareOp(compare ? p.compareFunc & 7 : 0)
                        .borderColor(border * 2 + ((kind & INTEGER) != 0 ? 1 : 0));
                LongBuffer out = stack.mallocLong(1);
                Vk.check(VK12.vkCreateSampler(Vk.device, info, null, out), "create a sampler");
                handle = out.get(0);
            }
            if (samplerCount == samplerHandles.length) {
                samplerHandles = Arrays.copyOf(samplerHandles, samplerCount * 2);
                samplerKeys = Arrays.copyOf(samplerKeys, samplerCount * 4);
            }
            samplerKeys[samplerCount * 2] = key;
            samplerKeys[samplerCount * 2 + 1] = lods;
            samplerHandles[samplerCount++] = handle;
        }
        if (common) {
            p.sampler = handle;
            p.samplerDirty = false;
        }
        return handle;
    }

    /** View of the buffer behind GL_TEXTURE_BUFFER on a unit. */
    public static long texelView(int unit) {
        GlTexture texture = GlState.textures[unit * GlState.TARGETS + GlState.T_BUFFER];
        GlBuffer buffer = texture == null ? null : texture.texelBuffer;
        if (buffer == null || buffer.vkBuffer == 0) return dummyTexelView();
        buffer.lastUsed = Frames.serial;
        if (texture.texelView != 0 && texture.texelVersion == buffer.version) return texture.texelView;
        if (texture.texelView != 0) destroyTexelView(texture);
        long size = texture.texelSize == 0 ? buffer.size : Math.min(texture.texelSize, buffer.size - texture.texelOffset);
        size -= size % PixelFormats.texelSize(texture);
        if (size <= 0) return dummyTexelView();
        texture.texelVersion = buffer.version;
        return texture.texelView = createTexelView(buffer.vkBuffer, buffer.offset + texture.texelOffset, size, texture.vkFormat);
    }

    private static long dummyTexelView() {
        if (dummyTexelView == 0) {
            Memory.createBuffer(256, true, false);
            for (int i = 0; i < 64; i++) memPutInt(Memory.mapped + i * 4L, 0);
            dummyTexelView = createTexelView(Memory.handle, 0, 256, VK12.VK_FORMAT_R8G8B8A8_UNORM);
        }
        return dummyTexelView;
    }

    private static long createTexelView(long buffer, long offset, long size, int format) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            LongBuffer out = stack.mallocLong(1);
            Vk.check(VK12.vkCreateBufferView(Vk.device, VkBufferViewCreateInfo.calloc(stack).sType$Default().buffer(buffer).offset(offset).range(size).format(format), null, out),
                    "create a buffer view");
            return out.get(0);
        }
    }

    private static void destroyTexelView(GlTexture texture) {
        long view = texture.texelView;
        texture.texelView = 0;
        Frames.defer(() -> VK12.vkDestroyBufferView(Vk.device, view, null));
    }

    public static void glTexBuffer(int target, int internalFormat, int buffer) {
        texelBuffer(bound(target), internalFormat, buffer, 0, 0);
    }

    public static void glTexBufferRange(int target, int internalFormat, int buffer, long offset, long size) {
        texelBuffer(bound(target), internalFormat, buffer, offset, size);
    }

    public static void glTextureBuffer(int texture, int internalFormat, int buffer) {
        texelBuffer(named(texture), internalFormat, buffer, 0, 0);
    }

    public static void glTextureBufferRange(int texture, int internalFormat, int buffer, long offset, long size) {
        texelBuffer(named(texture), internalFormat, buffer, offset, size);
    }

    // shortcut: three-component formats read as four components, which only a few GPUs can do otherwise
    private static void texelBuffer(GlTexture texture, int internalFormat, int buffer, long offset, long size) {
        PixelFormats.Format format = PixelFormats.of(internalFormat);
        if (texture == null) return;
        if (format == null || format.planes() != PixelFormats.COLOR || format.block() != 0) {
            error(GL11C.GL_INVALID_ENUM);
            return;
        }
        if (texture.texelView != 0) destroyTexelView(texture);
        texture.format = format;
        texture.vkFormat = format.vk();
        texture.internalFormat = internalFormat;
        texture.texelBuffer = GlBuffers.get(buffer);
        texture.texelOffset = offset;
        texture.texelSize = size;
        changed(texture);
    }

    private static int fullChain(int width, int height, int depth) {
        return 32 - Integer.numberOfLeadingZeros(Math.max(width, Math.max(height, depth)));
    }

    /**
     * Makes sure a level exists with the given size. Images get the levels GL_TEXTURE_MAX_LEVEL allows if it was set, else one
     * level until a second one is defined, so textures without mipmaps stay small. False when the level cannot be part of the texture.
     */
    private static boolean define(GlTexture texture, int level, int internalFormat, int clientFormat, int width, int height, int slices) {
        boolean volume = texture.target == GL12C.GL_TEXTURE_3D;
        PixelFormats.Format format = PixelFormats.of(internalFormat), current = texture.format;
        boolean fits = texture.image != 0 && current.vk() == format.vk() && current.view() == format.view() && current.base() == format.base() && width == Math.max(1, texture.width >> level) && height == Math.max(1, texture.height >> level)
                && slices == (volume ? Math.max(1, texture.depth >> level) : texture.target == GL13C.GL_TEXTURE_CUBE_MAP ? 1 : texture.layers);
        // A level that does not belong to the existing chain would make the texture incomplete; keep the usable part.
        if (!fits && level > 0 && (texture.definedLevels & 1) != 0) return false;
        if (!fits || level >= texture.levels) {
            int baseWidth = fits ? texture.width : width << level, baseHeight = fits ? texture.height : texture.target == GL11C.GL_TEXTURE_1D ? 1 : height << level;
            int baseSlices = fits ? volume ? texture.depth : texture.layers : volume ? slices << level : slices;
            int chain = texture.target == GL31C.GL_TEXTURE_RECTANGLE ? 1 : fullChain(baseWidth, baseHeight, volume ? baseSlices : 1);
            boolean limited = texture.maxLevel != 1000;
            int levels = limited ? Math.min(chain, texture.maxLevel + 1) : level > 0 || texture.generateMipmap ? chain : 1;
            levels = Math.max(levels, Math.min(level + 1, chain));
            if (fits) reallocate(texture, levels);
            else storage(texture, internalFormat, clientFormat, baseWidth, baseHeight, baseSlices, levels);
        }
        if ((texture.definedLevels >> level & 1) == 0) {
            texture.definedLevels |= 1 << level;
            levelsChanged(texture);
        }
        return true;
    }

    private static boolean proxy(int target) {
        return target == GL11C.GL_PROXY_TEXTURE_1D || target == GL11C.GL_PROXY_TEXTURE_2D || target == GL12C.GL_PROXY_TEXTURE_3D || target == GL13C.GL_PROXY_TEXTURE_CUBE_MAP
                || target == GL30C.GL_PROXY_TEXTURE_2D_ARRAY || target == GL31C.GL_PROXY_TEXTURE_RECTANGLE;
    }

    /** Shared checks of glTexImage, glCompressedTexImage and glCopyTexImage. False when the call is finished. */
    private static boolean prepare(int target, GlTexture texture, int level, PixelFormats.Format format, int width, int height, int slices) {
        int limit = target == GL12C.GL_TEXTURE_3D || target == GL12C.GL_PROXY_TEXTURE_3D ? Math.min(2048, Vk.maxTextureSize) : Vk.maxTextureSize;
        boolean valid = format != null && level >= 0 && level < 31 && width >= 0 && height >= 0 && slices >= 0 && width <= limit >> level && height <= limit >> level && slices <= 2048;
        if (proxy(target)) {
            PROXY.format = valid ? format : null;
            PROXY.internalFormat = valid ? format.internal() : 0;
            PROXY.vkFormat = valid ? format.vk() : 0;
            PROXY.width = valid ? width : 0;
            PROXY.height = valid ? height : 0;
            PROXY.depth = valid ? slices : 0;
            return false;
        }
        if (texture == null) return false;
        if (!valid || texture.immutable) {
            error(valid ? GL11C.GL_INVALID_OPERATION : GL11C.GL_INVALID_VALUE);
            return false;
        }
        if (width == 0 || height == 0 || slices == 0) {
            if (level == 0) release(texture);
            return false;
        }
        return true;
    }

    private static void image(int target, GlTexture texture, int level, int internalFormat, int width, int height, int slices, int format, int type, long pixels) {
        if (PixelFormats.clientOrder(format) == 0 || PixelFormats.typeSize(type) == 0) {
            error(GL11C.GL_INVALID_ENUM);
            return;
        }
        PixelFormats.Format wanted = PixelFormats.of(internalFormat);
        // shortcut: pixels for a block format stay uncompressed, compress them if memory use becomes a problem
        if (wanted != null && wanted.block() != 0) {
            internalFormat = wanted.base() == GL11C.GL_RGB ? GL11C.GL_RGB8 : GL11C.GL_RGBA8;
            wanted = PixelFormats.of(internalFormat);
        }
        if (!prepare(target, texture, level, wanted, width, height, slices)) return;
        if (!define(texture, level, internalFormat, format, width, height, slices)) return;
        PixelTransfer.upload(texture, level, 0, 0, PixelTransfer.faceOf(target), width, height, slices, format, type, pixels);
        uploaded(texture, level);
    }

    private static void uploaded(GlTexture texture, int level) {
        if (texture.generateMipmap && level == texture.baseLevel) PixelTransfer.generateMipmap(texture);
    }

    private static GlTexture boundOrProxy(int target) {
        return proxy(target) ? null : bound(target);
    }

    public static void nglTexImage1D(int target, int level, int internalFormat, int width, int border, int format, int type, long pixels) {
        image(target, boundOrProxy(target), level, internalFormat, width, 1, 1, format, type, pixels);
    }

    public static void nglTexImage2D(int target, int level, int internalFormat, int width, int height, int border, int format, int type, long pixels) {
        image(target, boundOrProxy(target), level, internalFormat, width, height, 1, format, type, pixels);
    }

    public static void nglTexImage3D(int target, int level, int internalFormat, int width, int height, int depth, int border, int format, int type, long pixels) {
        image(target, boundOrProxy(target), level, internalFormat, width, height, depth, format, type, pixels);
    }

    public static void nglTextureImage2D(int texture, int target, int level, int internalFormat, int width, int height, int border, int format, int type, long pixels) {
        GlTexture named = get(texture) == null && texture > 0 ? create(texture) : named(texture);
        if (named == null) return;
        if (named.target == 0) target(named, slot(target) == GlState.T_CUBE ? GL13C.GL_TEXTURE_CUBE_MAP : target);
        image(target, named, level, internalFormat, width, height, 1, format, type, pixels);
    }

    // shortcut: multisample textures have one sample, see GlFramebuffers.glRenderbufferStorageMultisample
    public static void glTexImage2DMultisample(int target, int samples, int internalFormat, int width, int height, boolean fixedLocations) {
        image(target, bound(target), 0, internalFormat, width, height, 1, clientFormat(internalFormat), GL11C.GL_UNSIGNED_BYTE, 0);
    }

    public static void glTexImage3DMultisample(int target, int samples, int internalFormat, int width, int height, int depth, boolean fixedLocations) {
        image(target, bound(target), 0, internalFormat, width, height, depth, clientFormat(internalFormat), GL11C.GL_UNSIGNED_BYTE, 0);
    }

    private static int clientFormat(int internalFormat) {
        PixelFormats.Format format = PixelFormats.of(internalFormat);
        return format != null && format.planes() != PixelFormats.COLOR ? GL11C.GL_DEPTH_COMPONENT : GL11C.GL_RGBA;
    }

    private static void subImage(GlTexture texture, int level, int x, int y, int z, int width, int height, int depth, int format, int type, long pixels) {
        if (texture == null) return;
        PixelTransfer.upload(texture, level, x, y, z, width, height, depth, format, type, pixels);
        uploaded(texture, level);
    }

    public static void nglTexSubImage1D(int target, int level, int x, int width, int format, int type, long pixels) {
        subImage(bound(target), level, x, 0, 0, width, 1, 1, format, type, pixels);
    }

    public static void nglTexSubImage2D(int target, int level, int x, int y, int width, int height, int format, int type, long pixels) {
        subImage(bound(target), level, x, y, PixelTransfer.faceOf(target), width, height, 1, format, type, pixels);
    }

    public static void nglTexSubImage3D(int target, int level, int x, int y, int z, int width, int height, int depth, int format, int type, long pixels) {
        subImage(bound(target), level, x, y, z, width, height, depth, format, type, pixels);
    }

    public static void nglTextureSubImage1D(int texture, int level, int x, int width, int format, int type, long pixels) {
        subImage(named(texture), level, x, 0, 0, width, 1, 1, format, type, pixels);
    }

    public static void nglTextureSubImage2D(int texture, int level, int x, int y, int width, int height, int format, int type, long pixels) {
        subImage(named(texture), level, x, y, 0, width, height, 1, format, type, pixels);
    }

    public static void nglTextureSubImage2D(int texture, int target, int level, int x, int y, int width, int height, int format, int type, long pixels) {
        subImage(named(texture), level, x, y, PixelTransfer.faceOf(target), width, height, 1, format, type, pixels);
    }

    public static void nglTextureSubImage3D(int texture, int level, int x, int y, int z, int width, int height, int depth, int format, int type, long pixels) {
        subImage(named(texture), level, x, y, z, width, height, depth, format, type, pixels);
    }

    private static void compressedImage(int target, int level, int internalFormat, int width, int height, int slices, int size, long pixels) {
        PixelFormats.Format format = PixelFormats.of(internalFormat);
        if (format == null || format.block() == 0) {
            error(GL11C.GL_INVALID_ENUM);
            return;
        }
        GlTexture texture = boundOrProxy(target);
        if (!prepare(target, texture, level, format, width, height, slices)) return;
        if (!define(texture, level, internalFormat, 0, width, height, slices)) return;
        PixelTransfer.uploadCompressed(texture, level, 0, 0, PixelTransfer.faceOf(target), width, height, slices, size, pixels);
    }

    public static void nglCompressedTexImage1D(int target, int level, int internalFormat, int width, int border, int size, long pixels) {
        compressedImage(target, level, internalFormat, width, 1, 1, size, pixels);
    }

    public static void nglCompressedTexImage2D(int target, int level, int internalFormat, int width, int height, int border, int size, long pixels) {
        compressedImage(target, level, internalFormat, width, height, 1, size, pixels);
    }

    public static void nglCompressedTexImage3D(int target, int level, int internalFormat, int width, int height, int depth, int border, int size, long pixels) {
        compressedImage(target, level, internalFormat, width, height, depth, size, pixels);
    }

    private static void compressedSubImage(GlTexture texture, int level, int x, int y, int z, int width, int height, int depth, int size, long pixels) {
        if (texture == null) return;
        if (texture.image == 0 || texture.format.block() == 0) error(GL11C.GL_INVALID_OPERATION);
        else PixelTransfer.uploadCompressed(texture, level, x, y, z, width, height, depth, size, pixels);
    }

    public static void nglCompressedTexSubImage1D(int target, int level, int x, int width, int format, int size, long pixels) {
        compressedSubImage(bound(target), level, x, 0, 0, width, 1, 1, size, pixels);
    }

    public static void nglCompressedTexSubImage2D(int target, int level, int x, int y, int width, int height, int format, int size, long pixels) {
        compressedSubImage(bound(target), level, x, y, PixelTransfer.faceOf(target), width, height, 1, size, pixels);
    }

    public static void nglCompressedTexSubImage3D(int target, int level, int x, int y, int z, int width, int height, int depth, int format, int size, long pixels) {
        compressedSubImage(bound(target), level, x, y, z, width, height, depth, size, pixels);
    }

    public static void nglCompressedTextureSubImage1D(int texture, int level, int x, int width, int format, int size, long pixels) {
        compressedSubImage(named(texture), level, x, 0, 0, width, 1, 1, size, pixels);
    }

    public static void nglCompressedTextureSubImage2D(int texture, int level, int x, int y, int width, int height, int format, int size, long pixels) {
        compressedSubImage(named(texture), level, x, y, 0, width, height, 1, size, pixels);
    }

    public static void nglCompressedTextureSubImage3D(int texture, int level, int x, int y, int z, int width, int height, int depth, int format, int size, long pixels) {
        compressedSubImage(named(texture), level, x, y, z, width, height, depth, size, pixels);
    }

    private static void immutableStorage(GlTexture texture, int levels, int internalFormat, int width, int height, int slices) {
        PixelFormats.Format format = PixelFormats.of(internalFormat);
        if (texture == null || !prepare(texture.target, texture, 0, format, width, height, slices)) return;
        int chain = fullChain(width, height, texture.target == GL12C.GL_TEXTURE_3D ? slices : 1);
        if (levels < 1 || levels > chain) {
            error(levels < 1 ? GL11C.GL_INVALID_VALUE : GL11C.GL_INVALID_OPERATION);
            return;
        }
        // BGRA is what 1.8 code uploads nearly always, and storage calls do not say.
        storage(texture, internalFormat, GL12C.GL_BGRA, width, height, slices, levels);
        texture.definedLevels = (1 << levels) - 1;
        texture.immutable = true;
    }

    public static void glTexStorage1D(int target, int levels, int internalFormat, int width) {
        immutableStorage(bound(target), levels, internalFormat, width, 1, 1);
    }

    public static void glTexStorage2D(int target, int levels, int internalFormat, int width, int height) {
        immutableStorage(bound(target), levels, internalFormat, width, height, 1);
    }

    public static void glTexStorage3D(int target, int levels, int internalFormat, int width, int height, int depth) {
        immutableStorage(bound(target), levels, internalFormat, width, height, depth);
    }

    public static void glTexStorage2DMultisample(int target, int samples, int internalFormat, int width, int height, boolean fixedLocations) {
        immutableStorage(bound(target), 1, internalFormat, width, height, 1);
    }

    public static void glTexStorage3DMultisample(int target, int samples, int internalFormat, int width, int height, int depth, boolean fixedLocations) {
        immutableStorage(bound(target), 1, internalFormat, width, height, depth);
    }

    public static void glTextureStorage1D(int texture, int levels, int internalFormat, int width) {
        immutableStorage(named(texture), levels, internalFormat, width, 1, 1);
    }

    public static void glTextureStorage2D(int texture, int levels, int internalFormat, int width, int height) {
        immutableStorage(named(texture), levels, internalFormat, width, height, 1);
    }

    public static void glTextureStorage3D(int texture, int levels, int internalFormat, int width, int height, int depth) {
        immutableStorage(named(texture), levels, internalFormat, width, height, depth);
    }

    public static void glTextureStorage2DMultisample(int texture, int samples, int internalFormat, int width, int height, boolean fixedLocations) {
        immutableStorage(named(texture), 1, internalFormat, width, height, 1);
    }

    public static void glTextureStorage3DMultisample(int texture, int samples, int internalFormat, int width, int height, int depth, boolean fixedLocations) {
        immutableStorage(named(texture), 1, internalFormat, width, height, depth);
    }

    private static void copySubImage(GlTexture texture, int level, int x, int y, int z, int sourceX, int sourceY, int width, int height) {
        if (texture == null) return;
        if (texture.image == 0 || level < 0 || level >= texture.levels || width < 0 || height < 0) {
            error(texture.image == 0 ? GL11C.GL_INVALID_OPERATION : GL11C.GL_INVALID_VALUE);
            return;
        }
        GlFramebuffer framebuffer = GlState.readFramebuffer;
        boolean depth = texture.format.planes() != PixelFormats.COLOR;
        GlTexture source = depth ? GlFramebuffers.depthAttachment(framebuffer) : GlFramebuffers.readColor(framebuffer);
        if (source == null) {
            error(GL11C.GL_INVALID_OPERATION);
            return;
        }
        int planes = depth ? source.format.planes() & texture.format.planes() : PixelFormats.COLOR;
        PixelTransfer.blit(source, depth ? framebuffer.depthLevel : framebuffer.colorLevel[framebuffer.readBuffer], depth ? framebuffer.depthLayer : framebuffer.colorLayer[framebuffer.readBuffer],
                texture, level, z, sourceX, sourceY, sourceX + width, sourceY + height, x, y, x + width, y + height, planes, false, false);
        uploaded(texture, level);
    }

    private static void copyImage(int target, int level, int internalFormat, int x, int y, int width, int height) {
        if (GlLists.recording && GlLists.add(() -> copyImage(target, level, internalFormat, x, y, width, height))) return;
        GlTexture texture = bound(target);
        if (texture == null || !prepare(target, texture, level, PixelFormats.of(internalFormat), width, height, 1)) return;
        if (!define(texture, level, internalFormat, 0, width, height, 1)) return;
        copySubImage(texture, level, 0, 0, PixelTransfer.faceOf(target), x, y, width, height);
    }

    public static void glCopyTexImage1D(int target, int level, int internalFormat, int x, int y, int width, int border) {
        copyImage(target, level, internalFormat, x, y, width, 1);
    }

    public static void glCopyTexImage2D(int target, int level, int internalFormat, int x, int y, int width, int height, int border) {
        copyImage(target, level, internalFormat, x, y, width, height);
    }

    public static void glCopyTexSubImage1D(int target, int level, int x, int sourceX, int sourceY, int width) {
        if (GlLists.recording && GlLists.add(() -> glCopyTexSubImage1D(target, level, x, sourceX, sourceY, width))) return;
        copySubImage(bound(target), level, x, 0, 0, sourceX, sourceY, width, 1);
    }

    public static void glCopyTexSubImage2D(int target, int level, int x, int y, int sourceX, int sourceY, int width, int height) {
        if (GlLists.recording && GlLists.add(() -> glCopyTexSubImage2D(target, level, x, y, sourceX, sourceY, width, height))) return;
        copySubImage(bound(target), level, x, y, PixelTransfer.faceOf(target), sourceX, sourceY, width, height);
    }

    public static void glCopyTexSubImage3D(int target, int level, int x, int y, int z, int sourceX, int sourceY, int width, int height) {
        if (GlLists.recording && GlLists.add(() -> glCopyTexSubImage3D(target, level, x, y, z, sourceX, sourceY, width, height))) return;
        copySubImage(bound(target), level, x, y, z, sourceX, sourceY, width, height);
    }

    public static void glCopyTextureSubImage1D(int texture, int level, int x, int sourceX, int sourceY, int width) {
        copySubImage(named(texture), level, x, 0, 0, sourceX, sourceY, width, 1);
    }

    public static void glCopyTextureSubImage2D(int texture, int level, int x, int y, int sourceX, int sourceY, int width, int height) {
        copySubImage(named(texture), level, x, y, 0, sourceX, sourceY, width, height);
    }

    public static void glCopyTextureSubImage3D(int texture, int level, int x, int y, int z, int sourceX, int sourceY, int width, int height) {
        copySubImage(named(texture), level, x, y, z, sourceX, sourceY, width, height);
    }

    private static void getImage(GlTexture texture, int level, int first, int slices, int format, int type, long pixels) {
        if (texture == null) return;
        if (texture.image == 0 || level < 0 || level >= texture.levels) {
            if (level < 0) error(GL11C.GL_INVALID_VALUE);
            return;
        }
        PixelTransfer.download(texture, level, 0, 0, first, Math.max(1, texture.width >> level), Math.max(1, texture.height >> level), slices, format, type, pixels);
    }

    public static void nglGetTexImage(int target, int level, int format, int type, long pixels) {
        GlTexture texture = bound(target);
        if (texture == null) return;
        boolean cube = texture.target == GL13C.GL_TEXTURE_CUBE_MAP;
        getImage(texture, level, PixelTransfer.faceOf(target), cube ? 1 : PixelTransfer.slices(texture, level), format, type, pixels);
    }

    public static void nglGetnTexImage(int target, int level, int format, int type, int size, long pixels) {
        nglGetTexImage(target, level, format, type, pixels);
    }

    public static void nglGetTextureImage(int texture, int level, int format, int type, int size, long pixels) {
        GlTexture named = named(texture);
        if (named != null) getImage(named, level, 0, PixelTransfer.slices(named, level), format, type, pixels);
    }

    public static void nglGetTextureSubImage(int texture, int level, int x, int y, int z, int width, int height, int depth, int format, int type, int size, long pixels) {
        GlTexture named = named(texture);
        if (named == null) return;
        if (named.image == 0 || level < 0 || level >= named.levels || z < 0 || z + depth > PixelTransfer.slices(named, level)) error(GL11C.GL_INVALID_VALUE);
        else PixelTransfer.download(named, level, x, y, z, width, height, depth, format, type, pixels);
    }

    private static void getCompressed(GlTexture texture, int level, long pixels) {
        if (texture == null) return;
        if (texture.image == 0 || texture.format.block() == 0 || level < 0 || level >= texture.levels) error(GL11C.GL_INVALID_OPERATION);
        else PixelTransfer.downloadCompressed(texture, level, pixels);
    }

    public static void nglGetCompressedTexImage(int target, int level, long pixels) {
        getCompressed(bound(target), level, pixels);
    }

    public static void nglGetnCompressedTexImage(int target, int level, int size, long pixels) {
        getCompressed(bound(target), level, pixels);
    }

    public static void nglGetCompressedTextureImage(int texture, int level, int size, long pixels) {
        getCompressed(named(texture), level, pixels);
    }

    public static void glGenerateMipmap(int target) {
        GlTexture texture = bound(target);
        if (texture != null) PixelTransfer.generateMipmap(texture);
    }

    public static void glGenerateTextureMipmap(int texture) {
        GlTexture named = named(texture);
        if (named != null) PixelTransfer.generateMipmap(named);
    }

    public static void glGenerateTextureMipmap(int texture, int target) {
        glGenerateTextureMipmap(texture);
    }

    // shortcut: clears every level of the texture, which is right for the single-level textures it is used on
    public static void nglClearTexImage(int texture, int level, int format, int type, long data) {
        GlTexture named = named(texture);
        if (named == null || named.image == 0 || named.format.block() != 0) return;
        if (Passes.renders(named)) Passes.end();
        PixelTransfer.flush(named);
        named.pendingClear = named.format.planes();
        named.clearLevel = -1;
        Arrays.fill(named.clearColor, 0);
        named.clearDepth = named.clearStencil = 0;
        if (data != 0 && named.format.planes() == PixelFormats.COLOR) PixelConvert.clearValue(data, format, type, named.format.integer(), named.clearColor);
        else if (data != 0) {
            int[] depth = new int[4];
            PixelConvert.clearValue(data, format, type, false, depth);
            named.clearDepth = Float.intBitsToFloat(depth[0]);
        }
        GlState.dirty |= Dirty.DESCRIPTORS;
    }

    public static void glInvalidateTexImage(int texture, int level) {
    }

    public static void glInvalidateTexSubImage(int texture, int level, int x, int y, int z, int width, int height, int depth) {
    }

    private static int swizzleIndex(int value) {
        return switch (value) {
            case GL11C.GL_ZERO -> 4;
            case GL11C.GL_ONE -> 5;
            default -> Math.clamp(value - GL11C.GL_RED, 0, 3);
        };
    }

    private static int swizzleValue(int index) {
        return index == 4 ? GL11C.GL_ZERO : index == 5 ? GL11C.GL_ONE : GL11C.GL_RED + index;
    }

    /** One scalar parameter of a texture or sampler object, given both as an int and as a float. */
    private static void parameter(GlTexture p, int name, int i, float f) {
        if (p == null) return;
        switch (name) {
            case GL11C.GL_TEXTURE_MIN_FILTER -> {
                if (p.minFilter == i) return;
                p.minFilter = i;
            }
            case GL11C.GL_TEXTURE_MAG_FILTER -> {
                if (p.magFilter == i) return;
                p.magFilter = i;
            }
            case GL11C.GL_TEXTURE_WRAP_S -> {
                if (p.wrapS == i) return;
                p.wrapS = i;
            }
            case GL11C.GL_TEXTURE_WRAP_T -> {
                if (p.wrapT == i) return;
                p.wrapT = i;
            }
            case GL12C.GL_TEXTURE_WRAP_R -> {
                if (p.wrapR == i) return;
                p.wrapR = i;
            }
            case GL12C.GL_TEXTURE_MIN_LOD -> {
                if (p.minLod == f) return;
                p.minLod = f;
            }
            case GL12C.GL_TEXTURE_MAX_LOD -> {
                if (p.maxLod == f) return;
                p.maxLod = f;
            }
            case GL14C.GL_TEXTURE_LOD_BIAS -> {
                if (p.lodBias == f) return;
                p.lodBias = f;
            }
            case ARBTextureFilterAnisotropic.GL_TEXTURE_MAX_ANISOTROPY -> {
                if (f < 1f) error(GL11C.GL_INVALID_VALUE);
                if (p.anisotropy == f || f < 1f) return;
                p.anisotropy = f;
            }
            case GL14C.GL_TEXTURE_COMPARE_MODE -> {
                if (p.compareMode == i) return;
                p.compareMode = i;
            }
            case GL14C.GL_TEXTURE_COMPARE_FUNC -> {
                if (p.compareFunc == i) return;
                p.compareFunc = i;
            }
            case GL12C.GL_TEXTURE_BASE_LEVEL, GL12C.GL_TEXTURE_MAX_LEVEL -> {
                if (i < 0) {
                    error(GL11C.GL_INVALID_VALUE);
                    return;
                }
                if (name == GL12C.GL_TEXTURE_BASE_LEVEL) p.baseLevel = i;
                else p.maxLevel = i;
                levelsChanged(p);
                return;
            }
            case GL14.GL_DEPTH_TEXTURE_MODE -> {
                p.depthMode = i;
                levelsChanged(p);
                return;
            }
            case GL33C.GL_TEXTURE_SWIZZLE_R, GL33C.GL_TEXTURE_SWIZZLE_G, GL33C.GL_TEXTURE_SWIZZLE_B, GL33C.GL_TEXTURE_SWIZZLE_A -> {
                int shift = (name - GL33C.GL_TEXTURE_SWIZZLE_R) * 3;
                p.swizzle = p.swizzle & ~(7 << shift) | swizzleIndex(i) << shift;
                levelsChanged(p);
                return;
            }
            case GL14.GL_GENERATE_MIPMAP -> {
                p.generateMipmap = i != 0;
                return;
            }
            // Priority, sRGB decode and the depth/stencil read mode change nothing here.
            case GL11.GL_TEXTURE_PRIORITY, 0x8A48, 0x90EA -> {
                return;
            }
            default -> {
                error(GL11C.GL_INVALID_ENUM);
                return;
            }
        }
        p.samplerDirty = true;
        changed(p);
    }

    private static void border(GlTexture p, float r, float g, float b, float a) {
        p.borderColor[0] = r;
        p.borderColor[1] = g;
        p.borderColor[2] = b;
        p.borderColor[3] = a;
        p.samplerDirty = true;
        changed(p);
    }

    private static void parameters(GlTexture p, int name, long values, boolean floats, boolean raw) {
        if (p == null) return;
        if (name == GL11C.GL_TEXTURE_BORDER_COLOR) {
            float scale = raw ? 1f : 1f / Integer.MAX_VALUE;
            if (floats) border(p, memGetFloat(values), memGetFloat(values + 4), memGetFloat(values + 8), memGetFloat(values + 12));
            else border(p, memGetInt(values) * scale, memGetInt(values + 4) * scale, memGetInt(values + 8) * scale, memGetInt(values + 12) * scale);
        } else if (name == GL33C.GL_TEXTURE_SWIZZLE_RGBA) {
            for (int i = 0; i < 4; i++) {
                long at = values + i * 4L;
                parameter(p, GL33C.GL_TEXTURE_SWIZZLE_R + i, floats ? (int) memGetFloat(at) : memGetInt(at), 0);
            }
        } else if (floats) {
            parameter(p, name, (int) memGetFloat(values), memGetFloat(values));
        } else {
            parameter(p, name, memGetInt(values), memGetInt(values));
        }
    }

    public static void glTexParameteri(int target, int name, int value) {
        if (GlLists.recording && GlLists.add(() -> glTexParameteri(target, name, value))) return;
        parameter(bound(target), name, value, value);
    }

    public static void glTexParameterf(int target, int name, float value) {
        if (GlLists.recording && GlLists.add(() -> glTexParameterf(target, name, value))) return;
        parameter(bound(target), name, (int) value, value);
    }

    public static void nglTexParameteriv(int target, int name, long values) {
        if (GlLists.recording) {
            boolean four = name == GL11C.GL_TEXTURE_BORDER_COLOR || name == GL33C.GL_TEXTURE_SWIZZLE_RGBA;
            int x = memGetInt(values), y = four ? memGetInt(values + 4) : 0, z = four ? memGetInt(values + 8) : 0, w = four ? memGetInt(values + 12) : 0;
            if (GlLists.add(() -> {
                try (MemoryStack stack = MemoryStack.stackPush()) {
                    nglTexParameteriv(target, name, memAddress(stack.ints(x, y, z, w)));
                }
            })) return;
        }
        parameters(bound(target), name, values, false, false);
    }

    public static void nglTexParameterfv(int target, int name, long values) {
        if (GlLists.recording) {
            boolean four = name == GL11C.GL_TEXTURE_BORDER_COLOR || name == GL33C.GL_TEXTURE_SWIZZLE_RGBA;
            int x = memGetInt(values), y = four ? memGetInt(values + 4) : 0, z = four ? memGetInt(values + 8) : 0, w = four ? memGetInt(values + 12) : 0;
            if (GlLists.add(() -> {
                try (MemoryStack stack = MemoryStack.stackPush()) {
                    nglTexParameterfv(target, name, memAddress(stack.ints(x, y, z, w)));
                }
            })) return;
        }
        parameters(bound(target), name, values, true, false);
    }

    public static void nglTexParameterIiv(int target, int name, long values) {
        parameters(bound(target), name, values, false, true);
    }

    public static void nglTexParameterIuiv(int target, int name, long values) {
        parameters(bound(target), name, values, false, true);
    }

    public static void glTextureParameteri(int texture, int name, int value) {
        parameter(named(texture), name, value, value);
    }

    public static void glTextureParameteri(int texture, int target, int name, int value) {
        parameter(named(texture), name, value, value);
    }

    public static void glTextureParameterf(int texture, int name, float value) {
        parameter(named(texture), name, (int) value, value);
    }

    public static void glTextureParameterf(int texture, int target, int name, float value) {
        parameter(named(texture), name, (int) value, value);
    }

    public static void nglTextureParameteriv(int texture, int name, long values) {
        parameters(named(texture), name, values, false, false);
    }

    public static void nglTextureParameterfv(int texture, int name, long values) {
        parameters(named(texture), name, values, true, false);
    }

    public static void nglTextureParameterIiv(int texture, int name, long values) {
        parameters(named(texture), name, values, false, true);
    }

    public static void nglTextureParameterIuiv(int texture, int name, long values) {
        parameters(named(texture), name, values, false, true);
    }

    private static void put(long out, float value, boolean floats) {
        if (floats) memPutFloat(out, value);
        else memPutInt(out, Math.round(value));
    }

    private static void getParameters(GlTexture p, int name, long out, boolean floats, boolean raw) {
        if (p == null) return;
        if (name == GL11C.GL_TEXTURE_BORDER_COLOR) {
            for (int i = 0; i < 4; i++) {
                if (floats || raw) put(out + i * 4L, p.borderColor[i], floats);
                else memPutInt(out + i * 4L, (int) (p.borderColor[i] * (double) Integer.MAX_VALUE));
            }
            return;
        }
        if (name == GL33C.GL_TEXTURE_SWIZZLE_RGBA) {
            for (int i = 0; i < 4; i++) put(out + i * 4L, swizzleValue(p.swizzle >> i * 3 & 7), floats);
            return;
        }
        float value = switch (name) {
            case GL11C.GL_TEXTURE_MIN_FILTER -> p.minFilter;
            case GL11C.GL_TEXTURE_MAG_FILTER -> p.magFilter;
            case GL11C.GL_TEXTURE_WRAP_S -> p.wrapS;
            case GL11C.GL_TEXTURE_WRAP_T -> p.wrapT;
            case GL12C.GL_TEXTURE_WRAP_R -> p.wrapR;
            case GL12C.GL_TEXTURE_MIN_LOD -> p.minLod;
            case GL12C.GL_TEXTURE_MAX_LOD -> p.maxLod;
            case GL14C.GL_TEXTURE_LOD_BIAS -> p.lodBias;
            case ARBTextureFilterAnisotropic.GL_TEXTURE_MAX_ANISOTROPY -> p.anisotropy;
            case GL14C.GL_TEXTURE_COMPARE_MODE -> p.compareMode;
            case GL14C.GL_TEXTURE_COMPARE_FUNC -> p.compareFunc;
            case GL12C.GL_TEXTURE_BASE_LEVEL -> p.baseLevel;
            case GL12C.GL_TEXTURE_MAX_LEVEL -> p.maxLevel;
            case GL14.GL_DEPTH_TEXTURE_MODE -> p.depthMode;
            case GL33C.GL_TEXTURE_SWIZZLE_R, GL33C.GL_TEXTURE_SWIZZLE_G, GL33C.GL_TEXTURE_SWIZZLE_B, GL33C.GL_TEXTURE_SWIZZLE_A ->
                swizzleValue(p.swizzle >> (name - GL33C.GL_TEXTURE_SWIZZLE_R) * 3 & 7);
            case GL14.GL_GENERATE_MIPMAP -> p.generateMipmap ? 1 : 0;
            case GL42C.GL_TEXTURE_IMMUTABLE_FORMAT -> p.immutable ? 1 : 0;
            case 0x82DF -> p.immutable ? p.levels : 0;
            case 0x1006 -> p.target;
            case GL11.GL_TEXTURE_PRIORITY, GL11.GL_TEXTURE_RESIDENT -> 1;
            default -> {
                error(GL11C.GL_INVALID_ENUM);
                yield 0;
            }
        };
        put(out, value, floats);
    }

    public static void nglGetTexParameteriv(int target, int name, long out) {
        getParameters(bound(target), name, out, false, false);
    }

    public static void nglGetTexParameterfv(int target, int name, long out) {
        getParameters(bound(target), name, out, true, false);
    }

    public static void nglGetTexParameterIiv(int target, int name, long out) {
        getParameters(bound(target), name, out, false, true);
    }

    public static void nglGetTexParameterIuiv(int target, int name, long out) {
        getParameters(bound(target), name, out, false, true);
    }

    public static void nglGetTextureParameteriv(int texture, int name, long out) {
        getParameters(named(texture), name, out, false, false);
    }

    public static void nglGetTextureParameterfv(int texture, int name, long out) {
        getParameters(named(texture), name, out, true, false);
    }

    public static void nglGetTextureParameterIiv(int texture, int name, long out) {
        getParameters(named(texture), name, out, false, true);
    }

    public static void nglGetTextureParameterIuiv(int texture, int name, long out) {
        getParameters(named(texture), name, out, false, true);
    }

    private static int levelParameter(GlTexture texture, int level, int name) {
        if (texture == null) return 0;
        boolean proxy = texture == PROXY, exists = proxy ? texture.width != 0 : (texture.definedLevels >> level & 1) != 0;
        PixelFormats.Format format = exists || texture.texelBuffer != null ? texture.format : null;
        int shift = proxy ? 0 : level;
        return switch (name) {
            case GL11C.GL_TEXTURE_WIDTH -> !exists ? texture.texelBuffer == null ? 0 : (int) (texture.texelBuffer.size / PixelFormats.texelSize(texture)) : Math.max(1, texture.width >> shift);
            case GL11C.GL_TEXTURE_HEIGHT -> exists ? Math.max(1, texture.height >> shift) : 0;
            case GL12C.GL_TEXTURE_DEPTH -> !exists ? 0 : proxy ? texture.depth : texture.target == GL13C.GL_TEXTURE_CUBE_MAP ? 1 : PixelTransfer.slices(texture, level);
            case GL11C.GL_TEXTURE_INTERNAL_FORMAT -> format == null ? 1 : sized(format);
            case GL11.GL_TEXTURE_BORDER, GL32C.GL_TEXTURE_SAMPLES -> 0;
            case GL32C.GL_TEXTURE_FIXED_SAMPLE_LOCATIONS -> 1;
            case GL13C.GL_TEXTURE_COMPRESSED -> format != null && format.block() != 0 ? 1 : 0;
            case GL13C.GL_TEXTURE_COMPRESSED_IMAGE_SIZE -> {
                if (format == null || format.block() == 0) {
                    error(GL11C.GL_INVALID_OPERATION);
                    yield 0;
                }
                yield (int) PixelFormats.compressedSize(format, Math.max(1, texture.width >> shift), Math.max(1, texture.height >> shift), proxy ? texture.depth : PixelTransfer.slices(texture, level));
            }
            case GL11C.GL_TEXTURE_RED_SIZE -> format == null || format.base() == GL11.GL_LUMINANCE || format.base() == GL11.GL_LUMINANCE_ALPHA || format.base() == GL11.GL_INTENSITY ? 0 : format.red();
            case GL11C.GL_TEXTURE_GREEN_SIZE -> format == null ? 0 : format.green();
            case GL11C.GL_TEXTURE_BLUE_SIZE -> format == null ? 0 : format.blue();
            case GL11C.GL_TEXTURE_ALPHA_SIZE -> format == null ? 0 : format.alpha();
            case GL11.GL_TEXTURE_LUMINANCE_SIZE -> format != null && (format.base() == GL11.GL_LUMINANCE || format.base() == GL11.GL_LUMINANCE_ALPHA) ? format.red() : 0;
            case GL11.GL_TEXTURE_INTENSITY_SIZE -> format != null && format.base() == GL11.GL_INTENSITY ? format.red() : 0;
            case GL14C.GL_TEXTURE_DEPTH_SIZE -> format == null ? 0 : format.depthBits();
            case GL30C.GL_TEXTURE_STENCIL_SIZE -> format == null ? 0 : format.stencilBits();
            case GL30C.GL_TEXTURE_RED_TYPE, GL30C.GL_TEXTURE_GREEN_TYPE, GL30C.GL_TEXTURE_BLUE_TYPE, GL30C.GL_TEXTURE_ALPHA_TYPE ->
                format == null || format.planes() != PixelFormats.COLOR ? GL11C.GL_NONE : componentType(format);
            case GL30C.GL_TEXTURE_DEPTH_TYPE -> format == null || format.depthBits() == 0 ? GL11C.GL_NONE : componentType(format);
            default -> {
                error(GL11C.GL_INVALID_ENUM);
                yield 0;
            }
        };
    }

    /** Sized format to report for the unsized ones. */
    private static int sized(PixelFormats.Format format) {
        return switch (format.internal()) {
            case 4, GL11C.GL_RGBA, GL12C.GL_BGRA, GL13C.GL_COMPRESSED_RGBA -> GL11C.GL_RGBA8;
            case 3, GL11C.GL_RGB, GL12C.GL_BGR, GL13C.GL_COMPRESSED_RGB -> GL11C.GL_RGB8;
            case 2, GL11.GL_LUMINANCE_ALPHA, GL13.GL_COMPRESSED_LUMINANCE_ALPHA -> GL11.GL_LUMINANCE8_ALPHA8;
            case 1, GL11.GL_LUMINANCE, GL13.GL_COMPRESSED_LUMINANCE -> GL11.GL_LUMINANCE8;
            case GL11C.GL_ALPHA, GL13.GL_COMPRESSED_ALPHA -> GL11.GL_ALPHA8;
            case GL11.GL_INTENSITY, GL13.GL_COMPRESSED_INTENSITY -> GL11.GL_INTENSITY8;
            case GL11C.GL_RED -> GL30C.GL_R8;
            case GL30C.GL_RG -> GL30C.GL_RG8;
            case GL11C.GL_DEPTH_COMPONENT -> GL14C.GL_DEPTH_COMPONENT24;
            case GL30C.GL_DEPTH_STENCIL -> GL30C.GL_DEPTH24_STENCIL8;
            default -> format.internal();
        };
    }

    public static void nglGetTexLevelParameteriv(int target, int level, int name, long out) {
        memPutInt(out, levelParameter(proxy(target) ? PROXY : bound(target), level, name));
    }

    public static void nglGetTexLevelParameterfv(int target, int level, int name, long out) {
        memPutFloat(out, levelParameter(proxy(target) ? PROXY : bound(target), level, name));
    }

    public static void nglGetTextureLevelParameteriv(int texture, int level, int name, long out) {
        memPutInt(out, levelParameter(named(texture), level, name));
    }

    public static void nglGetTextureLevelParameterfv(int texture, int level, int name, long out) {
        memPutFloat(out, levelParameter(named(texture), level, name));
    }

    private static GlSampler sampler(int name) {
        GlSampler sampler = name > 0 && name < samplers.length ? samplers[name] : null;
        if (sampler == null) error(GL11C.GL_INVALID_OPERATION);
        return sampler;
    }

    private static GlTexture samplerParameters(int name) {
        GlSampler sampler = sampler(name);
        return sampler == null ? null : sampler.parameters;
    }

    public static void nglGenSamplers(int count, long names) {
        for (int i = 0; i < count; i++) {
            Integer free = FREE_SAMPLERS.poll();
            int name = free != null ? free : nextSampler++;
            if (name >= samplers.length) samplers = Arrays.copyOf(samplers, samplers.length * 2);
            samplers[name] = new GlSampler(name);
            memPutInt(names + i * 4L, name);
        }
    }

    public static void nglCreateSamplers(int count, long names) {
        nglGenSamplers(count, names);
    }

    public static void nglDeleteSamplers(int count, long names) {
        for (int i = 0; i < count; i++) {
            int name = memGetInt(names + i * 4L);
            if (!glIsSampler(name)) continue;
            for (int unit = 0; unit < GlState.UNITS; unit++) {
                if (GlState.samplers[unit] == samplers[name]) glBindSampler(unit, 0);
            }
            samplers[name] = null;
            FREE_SAMPLERS.add(name);
        }
    }

    public static boolean glIsSampler(int name) {
        return name > 0 && name < samplers.length && samplers[name] != null;
    }

    public static void glBindSampler(int unit, int name) {
        if (unit < 0 || unit >= GlState.UNITS) {
            error(GL11C.GL_INVALID_VALUE);
            return;
        }
        GlSampler sampler = name == 0 ? null : sampler(name);
        if (sampler == null && name != 0 || GlState.samplers[unit] == sampler) return;
        GlState.samplers[unit] = sampler;
        GlState.dirty |= Dirty.DESCRIPTORS;
    }

    public static void nglBindSamplers(int first, int count, long names) {
        for (int i = 0; i < count; i++) glBindSampler(first + i, names == 0 ? 0 : memGetInt(names + i * 4L));
    }

    public static void glSamplerParameteri(int sampler, int name, int value) {
        parameter(samplerParameters(sampler), name, value, value);
    }

    public static void glSamplerParameterf(int sampler, int name, float value) {
        parameter(samplerParameters(sampler), name, (int) value, value);
    }

    public static void nglSamplerParameteriv(int sampler, int name, long values) {
        parameters(samplerParameters(sampler), name, values, false, false);
    }

    public static void nglSamplerParameterfv(int sampler, int name, long values) {
        parameters(samplerParameters(sampler), name, values, true, false);
    }

    public static void nglSamplerParameterIiv(int sampler, int name, long values) {
        parameters(samplerParameters(sampler), name, values, false, true);
    }

    public static void nglSamplerParameterIuiv(int sampler, int name, long values) {
        parameters(samplerParameters(sampler), name, values, false, true);
    }

    public static void nglGetSamplerParameteriv(int sampler, int name, long out) {
        getParameters(samplerParameters(sampler), name, out, false, false);
    }

    public static void nglGetSamplerParameterfv(int sampler, int name, long out) {
        getParameters(samplerParameters(sampler), name, out, true, false);
    }

    public static void nglGetSamplerParameterIiv(int sampler, int name, long out) {
        getParameters(samplerParameters(sampler), name, out, false, true);
    }

    public static void nglGetSamplerParameterIuiv(int sampler, int name, long out) {
        getParameters(samplerParameters(sampler), name, out, false, true);
    }
}
