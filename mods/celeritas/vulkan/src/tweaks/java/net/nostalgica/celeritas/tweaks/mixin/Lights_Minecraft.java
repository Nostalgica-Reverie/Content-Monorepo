package net.nostalgica.celeritas.tweaks.mixin;

import net.minecraft.client.Minecraft;
import net.nostalgica.celeritas.tweaks.Lights;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class Lights_Minecraft {
    /** Mods can change the lights with plain OpenGL calls, which then only lasts for one frame. */
    @Inject(method = "runGameLoop", at = @At("HEAD"))
    private void celeritas$resendLights(CallbackInfo ci) {
        Lights.colorsSent = false;
    }
}
