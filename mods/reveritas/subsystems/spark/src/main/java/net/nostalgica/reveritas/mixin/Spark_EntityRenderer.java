package net.nostalgica.reveritas.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.EntityRenderer;
import net.nostalgica.reveritas.spark.Recorder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(EntityRenderer.class)
public abstract class Spark_EntityRenderer {
    @WrapOperation(method = "drawNameplate", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GlStateManager;translate(FFF)V"))
    private static void reveritas$placeTag(float x, float y, float z, Operation<Void> original) {
        Recorder.pause(true);
        original.call(x, y, z);
        Recorder.pause(false);
    }

    @WrapOperation(method = "drawNameplate", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GlStateManager;rotate(FFFF)V"))
    private static void reveritas$turnTag(float angle, float x, float y, float z, Operation<Void> original) {
        Recorder.pause(true);
        original.call(angle, x, y, z);
        Recorder.pause(false);
    }
}
