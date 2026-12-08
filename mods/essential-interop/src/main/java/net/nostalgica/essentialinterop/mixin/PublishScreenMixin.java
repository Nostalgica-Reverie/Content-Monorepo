package net.nostalgica.essentialinterop.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.nostalgica.essentialinterop.EssentialBridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import wily.legacy.client.screen.PublishScreen;

@Mixin(PublishScreen.class)
abstract class PublishScreenMixin {
    @ModifyReturnValue(method = "hasWorldHost", at = @At("RETURN"))
    private static boolean essentialCountsAsWorldHost(boolean hasWorldHost) {
        return hasWorldHost || EssentialBridge.INSTANCE.isLoaded();
    }
}
