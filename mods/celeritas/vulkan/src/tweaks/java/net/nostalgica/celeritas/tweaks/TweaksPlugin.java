package net.nostalgica.celeritas.tweaks;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Mixins are named after their tweak. {@code -Dceleritas.tweaks.scoreboard=false} turns one off, {@code -Dceleritas.tweaks=false} all of them. */
public final class TweaksPlugin implements IMixinConfigPlugin {
    @Override
    public boolean shouldApplyMixin(String target, String mixin) {
        String name = mixin.substring(mixin.lastIndexOf('.') + 1, mixin.indexOf('_')).toLowerCase(Locale.ROOT);
        return !"false".equals(System.getProperty("celeritas.tweaks." + name, System.getProperty("celeritas.tweaks")));
    }

    @Override
    public void onLoad(String mixinPackage) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public void acceptTargets(Set<String> mine, Set<String> others) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String target, ClassNode node, String mixin, IMixinInfo info) {
    }

    @Override
    public void postApply(String target, ClassNode node, String mixin, IMixinInfo info) {
    }
}
