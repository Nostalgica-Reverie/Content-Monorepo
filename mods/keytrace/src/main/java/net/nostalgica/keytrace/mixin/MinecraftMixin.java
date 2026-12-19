package net.nostalgica.keytrace.mixin;

import net.minecraft.client.Minecraft;
import net.nostalgica.keytrace.KeyTrace;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class MinecraftMixin {
    @Inject(method = "tick", at = @At("TAIL"))
    private void keytrace$check(CallbackInfo ci) {
        KeyTrace.check((Minecraft) (Object) this);
    }
}
