package org.lwjgl.opengl;

import java.lang.reflect.Method;
import java.nio.LongBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.KHRWin32Surface;
import org.lwjgl.vulkan.VkInstance;
import org.lwjgl.vulkan.VkWin32SurfaceCreateInfoKHR;
import net.nostalgica.reveritas.vulkan.vk.Vk;
import net.nostalgica.reveritas.vulkan.vk.WindowSurface;

final class WindowsSurface implements WindowSurface {
    private final WindowsDisplay display;

    WindowsSurface(WindowsDisplay display) {
        this.display = display;
    }

    @Override
    public String[] instanceExtensions() {
        return new String[]{"VK_KHR_surface", KHRWin32Surface.VK_KHR_WIN32_SURFACE_EXTENSION_NAME};
    }

    @Override
    public void create(VkInstance instance, LongBuffer surface) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            Vk.check(KHRWin32Surface.vkCreateWin32SurfaceKHR(instance,
                    VkWin32SurfaceCreateInfoKHR.calloc(stack).sType$Default().hinstance(handle("getDllInstance")).hwnd(handle("getHwnd")), null, surface), "create the window surface");
        }
    }

    private long handle(String name) {
        try {
            Method method = WindowsDisplay.class.getDeclaredMethod(name);
            method.setAccessible(true);
            return (Long) method.invoke(display);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }
}
