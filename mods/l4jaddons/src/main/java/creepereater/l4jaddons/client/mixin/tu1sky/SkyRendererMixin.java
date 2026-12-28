package creepereater.l4jaddons.client.mixin.tu1sky;

import creepereater.l4jaddons.client.features.tu1sky.Tu1Sky;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({SkyRenderer.class})
abstract class SkyRendererMixin {
   @Inject(
      method = {"extractRenderState"},
      at = {@At("TAIL")}
   )
   private void l4jaddons$extractBetaSky(ClientLevel level, float tick, Camera camera, SkyRenderState state, CallbackInfo ci) {
      if (Tu1Sky.enabled(level)) {
         int skyColor = Tu1Sky.skyColor(level, camera.position(), tick);
         state.skyColor = skyColor;
         state.starBrightness = Tu1Sky.starBrightness(level, tick);
         state.sunriseAndSunsetColor = Tu1Sky.sunriseColor(level, tick);
         state.shouldRenderDarkDisc = false;
      }
   }

   @ModifyConstant(
      method = {"buildStars"},
      constant = {@Constant(
         floatValue = 0.15F
      )}
   )
   private float l4jaddons$betaStarBaseSize(float value) {
      return Tu1Sky.enabled() ? 0.25F : value;
   }

   @ModifyConstant(
      method = {"buildStars"},
      constant = {@Constant(
         floatValue = 0.1F
      )}
   )
   private float l4jaddons$betaStarSizeRange(float value) {
      return Tu1Sky.enabled() ? 0.25F : value;
   }
}
