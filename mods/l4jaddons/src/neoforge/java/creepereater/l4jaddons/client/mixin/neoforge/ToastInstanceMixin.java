package creepereater.l4jaddons.client.mixin.neoforge;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import creepereater.l4jaddons.client.config.L4JAddonsConfig;
import creepereater.l4jaddons.client.features.ps3trophy.Ps3TrophyToast;
import creepereater.l4jaddons.client.features.ps3trophy.Ps3TrophyToastAccess;
import creepereater.l4jaddons.client.features.xboxachievement.XboxAchievementToast;
import creepereater.l4jaddons.client.features.xboxachievement.XboxAchievementToastAccess;
import creepereater.l4jaddons.config.Tweak;
import creepereater.l4jaddons.sound.L4JAddonsSounds;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.toasts.AdvancementToast;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastComponent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "net.minecraft.client.gui.components.toasts.ToastComponent$ToastInstance")
abstract class ToastInstanceMixin {
   @Shadow
   @Final
   int index;
   @Unique
   private boolean l4jaddons$playedSound;

   @Shadow
   private float getVisibility(long time) {
      throw new AssertionError();
   }

   @WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/toasts/Toast;render(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/gui/components/toasts/ToastComponent;J)Lnet/minecraft/client/gui/components/toasts/Toast$Visibility;"))
   private Toast.Visibility l4jaddons$renderConsoleToast(Toast toast, GuiGraphics graphics, ToastComponent component, long time, Operation<Toast.Visibility> original) {
      boolean ps3 = L4JAddonsConfig.isEnabled(Tweak.PS3_TROPHY_TOASTS);
      if (!(toast instanceof AdvancementToast) || !ps3 && !L4JAddonsConfig.isEnabled(Tweak.XBOX_360_ACHIEVEMENT_TOASTS)) {
         return original.call(toast, graphics, component, time);
      }

      float visiblePortion = this.getVisibility(Util.getMillis());
      graphics.pose().popPose();
      graphics.pose().pushPose();
      if (ps3) {
         Ps3TrophyToastAccess access = (Ps3TrophyToastAccess)toast;
         float x = Ps3TrophyToast.x(graphics.guiWidth(), access.l4jaddons$ps3ToastWidth(), visiblePortion);
         graphics.pose().translate(x, Ps3TrophyToast.y(this.index), 800.0F);
         access.l4jaddons$renderPs3Toast(graphics, visiblePortion);
      } else {
         XboxAchievementToastAccess access = (XboxAchievementToastAccess)toast;
         Font font = component.getMinecraft().font;
         float x = Math.max(0.0F, (graphics.guiWidth() - access.l4jaddons$toastWidth(font)) / 2.0F);
         graphics.pose().translate(x, XboxAchievementToast.y(this.index), 800.0F);
         access.l4jaddons$renderXboxToast(graphics, font, time, visiblePortion);
      }

      if (!this.l4jaddons$playedSound) {
         this.l4jaddons$playedSound = true;
         SoundEvent sound = ps3 ? L4JAddonsSounds.TROPHY_UNLOCKED : L4JAddonsSounds.ACHIEVEMENT_UNLOCKED;
         component.getMinecraft().getSoundManager().play(SimpleSoundInstance.forUI(sound, 1.0F, 1.0F));
      }

      return time >= 5000.0 * component.getNotificationDisplayTimeMultiplier() ? Toast.Visibility.HIDE : Toast.Visibility.SHOW;
   }
}
