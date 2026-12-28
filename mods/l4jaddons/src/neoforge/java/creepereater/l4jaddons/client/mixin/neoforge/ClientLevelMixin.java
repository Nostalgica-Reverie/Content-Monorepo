package creepereater.l4jaddons.client.mixin.neoforge;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import creepereater.l4jaddons.client.features.tu1sky.Tu1Sky;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = ClientLevel.class, priority = 1500)
abstract class ClientLevelMixin {
   @ModifyReturnValue(method = "getSkyColor", at = @At("RETURN"))
   private Vec3 l4jaddons$tu1SkyColor(Vec3 color, Vec3 pos, float tick) {
      ClientLevel level = (ClientLevel)(Object)this;
      return Tu1Sky.enabled(level) ? Vec3.fromRGB24(Tu1Sky.skyColor(level, pos, tick)) : color;
   }

   @ModifyReturnValue(method = "getCloudColor", at = @At("RETURN"))
   private Vec3 l4jaddons$tu1CloudColor(Vec3 color, float tick) {
      ClientLevel level = (ClientLevel)(Object)this;
      return Tu1Sky.enabled(level) ? Vec3.fromRGB24(Tu1Sky.cloudColor(level, tick)) : color;
   }

   @ModifyReturnValue(method = "getStarBrightness", at = @At("RETURN"))
   private float l4jaddons$tu1StarBrightness(float brightness, float tick) {
      ClientLevel level = (ClientLevel)(Object)this;
      return Tu1Sky.enabled(level) ? Tu1Sky.starBrightness(level, tick) : brightness;
   }
}
