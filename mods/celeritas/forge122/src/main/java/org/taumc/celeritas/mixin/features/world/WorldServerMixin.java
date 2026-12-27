package org.taumc.celeritas.mixin.features.world;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.NextTickListEntry;
import net.minecraft.world.WorldServer;
import net.minecraft.world.gen.structure.StructureBoundingBox;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.taumc.celeritas.impl.world.ChunkIndexedTickSet;

import java.util.Iterator;
import java.util.TreeSet;

@Mixin(WorldServer.class)
public class WorldServerMixin {
    @ModifyExpressionValue(method = "<init>", at = @At(value = "NEW", target = "java/util/TreeSet"))
    private TreeSet<NextTickListEntry> indexTicksByChunk(TreeSet<NextTickListEntry> ticks) {
        return new ChunkIndexedTickSet();
    }

    @WrapOperation(
            method = "getPendingBlockUpdates(Lnet/minecraft/world/gen/structure/StructureBoundingBox;Z)Ljava/util/List;",
            at = @At(value = "INVOKE", target = "Ljava/util/TreeSet;iterator()Ljava/util/Iterator;")
    )
    private Iterator<NextTickListEntry> iterateTicksInBounds(TreeSet<NextTickListEntry> ticks, Operation<Iterator<NextTickListEntry>> original, StructureBoundingBox bounds) {
        return ticks instanceof ChunkIndexedTickSet ? ((ChunkIndexedTickSet) ticks).iterator(bounds) : original.call(ticks);
    }
}
