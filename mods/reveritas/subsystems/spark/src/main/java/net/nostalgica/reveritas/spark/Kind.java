package net.nostalgica.reveritas.spark;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public final class Kind {
    private static final Logger LOGGER = LogManager.getLogger("Reveritas Spark");

    private final String name;
    private boolean saidRecorded, saidGaveUp;

    public Kind(String name) {
        this.name = name;
    }

    void recorded() {
        if (saidRecorded) return;
        saidRecorded = true;
        LOGGER.info("Recording {} and replaying them from graphics memory", name);
    }

    void gaveUp() {
        if (saidGaveUp) return;
        saidGaveUp = true;
        LOGGER.info("Some {} keep changing or can't be recorded, so those are drawn the normal way", name);
    }
}
