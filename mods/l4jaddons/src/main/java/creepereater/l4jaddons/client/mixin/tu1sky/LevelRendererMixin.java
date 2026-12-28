package creepereater.l4jaddons.client.mixin.tu1sky;

import creepereater.l4jaddons.client.features.tu1sky.Tu1Sky;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({LevelRenderer.class})
abstract class LevelRendererMixin {
   @Shadow
   private ClientLevel level;
   @Shadow
   @Final
   private LevelRenderState levelRenderState;

   @Inject(
      method = {"extractLevel"},
      at = {@At("TAIL")}
   )
   private void l4jaddons$extractTu1Clouds(DeltaTracker tracker, Camera camera, float tick, CallbackInfo ci) {
      if (Tu1Sky.enabled(this.level)) {
         this.levelRenderState.cloudColor = Tu1Sky.cloudColor(this.level, tick);
         this.levelRenderState.cloudHeight = Tu1Sky.CLOUD_HEIGHT;
      }
   }
}
