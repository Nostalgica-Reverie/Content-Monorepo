package creepereater.l4jaddons.client.mixin.tu1sky;

import creepereater.l4jaddons.client.features.tu1sky.Tu1Sky;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({FogRenderer.class})
abstract class FogRendererMixin {
   @Inject(
      method = {"computeFogColor"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void l4jaddons$computeFogColor(
      Camera camera, float tick, ClientLevel level, int renderDistance, float darknessScale, Vector4f color, CallbackInfo ci
   ) {
      if (Tu1Sky.enabled(level)) {
         color.set(Tu1Sky.fogColor(level, camera, camera.getFluidInCamera(), renderDistance, tick));
         ci.cancel();
      }
   }
}
