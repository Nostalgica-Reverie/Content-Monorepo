package org.taumc.celeritas.mixin.features.world.chunks;

import net.minecraft.server.management.PlayerChunkMap;
import net.minecraft.server.management.PlayerChunkMapEntry;
import net.minecraft.world.WorldServer;
import net.minecraft.world.gen.IChunkGenerator;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.taumc.celeritas.impl.world.chunks.TerrainSource;
import org.taumc.celeritas.impl.world.chunks.TerrainWorkers;

import java.util.List;

@Mixin(PlayerChunkMap.class)
public class PlayerChunkMapMixin {
    @Shadow
    @Final
    private WorldServer world;
    @Shadow
    @Final
    private List<PlayerChunkMapEntry> entriesWithoutChunks;

    @Inject(method = "tick", at = @At("HEAD"))
    private void prepareTerrain(CallbackInfo ci) {
        if (entriesWithoutChunks.isEmpty()) return;
        IChunkGenerator generator = world.getChunkProvider().chunkGenerator;
        TerrainWorkers workers = generator instanceof TerrainSource ? ((TerrainSource) generator).celeritas$workers() : null;
        if (workers == null) return;
        workers.nextTick();
        int left = TerrainWorkers.AHEAD;
        for (PlayerChunkMapEntry entry : entriesWithoutChunks) {
            if (entry.getChunk() != null || ((PlayerChunkMapEntryAccessor) entry).celeritas$isLoading()) continue;
            workers.want(entry.getPos().x, entry.getPos().z);
            if (--left == 0) return;
        }
    }
}
