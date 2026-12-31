package net.nostalgica.reveritas.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.nostalgica.reveritas.memory.ClassLeftovers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class MixinCode_Minecraft {
    @Inject(method = "init", at = @At("RETURN"))
    private void reveritas$packMixins(CallbackInfo ci) {
        ClassLeftovers.packMixins();
    }

    @Inject(method = "loadWorld(Lnet/minecraft/client/multiplayer/WorldClient;Ljava/lang/String;)V", at = @At("RETURN"))
    private void reveritas$packMixinsAgain(WorldClient world, String message, CallbackInfo ci) {
        if (world != null) ClassLeftovers.packMixins();
    }
}
