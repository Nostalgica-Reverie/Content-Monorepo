package org.taumc.celeritas.mixin.features.world.chunks;

import net.minecraft.world.gen.layer.IntCache;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.taumc.celeritas.impl.world.chunks.WorkerThread;

@Mixin(IntCache.class)
public class IntCacheMixin {
    @Inject(method = "getIntCache", at = @At("HEAD"), cancellable = true)
    private static void useOwnArray(int size, CallbackInfoReturnable<int[]> cir) {
        Thread thread = Thread.currentThread();
        if (thread instanceof WorkerThread) cir.setReturnValue(((WorkerThread) thread).array(size));
    }

    @Inject(method = "resetIntCache", at = @At("HEAD"), cancellable = true)
    private static void releaseOwnArrays(CallbackInfo ci) {
        Thread thread = Thread.currentThread();
        if (!(thread instanceof WorkerThread)) return;
        ((WorkerThread) thread).releaseArrays();
        ci.cancel();
    }
}
