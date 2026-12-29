package org.taumc.celeritas.mixin.features.world.chunks;

import net.minecraft.server.management.PlayerChunkMapEntry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(PlayerChunkMapEntry.class)
public interface PlayerChunkMapEntryAccessor {
    /** Whether the chunk is on its way from the disk. */
    @Accessor(value = "loading", remap = false)
    boolean celeritas$isLoading();
}
