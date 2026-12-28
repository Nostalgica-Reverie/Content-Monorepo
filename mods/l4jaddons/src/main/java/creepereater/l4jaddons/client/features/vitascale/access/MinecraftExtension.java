package creepereater.l4jaddons.client.features.vitascale.access;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.Minecraft;

public interface MinecraftExtension {
	RenderTarget l4jAddons$scaledRenderTarget();

	static <T extends Minecraft & MinecraftExtension> T of(Minecraft minecraft) {
		return (T) (Object) minecraft;
	}
}
