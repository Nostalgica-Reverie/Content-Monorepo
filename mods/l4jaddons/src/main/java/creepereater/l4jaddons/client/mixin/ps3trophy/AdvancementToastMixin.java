package creepereater.l4jaddons.client.mixin.ps3trophy;

import creepereater.l4jaddons.client.config.L4JAddonsConfig;
import creepereater.l4jaddons.client.features.ps3trophy.Ps3TrophyToast;
import creepereater.l4jaddons.client.features.ps3trophy.Ps3TrophyToastAccess;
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

@Mixin(value = AdvancementToast.class, priority = 1600)
abstract class AdvancementToastMixin implements Ps3TrophyToastAccess {
   @Shadow
   @Final
   private AdvancementHolder advancement;

   @Unique
   private int l4jaddons$width = 236;

   //? if >=1.21.11 {
   @Inject(
      method = "extractRenderState",
      at = @At("HEAD"),
      cancellable = true
   )
   private void l4jaddons$renderPs3Toast(GuiGraphicsExtractor graphics, Font font, long time, CallbackInfo ci) {
      if (!L4JAddonsConfig.isEnabled(Tweak.PS3_TROPHY_TOASTS)) {
         return;
      }

      ci.cancel();
      this.l4jaddons$renderPs3Toast(graphics, 1.0F);
   }

   @Inject(
      method = "getSoundEvent",
      at = @At("HEAD"),
      cancellable = true
   )
   private void l4jaddons$trophySound(CallbackInfoReturnable<SoundEvent> cir) {
      if (L4JAddonsConfig.isEnabled(Tweak.PS3_TROPHY_TOASTS)) {
         cir.setReturnValue(L4JAddonsSounds.TROPHY_UNLOCKED);
      }
   }
   //?}

   public int l4jaddons$ps3ToastWidth() {
      DisplayInfo display = this.l4jaddons$display();
      if (display != null) {
         this.l4jaddons$width = Ps3TrophyToast.width(display);
      }

      return this.l4jaddons$width;
   }

   public void l4jaddons$renderPs3Toast(GuiGraphicsExtractor graphics, float visiblePortion) {
      DisplayInfo display = this.l4jaddons$display();
      if (display == null) {
         return;
      }

      this.l4jaddons$width = Ps3TrophyToast.width(display);
      Ps3TrophyToast.render(graphics, display, this.advancement.id(), this.l4jaddons$width, visiblePortion);
   }

   @Unique
   private DisplayInfo l4jaddons$display() {
      return this.advancement.value().display().orElse(null);
   }
}
