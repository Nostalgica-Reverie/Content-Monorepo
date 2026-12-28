package creepereater.l4jaddons.client.mixin.vitascale;

import com.llamalad7.mixinextras.expression.Definition;
import com.llamalad7.mixinextras.expression.Expression;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.Window;
import creepereater.l4jaddons.client.config.L4JAddonsConfig;
import creepereater.l4jaddons.client.features.vitascale.VitaScale;
import creepereater.l4jaddons.client.features.vitascale.access.GameRendererExtension;
import creepereater.l4jaddons.client.features.vitascale.access.GuiRendererExtension;
import creepereater.l4jaddons.client.features.vitascale.access.MinecraftExtension;
import creepereater.l4jaddons.client.features.vitascale.access.WindowExtension;
import creepereater.l4jaddons.client.features.vitascale.access.WindowRenderStateExtension;
import creepereater.l4jaddons.config.Tweak;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.gui.render.pip.GuiBannerResultRenderer;
import net.minecraft.client.gui.render.pip.GuiBookModelRenderer;
import net.minecraft.client.gui.render.pip.GuiEntityRenderer;
import net.minecraft.client.gui.render.pip.GuiProfilerChartRenderer;
import net.minecraft.client.gui.render.pip.GuiSignRenderer;
import net.minecraft.client.gui.render.pip.GuiSkinRenderer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.client.renderer.state.WindowRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.resources.model.ModelManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(GameRenderer.class)
public class GameRendererMixin implements GameRendererExtension {
	@Shadow
	@Final
	private SubmitNodeStorage submitNodeStorage;
	@Shadow
	@Final
	private FeatureRenderDispatcher featureRenderDispatcher;
	@Shadow
	@Final
	private Minecraft minecraft;
	@Shadow
	@Final
	private FogRenderer fogRenderer;
	private final @Unique GuiRenderState customGuiRenderState = new GuiRenderState();

	private @Final @Mutable @Unique GuiRenderer customGuiRenderer;
	@Inject(method = "<init>", at = @At("TAIL"))
	void initTail(Minecraft minecraft, ItemInHandRenderer itemInHandRenderer, RenderBuffers renderBuffers, ModelManager modelManager, CallbackInfo ci) {
		MultiBufferSource.BufferSource bufferSource = renderBuffers.bufferSource();
		customGuiRenderer = new GuiRenderer(
				customGuiRenderState,
				bufferSource,
				submitNodeStorage,
				featureRenderDispatcher,
				List.of(
						new GuiEntityRenderer(bufferSource, minecraft.getEntityRenderDispatcher()),
						new GuiSkinRenderer(bufferSource),
						new GuiBookModelRenderer(bufferSource),
						new GuiBannerResultRenderer(bufferSource, minecraft.getAtlasManager()),
						new GuiSignRenderer(bufferSource, minecraft.getAtlasManager()),
						new GuiProfilerChartRenderer(bufferSource)
				)
		);
	}

	@Definition(id = "height", field = "Lnet/minecraft/client/renderer/state/WindowRenderState;height:I")
	@Definition(id = "windowState", local = @Local(type = WindowRenderState.class, name = "windowState"))
	@Expression("windowState.height = ?")
	@Inject(method = "extractWindow", at = @At("MIXINEXTRAS:EXPRESSION"))
	<A extends WindowRenderState & WindowRenderStateExtension, B extends Window & WindowExtension> void correctDimensions(CallbackInfo ci, @Local(name = "windowState") A windowState, @Local(name = "window") B window) {
		windowState.l4jaddons$trueWidth(window.l4jaddons$trueFramebufferWidth());
		windowState.l4jaddons$trueHeight(window.l4jaddons$trueFramebufferHeight());
	}

	@Inject(method = "extract", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;extractGui(Lnet/minecraft/client/DeltaTracker;ZZ)V"))
	private void extractCustomGui(DeltaTracker deltaTracker, boolean advanceGameTime, CallbackInfo ci) {
		this.customGuiRenderState.reset();
		GuiGraphicsExtractor extractor = new GuiGraphicsExtractor(this.minecraft, this.customGuiRenderState, 0, 0);
		VitaScale.extractRenderState(this.minecraft, extractor);
	}

	@Override
	public GuiRenderer l4jAddons$customGuiRenderer() {
		return customGuiRenderer;
	}

	@Override
	public GuiRenderState l4jAddons$customGuiRenderState() {
		return customGuiRenderState;
	}

	@Override
	public void l4jAddons$renderCustomGui(RenderTarget target) {
		var renderer = GuiRendererExtension.of(customGuiRenderer);
		renderer.l4jAddons$renderTarget(target);
		renderer.render(this.fogRenderer.getBuffer(FogRenderer.FogMode.NONE));
		renderer.endFrame();
		renderer.l4jAddons$renderTarget(null);
	}

	@Inject(method = "resize", at = @At("RETURN"))
	void resize(int width, int height, CallbackInfo ci) {
		MinecraftExtension.of(minecraft).l4jAddons$scaledRenderTarget().resize((int) (width / (L4JAddonsConfig.isEnabled(Tweak.VITA_SCALE) ? (408d / 544d) : 1)), (int) (height / (L4JAddonsConfig.isEnabled(Tweak.VITA_SCALE) ? (720d / 960d) : 1)));
	}
}
