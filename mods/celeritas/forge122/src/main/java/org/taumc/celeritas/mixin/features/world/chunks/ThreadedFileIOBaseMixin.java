package org.taumc.celeritas.mixin.features.world.chunks;

import net.minecraft.world.storage.ThreadedFileIOBase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(ThreadedFileIOBase.class)
public class ThreadedFileIOBaseMixin {
    /** The pause after each chunk kept saves in memory for many seconds. The thread has the lowest priority anyway. */
    @ModifyConstant(method = "processQueue", constant = @Constant(longValue = 10))
    private long pauseLess(long millis) {
        return 1;
    }
}
