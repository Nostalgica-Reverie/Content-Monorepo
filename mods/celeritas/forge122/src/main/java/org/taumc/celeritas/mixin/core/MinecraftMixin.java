package org.taumc.celeritas.mixin.core;

import net.minecraft.client.Minecraft;
import org.embeddedt.embeddium.impl.render.frame.RenderAheadManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.taumc.celeritas.CeleritasVintage;
import org.taumc.celeritas.core.StateMemoryInstaller;
import org.taumc.celeritas.core.VulkanLaunch;

@Mixin(Minecraft.class)
public class MinecraftMixin {
    @Unique
    private static final boolean celeritas$CHECK_ERRORS = Boolean.getBoolean("celeritas.checkGlErrors");

    @Unique
    private final RenderAheadManager celeritas$renderAheadManager = new RenderAheadManager();

    @Inject(method = "init", at = @At("RETURN"))
    private void rememberState(CallbackInfo ci) {
        StateMemoryInstaller.start();
    }

    @Inject(method = "checkGLError", at = @At("HEAD"), cancellable = true)
    private void skipErrorCheck(String message, CallbackInfo ci) {
        if (!celeritas$CHECK_ERRORS) ci.cancel();
    }

    @Inject(method = "runTick", at = @At("HEAD"))
    private void preRender(CallbackInfo ci) {
        celeritas$renderAheadManager.startFrame(CeleritasVintage.options().advanced.cpuRenderAheadLimit);
    }

    @Inject(method = "runTick", at = @At("RETURN"))
    private void postRender(CallbackInfo ci) {
        celeritas$renderAheadManager.endFrame();
    }

    @Inject(method = "runGameLoop", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;updateDisplay()V"))
    private void beforeDisplay(CallbackInfo ci) {
        VulkanLaunch.anotherFrameFollows(true);
    }

    @Inject(method = "runGameLoop", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;updateDisplay()V", shift = At.Shift.AFTER))
    private void afterDisplay(CallbackInfo ci) {
        VulkanLaunch.anotherFrameFollows(false);
    }
}
