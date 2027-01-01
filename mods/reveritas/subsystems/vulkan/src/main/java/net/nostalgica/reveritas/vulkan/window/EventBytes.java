package net.nostalgica.reveritas.vulkan.window;

import java.nio.ByteBuffer;

final class EventBytes {
    private static final int EVENTS = 200;

    private final int size;
    private final ByteBuffer queue;

    EventBytes(int size) {
        this.size = size;
        queue = ByteBuffer.allocate(EVENTS * size);
    }

    ByteBuffer next() {
        return queue.remaining() >= size ? queue : null;
    }

    void copyTo(ByteBuffer target) {
        queue.flip();
        int limit = queue.limit();
        queue.limit(Math.min(limit, target.remaining() / size * size));
        target.put(queue);
        queue.limit(limit);
        queue.compact();
    }

    void clear() {
        queue.clear();
    }
}
