package net.nostalgica.reveritas.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.client.renderer.EntityRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderer.class)
public abstract class Lightmap_EntityRenderer {
    /** Uploading a texture resets its filter. */
    @Unique
    private boolean reveritas$uploaded = true;

    @Inject(method = "updateLightmap", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/texture/DynamicTexture;updateDynamicTexture()V"))
    private void reveritas$uploaded(float partialTicks, CallbackInfo ci) {
        this.reveritas$uploaded = true;
    }

    @WrapWithCondition(method = "enableLightmap", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GlStateManager;glTexParameteri(III)V"))
    private boolean reveritas$filterOnce(int target, int name, int value) {
        return this.reveritas$uploaded;
    }

    @Inject(method = "enableLightmap", at = @At("TAIL"))
    private void reveritas$filterSent(CallbackInfo ci) {
        this.reveritas$uploaded = false;
    }
}
