package org.taumc.celeritas.mixin.features.world.chunks;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.gen.ChunkProviderServer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.taumc.celeritas.impl.world.chunks.AutoSave;

import java.util.ArrayDeque;
import java.util.Deque;

@Mixin(ChunkProviderServer.class)
public abstract class ChunkProviderServerMixin {
    @Shadow
    @Final
    public Long2ObjectMap<Chunk> loadedChunks;
    @Shadow
    @Final
    public WorldServer world;
    @Unique
    private final Deque<Chunk> celeritas$toSave = new ArrayDeque<>();

    @Shadow
    protected abstract void saveChunkExtraData(Chunk chunk);

    @Shadow
    protected abstract void saveChunkData(Chunk chunk);

    /** The automatic save is spread over the next ticks. Any other save writes everything now, as in the game. */
    @Inject(method = "saveChunks", at = @At("HEAD"), cancellable = true)
    private void spreadAutoSave(boolean all, CallbackInfoReturnable<Boolean> cir) {
        if (!all) return;
        celeritas$toSave.clear();
        if (!AutoSave.running) return;
        celeritas$toSave.addAll(loadedChunks.values());
        cir.setReturnValue(true);
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void saveSomeChunks(CallbackInfoReturnable<Boolean> cir) {
        if (celeritas$toSave.isEmpty() || world.disableLevelSaving) return;
        long end = System.nanoTime() + AutoSave.TICK_NANOS;
        do {
            Chunk chunk = celeritas$toSave.remove();
            if (loadedChunks.get(ChunkPos.asLong(chunk.x, chunk.z)) != chunk) continue;
            saveChunkExtraData(chunk);
            if (chunk.needsSaving(true)) {
                saveChunkData(chunk);
                chunk.setModified(false);
            }
        } while (!celeritas$toSave.isEmpty() && System.nanoTime() < end);
    }
}
