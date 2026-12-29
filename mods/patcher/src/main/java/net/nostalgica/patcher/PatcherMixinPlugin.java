package net.nostalgica.patcher;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import net.fabricmc.loader.api.FabricLoader;
//? if >=26.3 {
/*import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.VersionParsingException;
*///?}
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

public final class PatcherMixinPlugin implements IMixinConfigPlugin {
    private static final String COMPAT = ".mixin.compat.";

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        int start = mixinClassName.indexOf(COMPAT);
        if (start < 0) {
            return true;
        }
        int from = start + COMPAT.length();
        int end = mixinClassName.indexOf('.', from);
        return end > from && FabricLoader.getInstance().isModLoaded(mixinClassName.substring(from, end));
    }

    @Override
    public void onLoad(String mixinPackage) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        List<String> mixins = new ArrayList<>();
        //? if >=1.21.2 {
        mixins.addAll(List.of("GuiEntityRenderStateMixin", "RecipeMapMixin"));
        //?} else
        //mixins.addAll(List.of("EntityRenderDispatcherAccessor", "EntityRendererMixin", "RecipeManagerMixin"));
        //? if >=1.21 && <1.21.2
        //mixins.add("TrueTypeGlyphProviderMixin");
        //? if <26.1 {
        /*if (!FabricLoader.getInstance().isModLoaded("world-host")) {
            mixins.addAll(List.of("PlayGameScreenMixin", "WorldHostFriendsScreenMixin"));
        }
        *///?}
        //? if >=26.3 {
        /*if (hasSodiumCameraOffset()) {
            mixins.add("ShaderManagerMixin");
        }
        *///?}
        return mixins;
    }

    //? if >=26.3 {
    /*private static boolean hasSodiumCameraOffset() {
        try {
            Version firstWithOffset = Version.parse("0.9.3-beta.2");
            return FabricLoader.getInstance().getModContainer("sodium")
                .filter(sodium -> sodium.getMetadata().getVersion().compareTo(firstWithOffset) >= 0)
                .isPresent();
        } catch (VersionParsingException e) {
            throw new IllegalStateException(e);
        }
    }
    *///?}

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }
}
