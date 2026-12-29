package org.taumc.celeritas.mixin.features.world.chunks;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.util.ObjectIntIdentityMap;
import net.minecraft.world.chunk.ChunkPrimer;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.taumc.celeritas.impl.world.chunks.SectionFiller;

@Mixin(ChunkPrimer.class)
public class ChunkPrimerMixin implements SectionFiller.Ready {
    @Unique
    private static final int CELERITAS$KNOWN = 8;
    @Unique
    private final Object[] celeritas$states = new Object[CELERITAS$KNOWN];
    @Unique
    private final int[] celeritas$ids = new int[CELERITAS$KNOWN];
    @Unique
    private int celeritas$next;
    @Unique
    private ExtendedBlockStorage[] celeritas$sections;

    @Override
    public void celeritas$setSections(ExtendedBlockStorage[] sections) {
        celeritas$sections = sections;
    }

    @Override
    public ExtendedBlockStorage[] celeritas$sections() {
        return celeritas$sections;
    }

    /** A generator uses few different blocks in a chunk. */
    @WrapOperation(method = "setBlockState", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/ObjectIntIdentityMap;get(Ljava/lang/Object;)I"), require = 0)
    private int rememberIds(ObjectIntIdentityMap<?> map, Object state, Operation<Integer> original) {
        for (int i = 0; i < CELERITAS$KNOWN; i++) {
            if (celeritas$states[i] == state) return celeritas$ids[i];
        }
        int slot = celeritas$next++ % CELERITAS$KNOWN;
        celeritas$states[slot] = state;
        return celeritas$ids[slot] = original.call(map, state);
    }
}
