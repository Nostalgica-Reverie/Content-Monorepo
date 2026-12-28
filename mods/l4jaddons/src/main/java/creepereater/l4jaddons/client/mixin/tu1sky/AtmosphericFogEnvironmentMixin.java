package creepereater.l4jaddons.client.mixin.tu1sky;

import creepereater.l4jaddons.client.features.tu1sky.Tu1Sky;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.environment.AtmosphericFogEnvironment;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({AtmosphericFogEnvironment.class})
abstract class AtmosphericFogEnvironmentMixin {
   @Inject(
      method = {"setupFog"},
      at = {@At("TAIL")}
   )
   private void l4jaddons$setupCloudFog(FogData fogData, Camera camera, ClientLevel level, float viewDistance, DeltaTracker tracker, CallbackInfo ci) {
      if (Tu1Sky.enabled(level)) {
         fogData.cloudEnd = Math.max(fogData.environmentalEnd, Tu1Sky.CLOUD_DISTANCE_BLOCKS);
      }
   }
}
