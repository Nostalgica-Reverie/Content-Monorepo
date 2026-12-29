package net.nostalgica.reveritas.vulkan.gl;

import java.util.function.Consumer;
import org.lwjgl.vulkan.VK12;
import org.lwjgl.vulkan.VkCommandBuffer;
import net.nostalgica.reveritas.vulkan.api.VulkanInterop;
import net.nostalgica.reveritas.vulkan.vk.Frames;

/** Implements {@link VulkanInterop}. */
public final class GlInterop {
    private GlInterop() {
    }

    public static boolean image(int name, VulkanInterop.Image out) {
        GlTexture texture = GlTextures.get(name);
        if (texture == null || texture.image == 0) return false;
        out.image = texture.image;
        out.view = GlTextures.interopView(texture);
        out.format = texture.vkFormat;
        out.width = texture.width;
        out.height = texture.height;
        return true;
    }

    public static void record(int[] names, Consumer<VkCommandBuffer> commands) {
        for (int name : names) {
            if (name == 0) continue;
            GlTexture texture = GlTextures.get(name);
            if (texture == null || texture.image == 0) throw new IllegalArgumentException("Texture " + name + " has no storage");
            Passes.flushClear(texture);
        }
        VkCommandBuffer cmd = Passes.transfer();
        for (int name : names) {
            if (name == 0) continue;
            GlTexture texture = GlTextures.get(name);
            Passes.transition(cmd, texture, VK12.VK_IMAGE_LAYOUT_GENERAL);
            texture.lastUsed = Frames.serial;
        }
        try {
            commands.accept(cmd);
        } finally {
            GlState.invalidate();
        }
    }
}
