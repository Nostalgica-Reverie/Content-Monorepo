package net.nostalgica.reveritas.vulkan.relay;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.nostalgica.reveritas.vulkan.vk.Vk;

public final class RelayStats {
    public static final boolean ENABLED = Boolean.getBoolean("reveritas.vulkan.threadStats");
    private static final int FRAMES = 600;

    private static final Map<String, long[]> WAITS = new HashMap<>();
    private static int frames;

    private RelayStats() {
    }

    static void waited(String reason, long nanos) {
        long[] entry = WAITS.computeIfAbsent(reason, name -> new long[2]);
        entry[0]++;
        entry[1] += nanos;
    }

    static void frame() {
        if (++frames < FRAMES) return;
        List<Map.Entry<String, long[]>> entries = new ArrayList<>(WAITS.entrySet());
        entries.sort((a, b) -> Long.compare(b.getValue()[1], a.getValue()[1]));
        StringBuilder text = new StringBuilder("Waits for the Vulkan thread per frame:");
        for (Map.Entry<String, long[]> entry : entries) {
            long[] value = entry.getValue();
            text.append(String.format(" %s %.2f (%.1f us)", entry.getKey(), (double) value[0] / frames, value[1] / 1000.0 / frames));
        }
        Vk.LOGGER.info(text);
        WAITS.clear();
        frames = 0;
    }
}
