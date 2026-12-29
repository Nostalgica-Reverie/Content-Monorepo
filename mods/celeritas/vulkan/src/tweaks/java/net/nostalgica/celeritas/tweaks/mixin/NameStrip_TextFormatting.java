package net.nostalgica.celeritas.tweaks.mixin;

import net.minecraft.util.text.TextFormatting;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(TextFormatting.class)
public abstract class NameStrip_TextFormatting {
    @Inject(method = "getTextWithoutFormattingCodes", at = @At("HEAD"), cancellable = true)
    private static void celeritas$skipPlainText(String text, CallbackInfoReturnable<String> cir) {
        if (text != null && text.indexOf('\u00a7') < 0) cir.setReturnValue(text);
    }
}
