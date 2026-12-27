package org.taumc.celeritas.mixin.features.render.item;

import net.minecraft.client.renderer.RenderItem;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.color.ItemColors;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.taumc.celeritas.impl.render.item.VBOItemRenderer;

@Mixin(RenderItem.class)
public class RenderItemMeshMixin {
    @Shadow
    @Final
    private ItemColors itemColors;

    @Inject(method = "renderModel(Lnet/minecraft/client/renderer/block/model/IBakedModel;ILnet/minecraft/item/ItemStack;)V", at = @At("HEAD"), cancellable = true)
    private void celeritas$renderCachedMesh(IBakedModel model, int color, ItemStack stack, CallbackInfo ci) {
        if (VBOItemRenderer.render(model, color, stack, this.itemColors)) {
            ci.cancel();
        }
    }
}
