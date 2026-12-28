package creepereater.l4jaddons.client.mixin.vitascale;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.pipeline.RenderTarget;
import creepereater.l4jaddons.client.features.vitascale.VitaScale;
import creepereater.l4jaddons.client.features.vitascale.access.MinecraftExtension;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;

import java.io.File;
import java.util.function.Consumer;

@Mixin(Screenshot.class)
public class ScreenshotMixin {
	@WrapMethod(method = "grab(Ljava/io/File;Lcom/mojang/blaze3d/pipeline/RenderTarget;Ljava/util/function/Consumer;)V")
	private static void sc(File workDir, RenderTarget target, Consumer<Component> callback, Operation<Void> original) {
		var mc = MinecraftExtension.of(Minecraft.getInstance());
		if (target == mc.getMainRenderTarget() && VitaScale.isEnabled()) {
			target = mc.l4jAddons$scaledRenderTarget();
		}
		original.call(workDir, target, callback);
	}
}
