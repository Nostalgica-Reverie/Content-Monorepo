package net.nostalgica.keytrace.mixin;

import java.util.concurrent.atomic.AtomicInteger;

import net.nostalgica.keytrace.KeyTrace;
import org.spongepowered.asm.mixin.Dynamic;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "me.decce.ixeris.core.glfw.callback_dispatcher.KeyCallbackDispatcher", remap = false)
abstract class IxerisKeyDispatcherMixin {
    @Shadow(remap = false) @Final private long window;
    @Shadow(remap = false) @Final private AtomicInteger suppressCallbacks;
    @Shadow(remap = false) public org.lwjgl.glfw.GLFWKeyCallbackI effectiveLastCallback;

    @Dynamic
    @Inject(method = "onCallback", at = @At("HEAD"), remap = false, require = 0)
    private void keytrace$onCallback(long window, int key, int scancode, int action, int mods, CallbackInfo ci) {
        String extra = "";
        if (window != this.window) {
            extra += " OTHER-WINDOW";
        }
        if (this.suppressCallbacks.get() > 0) {
            extra += " SUPPRESSED(" + this.suppressCallbacks.get() + ")";
        }
        if (this.effectiveLastCallback == null) {
            extra += " NO-GAME-CALLBACK";
        }
        KeyTrace.polled(key, action, extra);
    }
}
