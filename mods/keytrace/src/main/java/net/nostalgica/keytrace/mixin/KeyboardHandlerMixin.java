package net.nostalgica.keytrace.mixin;

import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.nostalgica.keytrace.KeyTrace;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = KeyboardHandler.class, priority = 100)
abstract class KeyboardHandlerMixin {
    @Inject(method = "keyPress", at = @At("HEAD"))
    private void keytrace$keyPress(long window, int action, KeyEvent event, CallbackInfo ci) {
        var screen = Minecraft.getInstance().screen;
        KeyTrace.delivered(event.key(), action, screen == null ? "none" : screen.getClass().getSimpleName());
    }
}
