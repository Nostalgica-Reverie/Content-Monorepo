package net.nostalgica.reveritas.mixin;

import net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher;
import net.minecraft.tileentity.TileEntity;
import net.nostalgica.reveritas.blockentity.InstancedBlockEntities;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TileEntityRendererDispatcher.class)
public abstract class Instances_TileEntityRendererDispatcher {
    @Shadow(remap = false)
    private boolean drawingBatch;

    @Inject(method = "render(Lnet/minecraft/tileentity/TileEntity;FI)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/RenderHelper;enableStandardItemLighting()V"), cancellable = true)
    private void reveritas$collect(TileEntity tileEntity, float partialTicks, int destroyStage, CallbackInfo ci) {
        if (this.drawingBatch && destroyStage < 0 && InstancedBlockEntities.collect(tileEntity, partialTicks)) ci.cancel();
    }

    @Inject(method = "drawBatch", at = @At("HEAD"), remap = false)
    private void reveritas$drawInstances(int pass, CallbackInfo ci) {
        InstancedBlockEntities.draw();
    }
}
