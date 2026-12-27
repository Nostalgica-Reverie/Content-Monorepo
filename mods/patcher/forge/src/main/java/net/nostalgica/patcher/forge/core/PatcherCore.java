package net.nostalgica.patcher.forge.core;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import net.minecraftforge.fml.relauncher.IFMLLoadingPlugin;
import zone.rong.mixinbooter.IEarlyMixinLoader;

@IFMLLoadingPlugin.MCVersion("1.12.2")
@IFMLLoadingPlugin.TransformerExclusions("net.nostalgica.patcher.forge.core.")
public final class PatcherCore implements IFMLLoadingPlugin, IEarlyMixinLoader {
    private static final String PULSAR_MIXINS = "pulsar.mixin.json";

    /** Pulsar only names these in its manifest, which is not read when Essential relaunches the game. */
    @Override
    public List<String> getMixinConfigs() {
        boolean installed = PatcherCore.class.getClassLoader().getResource(PULSAR_MIXINS) != null;
        return installed ? Collections.singletonList(PULSAR_MIXINS) : Collections.emptyList();
    }

    @Override
    public String[] getASMTransformerClass() {
        return new String[] {LegacyMixinTransformer.class.getName()};
    }

    @Override
    public String getModContainerClass() {
        return null;
    }

    @Override
    public String getSetupClass() {
        return null;
    }

    @Override
    public void injectData(Map<String, Object> data) {
    }

    @Override
    public String getAccessTransformerClass() {
        return null;
    }
}
