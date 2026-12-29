package net.nostalgica.reveritas.mixin;

import net.minecraft.util.BitArray;
import net.minecraft.world.chunk.BlockStateContainer;
import net.minecraft.world.chunk.IBlockStatePalette;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(BlockStateContainer.class)
public interface Ores_BlockStateContainer {
    @Accessor("palette")
    IBlockStatePalette reveritas$getPalette();

    @Accessor("storage")
    BitArray reveritas$getStorage();
}
