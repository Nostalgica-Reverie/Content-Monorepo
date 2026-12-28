package creepereater.l4jaddons.client.features.vitascale.access;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.gui.GuiRenderState;

public interface GameRendererExtension {
    GuiRenderer l4jAddons$customGuiRenderer();

    GuiRenderState l4jAddons$customGuiRenderState();

    void l4jAddons$renderCustomGui(RenderTarget target);

    static <T extends GameRenderer & GameRendererExtension> T of(GameRenderer gameRenderer) {
        return (T) (Object) gameRenderer;
    }
}