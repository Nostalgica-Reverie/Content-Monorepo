package creepereater.l4jaddons.client.mixin.vitascale;

import com.llamalad7.mixinextras.expression.Definition;
import com.llamalad7.mixinextras.expression.Expression;import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.pipeline.MainTarget;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import creepereater.l4jaddons.client.features.vitascale.access.GameRendererExtension;
import creepereater.l4jaddons.client.features.vitascale.access.MinecraftExtension;
import creepereater.l4jaddons.client.features.vitascale.access.WindowExtension;
import creepereater.l4jaddons.client.features.vitascale.access.WindowRenderStateExtension;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.WindowRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.OptionalInt;

@Mixin(Minecraft.class)
public abstract class MinecraftMixin implements MinecraftExtension {
	@Shadow
	public abstract Window getWindow();
	@Shadow
	@Final
	public GameRenderer gameRenderer;

	@Shadow
	@Final
	private Window window;
	private @Unique RenderTarget scaledRenderTarget;

	@Definition(id = "height", field = "Lnet/minecraft/client/renderer/state/WindowRenderState;height:I")
	@Definition(id = "windowRenderState", local = @Local(type = WindowRenderState.class, name = "windowRenderState"))
	@Expression("windowRenderState.height = ?")
	// if your IDE is erroring here, ignore it, seems like a bug
	@Inject(method = "<init>", at = @At("MIXINEXTRAS:EXPRESSION"))
	<T extends WindowRenderState & WindowRenderStateExtension> void thatinitthing(CallbackInfo ci, @Local(name = "windowRenderState") T windowRenderState) {
		var windowEx = WindowExtension.of(window);
		windowRenderState.l4jaddons$trueWidth(windowEx.l4jaddons$trueFramebufferWidth());
		windowRenderState.l4jaddons$trueHeight(windowEx.l4jaddons$trueFramebufferHeight());
	}

	@WrapOperation(method = "renderFrame", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/pipeline/RenderTarget;blitToScreen()V"))
	void renderFrame(RenderTarget instance, Operation<Void> original) {
		//noinspection JavacQuirks
		var window = WindowExtension.of(getWindow());
		if (scaledRenderTarget == null) {
			//noinspection DataFlowIssue
			scaledRenderTarget = new MainTarget(window.l4jaddons$trueFramebufferWidth(), window.l4jaddons$trueFramebufferHeight());
		}

		//noinspection DataFlowIssue
		try (RenderPass renderPass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Blit render target", scaledRenderTarget.getColorTextureView(), OptionalInt.empty())) {
			renderPass.setPipeline(RenderPipelines.ENTITY_OUTLINE_BLIT);
			RenderSystem.bindDefaultUniforms(renderPass);
			renderPass.bindTexture("InSampler", instance.getColorTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
			renderPass.draw(0, 3);
		}
		GameRendererExtension.of(gameRenderer).l4jAddons$renderCustomGui(scaledRenderTarget);
		scaledRenderTarget.blitToScreen();
	}

	@Override
	public RenderTarget l4jAddons$scaledRenderTarget() {
		return scaledRenderTarget;
	}
}
