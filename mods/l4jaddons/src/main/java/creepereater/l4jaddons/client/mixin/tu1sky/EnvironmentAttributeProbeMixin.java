package creepereater.l4jaddons.client.mixin.tu1sky;

import creepereater.l4jaddons.client.features.tu1sky.Tu1Sky;
import net.minecraft.client.Minecraft;
import net.minecraft.world.attribute.EnvironmentAttribute;
import net.minecraft.world.attribute.EnvironmentAttributeProbe;
import net.minecraft.world.attribute.EnvironmentAttributes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({EnvironmentAttributeProbe.class})
abstract class EnvironmentAttributeProbeMixin {
   @Inject(
      method = {"getValue"},
      at = {@At("HEAD")},
      cancellable = true
   )
   @SuppressWarnings("unchecked")
   private <Value> void l4jaddons$tu1CloudHeight(EnvironmentAttribute<Value> attribute, float tick, CallbackInfoReturnable<Value> cir) {
      if (attribute == EnvironmentAttributes.CLOUD_HEIGHT && Tu1Sky.enabled(Minecraft.getInstance().level)) {
         cir.setReturnValue((Value)Float.valueOf(Tu1Sky.CLOUD_HEIGHT));
      }
   }
}
