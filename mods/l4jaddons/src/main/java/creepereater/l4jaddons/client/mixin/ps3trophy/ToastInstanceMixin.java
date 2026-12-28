package creepereater.l4jaddons.client.mixin.ps3trophy;

import creepereater.l4jaddons.client.config.L4JAddonsConfig;
import creepereater.l4jaddons.client.features.ps3trophy.Ps3TrophyToast;
import creepereater.l4jaddons.client.features.ps3trophy.Ps3TrophyToastAccess;
import creepereater.l4jaddons.config.Tweak;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.AdvancementToast;
import net.minecraft.client.gui.components.toasts.Toast;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.client.gui.components.toasts.ToastManager$ToastInstance", priority = 1600)
abstract class ToastInstanceMixin {
   @Shadow
   @Final
   private Toast toast;

   @Shadow
   @Final
   private int firstSlotIndex;

   @Shadow
   private float visiblePortion;

   @Shadow
   protected boolean hasFinishedRendering;

   @Inject(
      method = "extractRenderState",
      at = @At("HEAD"),
      cancellable = true
   )
   private void l4jaddons$positionPs3Toast(GuiGraphicsExtractor graphics, int screenWidth, CallbackInfo ci) {
      if (!L4JAddonsConfig.isEnabled(Tweak.PS3_TROPHY_TOASTS) || !(this.toast instanceof AdvancementToast) || !(this.toast instanceof Ps3TrophyToastAccess toastAccess)) {
         return;
      }

      ci.cancel();
      if (this.hasFinishedRendering) {
         return;
      }

      int width = toastAccess.l4jaddons$ps3ToastWidth();
      float x = Ps3TrophyToast.x(screenWidth, width, this.visiblePortion);
      float y = Ps3TrophyToast.y(this.firstSlotIndex);
      graphics.pose().pushMatrix();
      graphics.pose().translate(x, y);
      toastAccess.l4jaddons$renderPs3Toast(graphics, this.visiblePortion);
      graphics.pose().popMatrix();
   }
}
