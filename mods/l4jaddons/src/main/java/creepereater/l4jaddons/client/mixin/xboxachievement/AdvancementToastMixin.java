package creepereater.l4jaddons.client.mixin.xboxachievement;

import creepereater.l4jaddons.client.config.L4JAddonsConfig;
import creepereater.l4jaddons.client.features.xboxachievement.XboxAchievementToast;
import creepereater.l4jaddons.client.features.xboxachievement.XboxAchievementToastAccess;
import creepereater.l4jaddons.config.Tweak;
import creepereater.l4jaddons.sound.L4JAddonsSounds;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.AdvancementToast;
import net.minecraft.sounds.SoundEvent;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = AdvancementToast.class, priority = 1500)
abstract class AdvancementToastMixin implements XboxAchievementToastAccess {
   @Shadow
   @Final
   private AdvancementHolder advancement;

   @Unique
   private int l4jaddons$width = 300;

   //? if >=1.21.11 {
   @Inject(
      method = "extractRenderState",
      at = @At("HEAD"),
      cancellable = true
   )
   private void l4jaddons$renderXboxToast(GuiGraphicsExtractor graphics, Font font, long time, CallbackInfo ci) {
      if (!this.l4jaddons$useXboxToast()) {
         return;
      }

      ci.cancel();
      this.l4jaddons$renderXboxToast(graphics, font, time, 1.0F);
   }

   @Inject(
      method = "getSoundEvent",
      at = @At("HEAD"),
      cancellable = true
   )
   private void l4jaddons$achievementSound(CallbackInfoReturnable<SoundEvent> cir) {
      if (this.l4jaddons$useXboxToast()) {
         cir.setReturnValue(L4JAddonsSounds.ACHIEVEMENT_UNLOCKED);
      }
   }
   //?}

   public int l4jaddons$toastWidth(Font font) {
      DisplayInfo display = this.l4jaddons$display();
      if (display != null) {
         this.l4jaddons$width = XboxAchievementToast.width(font, display);
      }

      return this.l4jaddons$width;
   }

   public void l4jaddons$renderXboxToast(GuiGraphicsExtractor graphics, Font font, long time, float visiblePortion) {
      DisplayInfo display = this.l4jaddons$display();
      if (display == null) {
         return;
      }

      this.l4jaddons$width = XboxAchievementToast.width(font, display);
      XboxAchievementToast.render(graphics, font, display, this.l4jaddons$width, time, visiblePortion);
   }

   @Unique
   private DisplayInfo l4jaddons$display() {
      return this.advancement.value().display().orElse(null);
   }

   @Unique
   private boolean l4jaddons$useXboxToast() {
      return L4JAddonsConfig.isEnabled(Tweak.XBOX_360_ACHIEVEMENT_TOASTS) && !L4JAddonsConfig.isEnabled(Tweak.PS3_TROPHY_TOASTS);
   }
}
