package net.nostalgica.reveritas.mixin;

import net.nostalgica.reveritas.tweaks.FrameSwap;
import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Pseudo
@Mixin(targets = "wily.legacy.client.LegacyGamma", remap = false)
public abstract class Gamma_LegacyGamma {
    @Redirect(method = "render", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL11;glCopyTexSubImage2D(IIIIIIII)V"), require = 0)
    private static void reveritas$swapInsteadOfCopy(int target, int level, int offsetX, int offsetY, int x, int y, int width, int height) {
        if (!FrameSwap.swap(width, height)) GL11.glCopyTexSubImage2D(target, level, offsetX, offsetY, x, y, width, height);
    }
}
