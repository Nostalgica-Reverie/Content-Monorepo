package org.taumc.celeritas.mixin.features.render.tileentity;

import net.minecraft.client.renderer.tileentity.TileEntityChestRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(TileEntityChestRenderer.class)
public interface TileEntityChestRendererAccessor {
    @Accessor("isChristmas")
    boolean celeritas$isChristmas();
}
