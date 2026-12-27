package org.taumc.celeritas.mixin.features.render.text;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.FontRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.taumc.celeritas.impl.render.text.GlyphIndex;

@Mixin(FontRenderer.class)
public class FontRendererMixin {
    @WrapOperation(method = {"renderChar", "renderStringAtPos", "getCharWidth"}, at = @At(value = "INVOKE", target = "Ljava/lang/String;indexOf(I)I"))
    private int findGlyph(String glyphs, int character, Operation<Integer> original) {
        return GlyphIndex.isGlyphs(glyphs) ? GlyphIndex.of(character) : original.call(glyphs, character);
    }
}
