package org.taumc.celeritas.mixin.features.render.model;

import net.minecraft.client.model.TexturedQuad;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(TexturedQuad.class)
public interface TexturedQuadAccessor {
    @Accessor("invertNormal")
    boolean celeritas$isNormalInverted();
}
