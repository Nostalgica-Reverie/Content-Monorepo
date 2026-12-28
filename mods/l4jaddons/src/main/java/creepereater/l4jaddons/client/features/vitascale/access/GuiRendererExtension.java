package creepereater.l4jaddons.client.features.vitascale.access;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.gui.render.GuiRenderer;

public interface GuiRendererExtension {
	RenderTarget l4jAddons$renderTarget();
	void l4jAddons$renderTarget(RenderTarget target);

	static <T extends GuiRenderer & GuiRendererExtension> T of(GuiRenderer guiRenderer) {
		return (T) (Object) guiRenderer;
	}
}
