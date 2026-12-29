package net.nostalgica.celeritas.tweaks.mixin;

import net.minecraft.client.Minecraft;
import net.nostalgica.celeritas.tweaks.FrameLimiter;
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
    private void celeritas$limit(int fps) {
        // Input was read before the wait, so without another look the next frame would use input as old as the wait.
        if (FrameLimiter.limit(fps)) {
            Display.processMessages();
            this.checkWindowResize();
        }
    }
}
