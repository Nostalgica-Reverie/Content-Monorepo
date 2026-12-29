package org.taumc.celeritas.impl.world.chunks;

import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.ChunkPrimer;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;

/** Implemented by chunk sections, to fill new ones without looking at what each block replaces. */
public interface SectionFiller {
    /** Sets a block that is not air at a position that is still empty. */
    void celeritas$fill(int x, int y, int z, IBlockState state, boolean ticksRandomly);

    /** Puts the generated blocks into empty sections, in the order of the game, which gives the same palettes. */
    static void fill(ExtendedBlockStorage[] sections, ChunkPrimer primer, boolean skyLight) {
        ExtendedBlockStorage[] ready = ((Ready) primer).celeritas$sections();
        if (ready != null) {
            System.arraycopy(ready, 0, sections, 0, ready.length);
            return;
        }
        IBlockState last = null;
        boolean air = false, ticksRandomly = false;
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                for (int y = 0; y < 256; y++) {
                    IBlockState state = primer.getBlockState(x, y, z);
                    if (state != last) {
                        last = state;
                        air = state.getMaterial() == Material.AIR;
                        ticksRandomly = state.getBlock().getTickRandomly();
                    }
                    if (air) continue;
                    ExtendedBlockStorage section = sections[y >> 4];
                    if (section == Chunk.NULL_BLOCK_STORAGE) sections[y >> 4] = section = new ExtendedBlockStorage(y & ~15, skyLight);
                    ((SectionFiller) section).celeritas$fill(x, y & 15, z, state, ticksRandomly);
                }
            }
        }
    }

    /** Implemented by the generated blocks, which a worker may already have put into sections. Nothing may change them afterwards. */
    interface Ready {
        void celeritas$setSections(ExtendedBlockStorage[] sections);

        ExtendedBlockStorage[] celeritas$sections();
    }
}
