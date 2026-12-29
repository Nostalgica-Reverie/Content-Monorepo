package org.taumc.celeritas.mixin.features.render.item;

import net.minecraft.client.renderer.block.model.ModelManager;
import net.minecraft.client.resources.IResourceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.taumc.celeritas.impl.render.item.VBOItemRenderer;

@Mixin(ModelManager.class)
public class ModelManagerMixin {
    @Inject(method = "onResourceManagerReload", at = @At("HEAD"))
    private void celeritas$clearItemMeshes(IResourceManager resourceManager, CallbackInfo ci) {
        VBOItemRenderer.clear();
    }
}
