package net.nostalgica.patcher.forge;

import net.minecraftforge.client.event.GuiOpenEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import wily.legacy.client.LegacyOptions;

/** With the save cache on, a new world has no saves folder yet, and Essential crashes looking for it. */
public final class SaveCacheGuard {
    @SubscribeEvent
    public void turnOff(GuiOpenEvent event) {
        LegacyOptions.saveCache = false;
    }
}
