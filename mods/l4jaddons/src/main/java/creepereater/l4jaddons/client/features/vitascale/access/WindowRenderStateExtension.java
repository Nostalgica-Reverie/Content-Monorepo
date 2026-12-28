package creepereater.l4jaddons.client.features.vitascale.access;

import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.renderer.state.WindowRenderState;

public interface WindowRenderStateExtension {
	int l4jaddons$trueWidth();
	void l4jaddons$trueWidth(int width);
	int l4jaddons$trueHeight();
	void l4jaddons$trueHeight(int height);

	static <T extends WindowRenderState & WindowRenderStateExtension> T of(WindowRenderState windowRenderState) {
		return (T) (Object) windowRenderState;
	}
}
