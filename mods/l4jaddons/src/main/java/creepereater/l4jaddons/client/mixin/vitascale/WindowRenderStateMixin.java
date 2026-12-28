package creepereater.l4jaddons.client.mixin.vitascale;

import creepereater.l4jaddons.client.features.vitascale.access.WindowRenderStateExtension;
import net.minecraft.client.renderer.state.WindowRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(WindowRenderState.class)
public class WindowRenderStateMixin implements WindowRenderStateExtension {
	private @Unique int trueWidth;
	private @Unique int trueHeight;
	@Override
	public int l4jaddons$trueWidth() {
		return trueWidth;
	}

	@Override
	public void l4jaddons$trueWidth(int width) {
		this.trueWidth = width;
	}

	@Override
	public int l4jaddons$trueHeight() {
		return trueHeight;
	}

	@Override
	public void l4jaddons$trueHeight(int height) {
		this.trueHeight = height;
	}
}
