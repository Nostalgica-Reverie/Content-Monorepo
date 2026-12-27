package org.taumc.celeritas.mixin.features.world;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.multiplayer.WorldClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;

@Mixin(WorldClient.class)
public class WorldClientMixin {
    @WrapOperation(
            method = "removeAllEntities",
            at = @At(value = "INVOKE", target = "Ljava/util/List;removeAll(Ljava/util/Collection;)Z")
    )
    private boolean removeUnloadedEntities(List<?> entities, Collection<?> unloaded, Operation<Boolean> original) {
        return !unloaded.isEmpty() && original.call(entities, new HashSet<>(unloaded));
    }
}
