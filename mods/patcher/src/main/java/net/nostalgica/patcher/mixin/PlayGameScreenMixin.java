//? if <26.1 {
/*package net.nostalgica.patcher.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import wily.legacy.client.screen.PlayGameScreen;

@Mixin(PlayGameScreen.class)
abstract class PlayGameScreenMixin {
    @ModifyExpressionValue(
        method = "<init>(Lnet/minecraft/client/gui/screens/Screen;I)V",
        at = @At(value = "INVOKE", target = "Lwily/legacy/client/screen/PublishScreen;hasWorldHost()Z", remap = false)
    )
    private boolean useNormalServerList(boolean hasWorldHost) {
        return false;
    }
}
*///?}
