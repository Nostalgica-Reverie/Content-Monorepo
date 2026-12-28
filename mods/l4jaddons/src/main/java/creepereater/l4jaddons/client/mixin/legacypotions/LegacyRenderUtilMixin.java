package creepereater.l4jaddons.client.mixin.legacypotions;

import creepereater.l4jaddons.client.config.L4JAddonsConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import wily.factoryapi.base.config.FactoryConfig;
import wily.legacy.util.client.LegacyRenderUtil;

@Mixin(LegacyRenderUtil.class)
abstract class LegacyRenderUtilMixin {
   @Redirect(
      method = "renderPotionLevel",
      at = @At(value = "INVOKE", target = "Lwily/factoryapi/base/config/FactoryConfig;get()Ljava/lang/Object;")
   )
   private static Object l4jaddons$forcePotionBar(FactoryConfig<Boolean> config) {
      return L4JAddonsConfig.legacyPotionCreativeStorage() ? Boolean.TRUE : config.get();
   }
}
