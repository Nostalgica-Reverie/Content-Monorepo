package creepereater.l4jaddons.client.mixin.neoforge;

import com.mojang.blaze3d.systems.RenderSystem;
import creepereater.l4jaddons.client.features.tu1sky.Tu1Sky;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = FogRenderer.class, priority = 900)
abstract class FogRendererMixin {
   @Shadow
   private static float fogRed;
   @Shadow
   private static float fogGreen;
   @Shadow
   private static float fogBlue;

   @Inject(method = "setupColor", at = @At("HEAD"), cancellable = true)
   private static void l4jaddons$tu1FogColor(Camera camera, float tick, ClientLevel level, int renderDistance, float darkness, CallbackInfo ci) {
      if (!Tu1Sky.enabled(level)) {
         return;
      }

      Vector4f color = Tu1Sky.fogColor(level, camera, camera.getFluidInCamera(), renderDistance, tick);
      fogRed = color.x;
      fogGreen = color.y;
      fogBlue = color.z;
      RenderSystem.clearColor(fogRed, fogGreen, fogBlue, 0.0F);
      ci.cancel();
   }
}
