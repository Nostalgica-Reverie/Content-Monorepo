package net.nostalgica.keytrace.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.nostalgica.keytrace.KeyTrace;
import net.nostalgica.keytrace.KeyTraceMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyMapping.class)
abstract class KeyMappingMixin implements KeyTraceMapping {
    @Shadow protected InputConstants.Key key;
    @Shadow private boolean isDown;

    @Shadow public abstract String getName();

    @Override
    public InputConstants.Key keytrace$key() {
        return this.key;
    }

    @Inject(method = "setDown", at = @At("HEAD"))
    private void keytrace$setDown(boolean down, CallbackInfo ci) {
        if (down != this.isDown && this.key.getType() == InputConstants.Type.KEYSYM) {
            KeyTrace.record("binding " + this.getName() + " key=" + this.key.getValue() + " -> " + (down ? "DOWN" : "up") + "  by " + KeyTrace.caller());
        }
    }

    @Inject(method = "setAll", at = @At("HEAD"))
    private static void keytrace$setAll(CallbackInfo ci) {
        KeyTrace.record("KeyMapping.setAll (re-reads glfwGetKey)  by " + KeyTrace.caller());
    }

    @Inject(method = "releaseAll", at = @At("HEAD"))
    private static void keytrace$releaseAll(CallbackInfo ci) {
        KeyTrace.record("KeyMapping.releaseAll  by " + KeyTrace.caller());
    }
}
