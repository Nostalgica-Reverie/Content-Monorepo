//? if >=1.21 && <1.21.2 {
/*package net.nostalgica.patcher.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.font.GlyphInfo;
import com.mojang.blaze3d.font.TrueTypeGlyphProvider;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(TrueTypeGlyphProvider.class)
abstract class TrueTypeGlyphProviderMixin {
    // Font sets load in parallel and can share a FreeType face, which only one thread may use at a time.
    // Without this, resource reloads fail at random and drop every resource pack.
    @WrapMethod(method = "getGlyph")
    private GlyphInfo loadOneGlyphAtATime(int codePoint, Operation<GlyphInfo> original) {
        synchronized (this) {
            return original.call(codePoint);
        }
    }
}
*///?}
