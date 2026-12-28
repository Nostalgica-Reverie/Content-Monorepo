package creepereater.l4jaddons.client.mixin.tu1sky;

import creepereater.l4jaddons.client.features.tu1sky.Tu1Sky;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.CloudRenderer;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = CloudRenderer.class, priority = 900)
abstract class CloudRendererMixin {
   @Unique
   private float l4jaddons$currentTick;

   @Inject(
      method = {"render"},
      at = {@At("HEAD")}
   )
   private void l4jaddons$beginCloudRender(
      int color, CloudStatus status, float height, int range, Vec3 cameraPos, long gameTime, float tick, CallbackInfo ci
   ) {
      this.l4jaddons$currentTick = tick;
   }

   @ModifyVariable(
      method = {"render"},
      at = @At("HEAD"),
      argsOnly = true,
      index = 3
   )
   private float l4jaddons$cloudHeight(float height) {
      return useTu1CloudHeight() ? Tu1Sky.CLOUD_HEIGHT : height;
   }

   @ModifyArg(
      method = {"render"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/util/ARGB;vector4fFromARGB32(I)Lorg/joml/Vector4f;"
      )
   )
   private int l4jaddons$cloudColor(int color) {
      ClientLevel level = Minecraft.getInstance().level;
      return Tu1Sky.enabled(level) ? Tu1Sky.cloudColor(level, this.l4jaddons$currentTick) : color;
   }

   private static boolean useTu1CloudHeight() {
      return Tu1Sky.enabled(Minecraft.getInstance().level);
   }
}
