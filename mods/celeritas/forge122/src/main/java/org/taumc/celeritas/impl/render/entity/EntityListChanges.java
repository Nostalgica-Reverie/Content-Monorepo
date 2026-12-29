package org.taumc.celeritas.impl.render.entity;

import java.util.concurrent.atomic.AtomicInteger;

/** Counts changes to the entity lists of chunks. The integrated server counts here too, which only costs an extra lookup now and then. */
public final class EntityListChanges {
    private static final AtomicInteger COUNT = new AtomicInteger();

    private EntityListChanges() {
    }

    public static void changed() {
        COUNT.incrementAndGet();
    }

    static int count() {
        return COUNT.get();
    }
}
