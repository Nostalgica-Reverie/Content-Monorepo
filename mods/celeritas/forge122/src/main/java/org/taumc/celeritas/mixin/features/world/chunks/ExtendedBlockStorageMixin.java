package org.taumc.celeritas.mixin.features.world.chunks;

import net.minecraft.block.state.IBlockState;
import net.minecraft.world.chunk.BlockStateContainer;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.taumc.celeritas.impl.world.chunks.SectionFiller;

@Mixin(ExtendedBlockStorage.class)
public class ExtendedBlockStorageMixin implements SectionFiller {
    @Shadow
    private int blockRefCount;
    @Shadow
    private int tickRefCount;
    @Shadow
    @Final
    private BlockStateContainer data;

    @Override
    public void celeritas$fill(int x, int y, int z, IBlockState state, boolean ticksRandomly) {
        blockRefCount++;
        if (ticksRandomly) tickRefCount++;
        data.set(x, y, z, state);
    }
}
