package net.nostalgica.reveritas.mixin;

import net.minecraft.client.gui.GuiScreen;
import net.nostalgica.reveritas.tweaks.WindowClipboard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GuiScreen.class)
public abstract class Clipboard_GuiScreen {
    @Inject(method = "getClipboardString", at = @At("HEAD"), cancellable = true)
    private static void reveritas$readClipboard(CallbackInfoReturnable<String> cir) {
        if (WindowClipboard.isActive()) cir.setReturnValue(WindowClipboard.get());
    }

    @Inject(method = "setClipboardString", at = @At("HEAD"), cancellable = true)
    private static void reveritas$writeClipboard(String text, CallbackInfo ci) {
        if (!WindowClipboard.isActive()) return;
        if (text != null && !text.isEmpty()) WindowClipboard.set(text);
        ci.cancel();
    }
}
