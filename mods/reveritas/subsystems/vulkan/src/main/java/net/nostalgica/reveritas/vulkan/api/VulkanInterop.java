package net.nostalgica.reveritas.vulkan.api;

import java.util.function.Consumer;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.lwjgl.vulkan.VkDevice;
import net.nostalgica.reveritas.vulkan.bridge.VulkanLauncher;
import net.nostalgica.reveritas.vulkan.gl.GlInterop;
import net.nostalgica.reveritas.vulkan.relay.Relay;
import net.nostalgica.reveritas.vulkan.vk.Vk;

/**
 * Access to the Vulkan objects behind OpenGL ones, for mods that record their own commands into the frame. Check {@link #active()} first.
 *
 * <p>All methods must be called on the render thread.
 */
public final class VulkanInterop {
    private VulkanInterop() {
    }

    /** Whether the game renders through Vulkan and the device exists. */
    public static boolean active() {
        return VulkanLauncher.active() && Vk.device != null;
    }

    /** The device, or null before the window has been created. Its physical device and instance are reachable from it. */
    public static VkDevice device() {
        return Vk.device;
    }

    /**
     * Fills {@code out} with the image behind an OpenGL texture. The handles stay valid until the texture is deleted or gets new storage, so
     * look them up again each frame.
     *
     * @return false when there is no such texture or it has no storage yet
     */
    public static boolean image(int texture, Image out) {
        Relay.drain();
        return GlInterop.image(texture, out);
    }

    /**
     * Ends the current render pass and lets {@code commands} record into the frame, in order with the OpenGL calls around it.
     *
     * <p>Every image of {@code textures} is in {@code VK_IMAGE_LAYOUT_GENERAL} during the callback and must be left in it. Earlier writes are
     * visible to the recorded commands, and theirs are visible to everything after. The callback can bind and set anything on the command
     * buffer, but it must not submit or end it, leave a render pass open or call OpenGL.
     *
     * @param textures names of all OpenGL textures the commands use, 0 for unused slots
     * @throws IllegalArgumentException when one of them has no storage
     */
    public static void record(int[] textures, Consumer<VkCommandBuffer> commands) {
        Relay.drain();
        GlInterop.record(textures, commands);
    }

    /** What {@link #image} found out about a texture. */
    public static final class Image {
        /** {@code VkImage}, created for sampling, transfers and, if the format allows it, as an attachment. Not for storage. */
        public long image;
        /** {@code VkImageView} of the first level and layer. Of the depth aspect alone for formats that also have stencil. */
        public long view;
        /** {@code VkFormat} of the image. Can have more channels than the OpenGL format. */
        public int format;
        public int width, height;
    }
}
