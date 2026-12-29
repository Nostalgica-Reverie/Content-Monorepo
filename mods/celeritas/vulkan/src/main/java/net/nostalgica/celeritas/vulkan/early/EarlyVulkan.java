package net.nostalgica.celeritas.vulkan.early;

public final class EarlyVulkan {
    private EarlyVulkan() {
    }

    public static boolean disabled(String feature) {
        return Boolean.getBoolean("celeritas.vulkan.disable." + feature);
    }
}
