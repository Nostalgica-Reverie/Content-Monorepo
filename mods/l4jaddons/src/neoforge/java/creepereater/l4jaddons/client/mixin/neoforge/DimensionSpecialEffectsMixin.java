package creepereater.l4jaddons.client.mixin.neoforge;

import creepereater.l4jaddons.client.features.tu1sky.Tu1Sky;
import creepereater.l4jaddons.compat.ARGB;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = DimensionSpecialEffects.class, priority = 900)
abstract class DimensionSpecialEffectsMixin {
   @Inject(method = "getCloudHeight", at = @At("HEAD"), cancellable = true)
   private void l4jaddons$tu1CloudHeight(CallbackInfoReturnable<Float> cir) {
      if (this.l4jaddons$isTu1Sky()) {
         cir.setReturnValue(Tu1Sky.CLOUD_HEIGHT);
      }
   }

   @Inject(method = "getSunriseColor", at = @At("HEAD"), cancellable = true)
   private void l4jaddons$tu1Sunrise(float timeOfDay, float tick, CallbackInfoReturnable<float[]> cir) {
      if (this.l4jaddons$isTu1Sky()) {
         int color = Tu1Sky.sunriseColor(Minecraft.getInstance().level, tick);
         cir.setReturnValue(color == 0 ? null : new float[]{ARGB.redFloat(color), ARGB.greenFloat(color), ARGB.blueFloat(color), ARGB.alphaFloat(color)});
      }
   }

   @Unique
   private boolean l4jaddons$isTu1Sky() {
      ClientLevel level = Minecraft.getInstance().level;
      return Tu1Sky.enabled(level) && level.effects() == (Object)this;
   }
}
