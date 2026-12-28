package creepereater.l4jaddons.client.mixin.tu1sky;

import creepereater.l4jaddons.client.features.tu1sky.Tu1Sky;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import wily.legacy.client.LegacyCloudAtmosphere;

@Mixin({LegacyCloudAtmosphere.class})
abstract class LegacyCloudAtmosphereMixin {
   @Inject(
      method = {"areLegacyCloudHeightAndTextureEnabled"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private static void l4jaddons$useTu1CloudHeight(CallbackInfoReturnable<Boolean> cir) {
      if (Tu1Sky.enabled(Minecraft.getInstance().level)) {
         cir.setReturnValue(false);
      }
   }
}
