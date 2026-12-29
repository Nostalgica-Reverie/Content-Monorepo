package net.nostalgica.reveritas.vulkan.vk;

import java.nio.LongBuffer;
import org.lwjgl.vulkan.VkInstance;

/** Makes a Vulkan surface for the window the game already has. */
public interface WindowSurface {
    String[] instanceExtensions();

    void create(VkInstance instance, LongBuffer surface);
}
