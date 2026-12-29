package net.nostalgica.celeritas.tweaks.mixin;

import net.minecraft.client.renderer.GlStateManager;
import net.nostalgica.celeritas.tweaks.Lights;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GlStateManager.class)
public abstract class Lights_GlStateManager {
    @Inject(method = {"glLight", "glLightModel"}, at = @At("HEAD"))
    private static void celeritas$changedElsewhere(CallbackInfo ci) {
        if (!Lights.standard) Lights.colorsSent = false;
    }
}
