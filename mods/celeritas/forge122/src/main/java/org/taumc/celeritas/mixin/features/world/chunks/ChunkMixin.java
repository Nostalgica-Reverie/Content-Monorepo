package org.taumc.celeritas.mixin.features.world.chunks;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.ChunkPrimer;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.taumc.celeritas.impl.world.chunks.SectionFiller;

@Mixin(Chunk.class)
public class ChunkMixin {
    @Shadow
    @Final
    private ExtendedBlockStorage[] storageArrays;

    /** Fills the sections before the game's own loop, which then ends at once. */
    @ModifyExpressionValue(
            method = "<init>(Lnet/minecraft/world/World;Lnet/minecraft/world/chunk/ChunkPrimer;II)V",
            at = @At(value = "CONSTANT", args = "intValue=16", ordinal = 0)
    )
    private int fillSections(int end, World world, ChunkPrimer primer, int x, int z) {
        SectionFiller.fill(storageArrays, primer, world.provider.hasSkyLight());
        return 0;
    }
}
