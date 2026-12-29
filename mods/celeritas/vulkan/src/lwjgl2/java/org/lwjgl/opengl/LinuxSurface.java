package org.lwjgl.opengl;

import java.nio.LongBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.linux.X11;
import org.lwjgl.vulkan.KHRXlibSurface;
import org.lwjgl.vulkan.VkInstance;
import org.lwjgl.vulkan.VkXlibSurfaceCreateInfoKHR;
import net.nostalgica.celeritas.vulkan.vk.Vk;
import net.nostalgica.celeritas.vulkan.vk.WindowSurface;

final class LinuxSurface implements WindowSurface {
    private final long window;

    LinuxSurface(long window) {
        this.window = window;
    }

    @Override
    public String[] instanceExtensions() {
        return new String[]{"VK_KHR_surface", KHRXlibSurface.VK_KHR_XLIB_SURFACE_EXTENSION_NAME};
    }

    /** Has a connection of its own, because the present thread must not share the one LWJGL 2 reads events from. */
    @Override
    public void create(VkInstance instance, LongBuffer surface) {
        long display = X11.XOpenDisplay((CharSequence) null);
        if (display == 0) throw new IllegalStateException("No X11 display");
        try (MemoryStack stack = MemoryStack.stackPush()) {
            Vk.check(KHRXlibSurface.vkCreateXlibSurfaceKHR(instance,
                    VkXlibSurfaceCreateInfoKHR.calloc(stack).sType$Default().dpy(display).window(window), null, surface), "create the window surface");
        }
    }
}
