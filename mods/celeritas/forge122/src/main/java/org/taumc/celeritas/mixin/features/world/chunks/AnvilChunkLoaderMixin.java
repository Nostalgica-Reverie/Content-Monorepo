package org.taumc.celeritas.mixin.features.world.chunks;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.chunk.storage.AnvilChunkLoader;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Map;
import java.util.Set;

/**
 * The game forgets a chunk before it is on the disk. A load in that moment reads the old chunk, and a save in that
 * moment is lost. Here a chunk stays pending until it is written.
 */
@Mixin(AnvilChunkLoader.class)
public class AnvilChunkLoaderMixin {
    @Shadow
    @Final
    private Map<ChunkPos, NBTTagCompound> chunksToSave;
    @Unique
    private final Object celeritas$writeLock = new Object();

    /** The server thread writes too when it flushes. */
    @WrapMethod(method = "writeNextIO")
    private boolean writeOneAtATime(Operation<Boolean> original) {
        synchronized (celeritas$writeLock) {
            return original.call();
        }
    }

    @WrapOperation(method = "addChunkToPending", at = @At(value = "INVOKE", target = "Ljava/util/Set;contains(Ljava/lang/Object;)Z"))
    private boolean keepSaveDuringWrite(Set<ChunkPos> beingSaved, Object pos, Operation<Boolean> original) {
        return false;
    }

    @WrapOperation(method = "writeNextIO", at = @At(value = "INVOKE", target = "Ljava/util/Map;remove(Ljava/lang/Object;)Ljava/lang/Object;"))
    private Object keepUntilWritten(Map<ChunkPos, NBTTagCompound> pending, Object pos, Operation<Object> original) {
        return pending.get(pos);
    }

    @WrapOperation(method = "writeNextIO", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/chunk/storage/AnvilChunkLoader;writeChunkData(Lnet/minecraft/util/math/ChunkPos;Lnet/minecraft/nbt/NBTTagCompound;)V"))
    private void writeThenForget(AnvilChunkLoader loader, ChunkPos pos, NBTTagCompound chunk, Operation<Void> original) {
        try {
            original.call(loader, pos, chunk);
        } finally {
            chunksToSave.computeIfPresent(pos, (key, newest) -> newest == chunk ? null : newest);
        }
    }

    /** The loaded chunk keeps the arrays of its data, which may still be on the way to the disk. */
    @WrapOperation(method = "loadChunk__Async", at = @At(value = "INVOKE", target = "Ljava/util/Map;get(Ljava/lang/Object;)Ljava/lang/Object;"), remap = false)
    private Object copyPending(Map<ChunkPos, NBTTagCompound> pending, Object pos, Operation<Object> original) {
        NBTTagCompound chunk = (NBTTagCompound) original.call(pending, pos);
        return chunk == null ? null : chunk.copy();
    }
}
