package org.taumc.celeritas.mixin.features.world;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;

@Mixin(World.class)
public class WorldMixin {
    /** {@link WorldClient} counts every chunk as loaded here, so scanning the 5x5 chunks around each entity is wasted. */
    @WrapOperation(
            method = "updateEntityWithOptionalForce",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/World;isAreaLoaded(IIIIIIZ)Z")
    )
    private boolean skipAreaCheckOnClient(World world, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, boolean allowEmpty, Operation<Boolean> original) {
        return world instanceof WorldClient || original.call(world, minX, minY, minZ, maxX, maxY, maxZ, allowEmpty);
    }

    @WrapOperation(
            method = "updateEntities",
            at = @At(value = "INVOKE", target = "Ljava/util/List;removeAll(Ljava/util/Collection;)Z", ordinal = 0)
    )
    private boolean removeUnloadedEntities(List<?> entities, Collection<?> unloaded, Operation<Boolean> original) {
        return !unloaded.isEmpty() && original.call(entities, new HashSet<>(unloaded));
    }
}
