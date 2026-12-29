package net.nostalgica.reveritas.vulkan.bridge;

public final class VulkanLauncher {
    private static boolean active;

    private VulkanLauncher() {
    }

    public static void activate() {
        active = true;
    }

    public static boolean active() {
        return active;
    }
}
