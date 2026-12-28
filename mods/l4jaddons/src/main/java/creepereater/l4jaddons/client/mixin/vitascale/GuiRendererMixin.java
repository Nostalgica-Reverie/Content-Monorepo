package creepereater.l4jaddons.client.mixin.vitascale;

import com.llamalad7.mixinextras.expression.Definition;
import com.llamalad7.mixinextras.expression.Expression;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.pipeline.RenderTarget;
import creepereater.l4jaddons.client.features.vitascale.access.GuiRendererExtension;
import creepereater.l4jaddons.client.features.vitascale.access.WindowRenderStateExtension;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.state.WindowRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(GuiRenderer.class)
public class GuiRendererMixin implements GuiRendererExtension {
	@WrapOperation(method = "draw", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;getMainRenderTarget()Lcom/mojang/blaze3d/pipeline/RenderTarget;"))
	RenderTarget draw(Minecraft instance, Operation<RenderTarget> original) {
		if (renderTarget != null) return renderTarget;
		return original.call(instance);
	}

	@Definition(id = "width", field = "Lnet/minecraft/client/renderer/state/WindowRenderState;width:I")
	@Definition(id = "windowState", local = @Local(type = WindowRenderState.class, name = "windowState"))
	@Expression("windowState.width")
	@WrapOperation(method = "draw", at = @At("MIXINEXTRAS:EXPRESSION"))
	int fixOrthoWidth(WindowRenderState instance, Operation<Integer> original) {
		if (renderTarget != null) return WindowRenderStateExtension.of(instance).l4jaddons$trueWidth();
		return original.call(instance);
	}

	@Definition(id = "height", field = "Lnet/minecraft/client/renderer/state/WindowRenderState;height:I")
	@Definition(id = "windowState", local = @Local(type = WindowRenderState.class, name = "windowState"))
	@Expression("windowState.height")
	@WrapOperation(method = "draw", at = @At("MIXINEXTRAS:EXPRESSION"))
	int fixOrthoHeight(WindowRenderState instance, Operation<Integer> original) {
		if (renderTarget != null) return WindowRenderStateExtension.of(instance).l4jaddons$trueHeight();
		return original.call(instance);
	}

	private @Unique RenderTarget renderTarget;
	@Override
	public RenderTarget l4jAddons$renderTarget() {
		return renderTarget;
	}

	@Override
	public void l4jAddons$renderTarget(RenderTarget target) {
		this.renderTarget = target;
	}
}
