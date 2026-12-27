package org.taumc.celeritas.mixin.features.mipmaps;

import net.minecraft.client.renderer.texture.TextureUtil;
import org.embeddedt.embeddium.impl.texture.MipmapStrategy;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;

@Mixin(value = TextureUtil.class, priority = 900)
public class TextureUtilMixin {
    /**
     * @author coderbot
     * @reason replace the vanilla blending function with our improved function
     */
    @Overwrite
    private static int blendColors(int one, int two, int three, int four, boolean checkAlpha) {
        return MipmapStrategy.blend(one, two, three, four);
    }
}
