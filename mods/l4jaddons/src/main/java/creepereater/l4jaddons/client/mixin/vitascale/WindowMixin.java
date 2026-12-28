package creepereater.l4jaddons.client.mixin.vitascale;

import com.llamalad7.mixinextras.expression.Definition;import com.llamalad7.mixinextras.expression.Expression;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.ref.LocalIntRef;
import com.mojang.blaze3d.platform.Window;
import creepereater.l4jaddons.client.config.L4JAddonsConfig;
import creepereater.l4jaddons.client.features.vitascale.access.WindowExtension;
import creepereater.l4jaddons.config.Tweak;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Window.class)
public class WindowMixin implements WindowExtension {
	@Inject(method = "onFramebufferResize", at = @At("HEAD"))
	private void onFramebufferResize(CallbackInfo ci, @Local(name = "newWidth", argsOnly = true) LocalIntRef newWidth, @Local(name = "newHeight", argsOnly = true) LocalIntRef newHeight) {
		if (!L4JAddonsConfig.isEnabled(Tweak.VITA_SCALE)) return;
		newWidth.set((int) ((trueFramebufferWidth = newWidth.get()) * (720d/960d)));
		newHeight.set((int) ((trueFramebufferHeight = newHeight.get()) * (408d/544d)));
	}

	@Definition(id = "framebufferHeight", field = "Lcom/mojang/blaze3d/platform/Window;framebufferHeight:I")
	@Expression("this.framebufferHeight = ?")
	@WrapOperation(method = "refreshFramebufferSize", at = @At("MIXINEXTRAS:EXPRESSION"))
	private void refreshFramebufferSize(Window instance, int value, Operation<Void> original) {
		original.call(instance, (int) ((trueFramebufferHeight = value) * (L4JAddonsConfig.isEnabled(Tweak.VITA_SCALE) ? (408d/544d) : 1)));
	}

	@Definition(id = "framebufferWidth", field = "Lcom/mojang/blaze3d/platform/Window;framebufferWidth:I")
	@Expression("this.framebufferWidth = ?")
	@WrapOperation(method = "refreshFramebufferSize", at = @At("MIXINEXTRAS:EXPRESSION"))
	private void refreshFramebufferSize2(Window instance, int value, Operation<Void> original) {
		original.call(instance, (int) ((trueFramebufferWidth = value) * (L4JAddonsConfig.isEnabled(Tweak.VITA_SCALE) ? (720d/960d) : 1)));
	}

	private @Unique int trueFramebufferWidth;
	private @Unique int trueFramebufferHeight;

	@Override
	public int l4jaddons$trueFramebufferWidth() {
		return trueFramebufferWidth;
	}

	@Override
	public int l4jaddons$trueFramebufferHeight() {
		return trueFramebufferHeight;
	}
}
