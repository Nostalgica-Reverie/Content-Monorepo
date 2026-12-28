package creepereater.l4jaddons.client.mixin.addonoptions;

import creepereater.l4jaddons.client.features.addonoptions.LegacyUiProfileWarning;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import wily.legacy.client.screen.OptionsScreen;

@Mixin(OptionsScreen.class)
abstract class OptionsScreenMixin {
   @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
   private void l4jaddons$warnBeforeClose(
      //? if >=1.21.11 {
      KeyEvent event,
      //?} else {
      /*int key, int scancode, int modifiers,
      *///?}
      CallbackInfoReturnable<Boolean> cir
   ) {
      //? if <1.21.11
      //KeyEvent event = new KeyEvent(key, scancode, modifiers);
      if (event.key() == GLFW.GLFW_KEY_ESCAPE && LegacyUiProfileWarning.tryShowBeforeClose((Screen)(Object)this)) {
         cir.setReturnValue(true);
      }
   }
}
