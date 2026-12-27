package net.nostalgica.benchmark;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.util.List;

final class Collectors {
    private final List<GarbageCollectorMXBean> beans = ManagementFactory.getGarbageCollectorMXBeans();
    private final long[] counts = beans.stream().mapToLong(GarbageCollectorMXBean::getCollectionCount).toArray();
    private final long[] times = beans.stream().mapToLong(GarbageCollectorMXBean::getCollectionTime).toArray();

    String since() {
        StringBuilder text = new StringBuilder("collectors:");
        for (int i = 0; i < counts.length; i++) {
            GarbageCollectorMXBean bean = beans.get(i);
            text.append(' ').append(bean.getName()).append(' ').append(bean.getCollectionCount() - counts[i]).append("x ").append(bean.getCollectionTime() - times[i]).append("ms");
        }
        return text.toString();
    }
}
