package creepereater.l4jaddons.client.mixin.xboxachievement;

import creepereater.l4jaddons.client.config.L4JAddonsConfig;
import creepereater.l4jaddons.client.features.xboxachievement.XboxAchievementToast;
import creepereater.l4jaddons.client.features.xboxachievement.XboxAchievementToastAccess;
import creepereater.l4jaddons.config.Tweak;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.AdvancementToast;
import net.minecraft.client.gui.components.toasts.Toast;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.client.gui.components.toasts.ToastManager$ToastInstance", priority = 1500)
abstract class ToastInstanceMixin {
   @Shadow
   @Final
   private Toast toast;

   @Shadow
   @Final
   private int firstSlotIndex;

   @Shadow
   private long fullyVisibleFor;

   @Shadow
   private float visiblePortion;

   @Shadow
   protected boolean hasFinishedRendering;

   @Inject(
      method = "extractRenderState",
      at = @At("HEAD"),
      cancellable = true
   )
   private void l4jaddons$positionXboxToast(GuiGraphicsExtractor graphics, int screenWidth, CallbackInfo ci) {
      if (!this.l4jaddons$useXboxToast() || !(this.toast instanceof AdvancementToast) || !(this.toast instanceof XboxAchievementToastAccess toastAccess)) {
         return;
      }

      ci.cancel();
      if (this.hasFinishedRendering) {
         return;
      }

      Font font = Minecraft.getInstance().font;
      int width = toastAccess.l4jaddons$toastWidth(font);
      float x = Math.max(0.0F, (screenWidth - width) / 2.0F);
      float y = XboxAchievementToast.y(this.firstSlotIndex);
      graphics.pose().pushMatrix();
      graphics.pose().translate(x, y);
      toastAccess.l4jaddons$renderXboxToast(graphics, font, this.fullyVisibleFor, this.visiblePortion);
      graphics.pose().popMatrix();
   }

   @Unique
   private boolean l4jaddons$useXboxToast() {
      return L4JAddonsConfig.isEnabled(Tweak.XBOX_360_ACHIEVEMENT_TOASTS) && !L4JAddonsConfig.isEnabled(Tweak.PS3_TROPHY_TOASTS);
   }
}
