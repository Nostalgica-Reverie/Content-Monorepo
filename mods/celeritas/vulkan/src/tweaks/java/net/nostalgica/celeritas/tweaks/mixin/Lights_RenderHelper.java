package net.nostalgica.celeritas.tweaks.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import java.nio.FloatBuffer;
import net.minecraft.client.renderer.RenderHelper;
import net.nostalgica.celeritas.tweaks.Lights;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(RenderHelper.class)
public abstract class Lights_RenderHelper {
    @Unique
    private static final int CELERITAS$POSITION = 0x1203;

    @Inject(method = "enableStandardItemLighting", at = @At("HEAD"))
    private static void celeritas$begin(CallbackInfo ci) {
        Lights.standard = true;
    }

    @WrapWithCondition(method = "enableStandardItemLighting", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GlStateManager;glLight(IILjava/nio/FloatBuffer;)V"))
    private static boolean celeritas$skipKnownColor(int light, int name, FloatBuffer value) {
        return name == CELERITAS$POSITION || !Lights.colorsSent;
    }

    @WrapWithCondition(method = "enableStandardItemLighting", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GlStateManager;glLightModel(ILjava/nio/FloatBuffer;)V"))
    private static boolean celeritas$skipKnownAmbient(int name, FloatBuffer value) {
        return !Lights.colorsSent;
    }

    @Inject(method = "enableStandardItemLighting", at = @At("RETURN"))
    private static void celeritas$end(CallbackInfo ci) {
        Lights.standard = false;
        Lights.colorsSent = true;
    }
}
