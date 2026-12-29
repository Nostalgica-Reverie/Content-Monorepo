package net.nostalgica.celeritas.vulkan.bridge;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.nostalgica.celeritas.vulkan.vk.Vk;

/** Target of GL functions without an implementation. */
public final class Missing {
    public static final Set<String> SEEN = ConcurrentHashMap.newKeySet();

    private Missing() {
    }

    public static void call(String function) {
        if (SEEN.add(function)) Vk.LOGGER.warn("{} is not implemented and does nothing", function, new Throwable("called from"));
    }
}
