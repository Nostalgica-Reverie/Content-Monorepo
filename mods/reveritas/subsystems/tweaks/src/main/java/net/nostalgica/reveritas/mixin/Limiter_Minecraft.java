package net.nostalgica.reveritas.mixin;

import net.minecraft.client.Minecraft;
import net.nostalgica.reveritas.tweaks.FrameLimiter;
import org.lwjgl.opengl.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Minecraft.class)
public abstract class Limiter_Minecraft {
    @Shadow
    protected abstract void checkWindowResize();

    @Redirect(method = "runGameLoop", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/Display;sync(I)V", remap = false))
    private void reveritas$limit(int fps) {
        if (FrameLimiter.limit(fps)) {
            Display.processMessages();
            this.checkWindowResize();
        }
    }
}
