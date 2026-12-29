package net.nostalgica.reveritas.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import java.nio.FloatBuffer;
import net.minecraft.client.renderer.RenderHelper;
import net.nostalgica.reveritas.tweaks.Lights;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(RenderHelper.class)
public abstract class Lights_RenderHelper {
    @Unique
    private static final int REVERITAS$POSITION = 0x1203;

    @Inject(method = "enableStandardItemLighting", at = @At("HEAD"))
    private static void reveritas$begin(CallbackInfo ci) {
        Lights.standard = true;
    }

    @WrapWithCondition(method = "enableStandardItemLighting", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GlStateManager;glLight(IILjava/nio/FloatBuffer;)V"))
    private static boolean reveritas$skipKnownColor(int light, int name, FloatBuffer value) {
        return name == REVERITAS$POSITION || !Lights.colorsSent;
    }

    @WrapWithCondition(method = "enableStandardItemLighting", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GlStateManager;glLightModel(ILjava/nio/FloatBuffer;)V"))
    private static boolean reveritas$skipKnownAmbient(int name, FloatBuffer value) {
        return !Lights.colorsSent;
    }

    @Inject(method = "enableStandardItemLighting", at = @At("RETURN"))
    private static void reveritas$end(CallbackInfo ci) {
        Lights.standard = false;
        Lights.colorsSent = true;
    }
}
