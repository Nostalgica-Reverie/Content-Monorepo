package creepereater.l4jaddons.client.mixin.addonoptions;

import creepereater.l4jaddons.client.config.L4JAddonsConfig;
import java.util.Map;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import wily.legacy.client.OptionsPreset;

@Mixin(OptionsPreset.class)
abstract class OptionsPresetMixin {
   @Shadow
   public abstract Map<String, Object> legacyOptions();

   @Inject(method = "applyAndSave", at = @At("TAIL"))
   private void l4jaddons$saveAddonOptions(CallbackInfo ci) {
      L4JAddonsConfig.saveLegacyOptionPresetOptions(legacyOptions());
   }
}
