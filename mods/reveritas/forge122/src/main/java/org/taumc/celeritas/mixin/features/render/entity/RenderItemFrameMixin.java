package org.taumc.celeritas.mixin.features.render.entity;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.renderer.BlockModelRenderer;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderItemFrame;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.item.EntityItemFrame;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.taumc.celeritas.impl.render.terrain.tileentity.ItemFrameMeshes;

@Mixin(RenderItemFrame.class)
public abstract class RenderItemFrameMixin extends Render<EntityItemFrame> {
    private RenderItemFrameMixin(RenderManager manager) {
        super(manager);
    }

    @Inject(method = "doRender(Lnet/minecraft/entity/item/EntityItemFrame;DDDFF)V", at = @At("HEAD"), cancellable = true)
    private void celeritas$skipEmpty(EntityItemFrame frame, double x, double y, double z, float yaw, float partialTicks, CallbackInfo ci) {
        if (!this.renderOutlines && frame.getDisplayedItem().isEmpty() && ItemFrameMeshes.isMeshed(frame)) {
            ci.cancel();
        }
    }

    @WrapWithCondition(method = "doRender(Lnet/minecraft/entity/item/EntityItemFrame;DDDFF)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/BlockModelRenderer;renderModelBrightnessColor(Lnet/minecraft/client/renderer/block/model/IBakedModel;FFFF)V"))
    private boolean celeritas$drawBody(BlockModelRenderer renderer, IBakedModel model, float brightness, float red, float green, float blue, @Local(argsOnly = true) EntityItemFrame frame) {
        return this.renderOutlines || !ItemFrameMeshes.isMeshed(frame);
    }
}
