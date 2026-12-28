package creepereater.l4jaddons;

import creepereater.l4jaddons.config.L4JAddonsCommonConfig;
import creepereater.l4jaddons.features.lavaspawnprotection.LavaSpawnProtectionFeature;
import creepereater.l4jaddons.features.oakboat.OakBoatFeature;
import creepereater.l4jaddons.sound.L4JAddonsSounds;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class L4JAddons {
    public static final String MOD_ID = "l4jaddons";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private L4JAddons() {
    }

    public static void init() {
        L4JAddonsCommonConfig.init();
        L4JAddonsSounds.init();
        LavaSpawnProtectionFeature.init();
        OakBoatFeature.init();
    }
}
