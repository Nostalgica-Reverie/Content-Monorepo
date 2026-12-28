package creepereater.l4jaddons.client.features.vitascale.access;

import com.mojang.blaze3d.platform.Window;

public interface WindowExtension {
	int l4jaddons$trueFramebufferWidth();
	int l4jaddons$trueFramebufferHeight();

	static <T extends Window & WindowExtension> T of(Window window) {
		return (T) (Object) window;
	}
}
