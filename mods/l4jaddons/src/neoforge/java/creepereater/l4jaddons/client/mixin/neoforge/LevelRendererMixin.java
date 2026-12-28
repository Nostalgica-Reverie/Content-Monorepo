package creepereater.l4jaddons.client.mixin.neoforge;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import creepereater.l4jaddons.client.features.tu1sky.Tu1Sky;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
   @Shadow
   private ClientLevel level;

   @ModifyConstant(method = "drawStars", constant = @Constant(floatValue = 0.15F))
   private float l4jaddons$betaStarBaseSize(float value) {
      return Tu1Sky.enabled() ? 0.25F : value;
   }

   @ModifyConstant(method = "drawStars", constant = @Constant(floatValue = 0.1F))
   private float l4jaddons$betaStarSizeRange(float value) {
      return Tu1Sky.enabled() ? 0.25F : value;
   }

   @ModifyExpressionValue(method = "renderSky", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientLevel$ClientLevelData;getHorizonHeight(Lnet/minecraft/world/level/LevelHeightAccessor;)D"))
   private double l4jaddons$hideDarkDisc(double height) {
      return Tu1Sky.enabled(this.level) ? Double.NEGATIVE_INFINITY : height;
   }

   @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;renderClouds(Lcom/mojang/blaze3d/vertex/PoseStack;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;FDDD)V"))
   private void l4jaddons$extendCloudFog(LevelRenderer renderer, PoseStack pose, Matrix4f frustum, Matrix4f projection, float tick, double x, double y, double z, Operation<Void> original) {
      if (!Tu1Sky.enabled(this.level)) {
         original.call(renderer, pose, frustum, projection, tick, x, y, z);
         return;
      }

      float fogEnd = RenderSystem.getShaderFogEnd();
      RenderSystem.setShaderFogEnd(Math.max(fogEnd, Tu1Sky.CLOUD_DISTANCE_BLOCKS));
      original.call(renderer, pose, frustum, projection, tick, x, y, z);
      RenderSystem.setShaderFogEnd(fogEnd);
   }
}
