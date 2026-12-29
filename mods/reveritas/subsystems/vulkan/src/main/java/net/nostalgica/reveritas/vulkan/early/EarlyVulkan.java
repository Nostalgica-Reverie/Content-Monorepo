package net.nostalgica.reveritas.vulkan.early;

public final class EarlyVulkan {
    private EarlyVulkan() {
    }

    public static boolean disabled(String feature) {
        return Boolean.getBoolean("reveritas.vulkan.disable." + feature);
    }
}
