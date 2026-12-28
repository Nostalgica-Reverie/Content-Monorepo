package creepereater.l4jaddons.client.mixin.legacycontrols;

import creepereater.l4jaddons.client.config.L4JAddonsConfig;
import creepereater.l4jaddons.client.features.legacycontrols.ControllerLayouts;
import creepereater.l4jaddons.config.Tweak;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import wily.legacy.client.LegacyOptions;
import wily.legacy.client.controller.BindingState;
import wily.legacy.client.controller.Controller;
import wily.legacy.client.controller.ControllerBinding;
import wily.legacy.client.controller.ControllerManager;
import wily.legacy.client.controller.BindingState.Axis;

@Mixin({ControllerManager.class})
abstract class ControllerManagerMixin {
   @Inject(
      method = {"getButtonState"},
      at = {@At("HEAD")},
      cancellable = true
   )
   @SuppressWarnings({"unchecked"})
   private <T extends BindingState> void l4jaddons$swapStickState(ControllerBinding<T> button, CallbackInfoReturnable<T> cir) {
      if (L4JAddonsConfig.isEnabled(Tweak.LEGACY_CONTROLS) && ControllerLayouts.isSouthpaw() && Minecraft.getInstance().screen == null) {
         if (button == ControllerBinding.LEFT_STICK) {
            cir.setReturnValue((T)ControllerBinding.RIGHT_STICK.state());
         } else if (button == ControllerBinding.RIGHT_STICK) {
            cir.setReturnValue((T)ControllerBinding.LEFT_STICK.state());
         }
      }
   }

   @Inject(
      method = {"updatePlayerCamera"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private static void l4jaddons$swapLookStick(Axis stick, Controller controller, CallbackInfo ci) {
      if (L4JAddonsConfig.isEnabled(Tweak.LEGACY_CONTROLS) && ControllerLayouts.isSouthpaw() && Minecraft.getInstance().screen == null) {
         ci.cancel();
         Minecraft minecraft = Minecraft.getInstance();
         Axis look = (Axis)ControllerBinding.LEFT_STICK.state();
         if (minecraft.mouseHandler.isMouseGrabbed() && minecraft.isWindowActive() && look.pressed && minecraft.player != null) {
            double speed = Math.pow((Double)LegacyOptions.controllerSensitivity.get() * 0.6 + 0.2, 3.0) * 7.5 * (minecraft.player.isScoping() ? 0.125 : 1.0);
            minecraft.player
               .turn(
                  ControllerManager.getCameraCurve(look.getSmoothX()) * speed,
                  ControllerManager.getCameraCurve(look.getSmoothY()) * speed * (LegacyOptions.invertYController.get() ? -1 : 1)
               );
         }
      }
   }
}
