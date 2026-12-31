package org.taumc.celeritas.mixin.features.render.tileentity;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.client.model.ModelSign;
import net.minecraft.client.renderer.tileentity.TileEntitySignRenderer;
import net.minecraft.util.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.taumc.celeritas.impl.render.terrain.tileentity.BlockEntityMeshes;

@Mixin(TileEntitySignRenderer.class)
public abstract class TileEntitySignRendererMixin {
    @WrapWithCondition(method = "render(Lnet/minecraft/tileentity/TileEntitySign;DDDFIF)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/ModelSign;renderSign()V"))
    private boolean celeritas$drawBoard(ModelSign model) {
        return !BlockEntityMeshes.isDrawingRest();
    }

    @WrapWithCondition(method = "render(Lnet/minecraft/tileentity/TileEntitySign;DDDFIF)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/tileentity/TileEntitySignRenderer;bindTexture(Lnet/minecraft/util/ResourceLocation;)V"))
    private boolean celeritas$bindBoard(TileEntitySignRenderer renderer, ResourceLocation texture) {
        return !BlockEntityMeshes.isDrawingRest();
    }
}
