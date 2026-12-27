package net.nostalgica.patcher.forge;

import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;

@Mod(
    modid = "patcher",
    name = "Patcher",
    clientSideOnly = true,
    acceptedMinecraftVersions = "[1.12.2]",
    dependencies = "required-after:legacy"
)
public final class PatcherForge {
    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        if (Loader.isModLoaded("essential")) {
            MinecraftForge.EVENT_BUS.register(new EssentialButtons());
            MinecraftForge.EVENT_BUS.register(new SaveCacheGuard());
        }
    }
}
