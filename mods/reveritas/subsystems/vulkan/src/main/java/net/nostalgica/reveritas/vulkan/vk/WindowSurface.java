package net.nostalgica.reveritas.vulkan.vk;

import java.nio.LongBuffer;
import org.lwjgl.vulkan.VkInstance;

public interface WindowSurface {
    String[] instanceExtensions();

    void create(VkInstance instance, LongBuffer surface);
}
