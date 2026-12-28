package creepereater.l4jaddons.client.mixin.addonoptions;

import creepereater.l4jaddons.client.features.addonoptions.LegacyUiProfileWarning;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import wily.legacy.client.screen.OptionsScreen;

@Mixin(Screen.class)
abstract class ScreenCloseMixin {
   @Inject(method = "onClose", at = @At("HEAD"), cancellable = true)
   private void l4jaddons$warnBeforeClose(CallbackInfo ci) {
      Screen screen = (Screen)(Object)this;
      if (screen instanceof OptionsScreen && LegacyUiProfileWarning.tryShowBeforeClose(screen)) {
         ci.cancel();
      }
   }
}
