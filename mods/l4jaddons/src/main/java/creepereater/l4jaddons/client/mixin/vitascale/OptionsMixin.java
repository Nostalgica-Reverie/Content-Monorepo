package creepereater.l4jaddons.client.mixin.vitascale;

import com.llamalad7.mixinextras.expression.Definition;
import com.llamalad7.mixinextras.expression.Expression;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import creepereater.l4jaddons.client.config.L4JAddonsConfig;
import creepereater.l4jaddons.config.Tweak;
import net.minecraft.client.Options;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = Options.class, priority = 1500)
public class OptionsMixin {
	@Definition(id = "overrideWidth", field = "Lnet/minecraft/client/Options;overrideWidth:I")
	@Expression("this.overrideWidth = ?")
	@WrapOperation(method = "@LFourJAddons:OptionsLFourJInit", at = @At("MIXINEXTRAS:EXPRESSION"))
	private void init(Options instance, int value, Operation<Void> original) {
		original.call(instance, L4JAddonsConfig.isEnabled(Tweak.VITA_SCALE) ? 960 : value);
	}

	@Definition(id = "overrideHeight", field = "Lnet/minecraft/client/Options;overrideHeight:I")
	@Expression("this.overrideHeight = ?")
	@WrapOperation(method = "@LFourJAddons:OptionsLFourJInit", at = @At("MIXINEXTRAS:EXPRESSION"))
	private void init2(Options instance, int value, Operation<Void> original) {
		original.call(instance, L4JAddonsConfig.isEnabled(Tweak.VITA_SCALE) ? 544 : value);
	}
}
