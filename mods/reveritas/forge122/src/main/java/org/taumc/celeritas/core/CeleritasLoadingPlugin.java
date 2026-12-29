package org.taumc.celeritas.core;

import net.minecraftforge.fml.relauncher.IFMLLoadingPlugin;
import org.apache.logging.log4j.LogManager;
import org.jetbrains.annotations.Nullable;
import zone.rong.mixinbooter.IEarlyMixinLoader;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@IFMLLoadingPlugin.Name("Reveritas")
@IFMLLoadingPlugin.MCVersion("1.12.2")
public class CeleritasLoadingPlugin implements IFMLLoadingPlugin, IEarlyMixinLoader {
    @Override
    public @Nullable String[] getASMTransformerClass() {
        return new String[] { SplashTransformer.class.getName() };
    }

    @Override
    public @Nullable String getModContainerClass() {
        return null;
    }

    @Override
    public @Nullable String getSetupClass() {
        return null;
    }

    @Override
    public void injectData(Map<String, Object> map) {
        VulkanLaunch.start((File) map.get("mcLocation"));
        if (!VulkanLaunch.isActive()) installSubsystems();
    }

    private static void installSubsystems() {
        try {
            Class.forName("net.nostalgica.reveritas.state.StateMemoryInstaller").getMethod("install").invoke(null);
        } catch (ClassNotFoundException ignored) {
        } catch (ReflectiveOperationException e) {
            LogManager.getLogger("Reveritas").warn("The GL state memory didn't start", e);
        }
    }

    @Override
    public @Nullable String getAccessTransformerClass() {
        return null;
    }

    @Override
    public List<String> getMixinConfigs() {
        List<String> configs = new ArrayList<>();
        configs.add("mixins.celeritas.json");
        for (String optional : new String[] {"mixins.celeritas-tweaks.json", "mixins.reveritas-subsystems.json"}) {
            if (CeleritasLoadingPlugin.class.getClassLoader().getResource(optional) != null) configs.add(optional);
        }
        return configs;
    }
}
