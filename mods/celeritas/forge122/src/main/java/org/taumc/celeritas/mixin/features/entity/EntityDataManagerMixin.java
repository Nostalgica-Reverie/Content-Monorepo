package org.taumc.celeritas.mixin.features.entity;

import net.minecraft.entity.Entity;
import net.minecraft.network.datasync.DataParameter;
import net.minecraft.network.datasync.EntityDataManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.taumc.celeritas.impl.util.NoOpReadWriteLock;

import java.util.Map;
import java.util.concurrent.locks.ReadWriteLock;

@Mixin(EntityDataManager.class)
public class EntityDataManagerMixin {
    @Shadow
    @Final
    private Map<Integer, EntityDataManager.DataEntry<?>> entries;

    @Shadow
    @Final
    @Mutable
    private ReadWriteLock lock;

    @Unique
    private final EntityDataManager.DataEntry<?>[] celeritas$entriesById = new EntityDataManager.DataEntry<?>[32];

    /** Entries are only added while an entity is being constructed, before any other thread can see it. */
    @Inject(method = "<init>", at = @At("RETURN"))
    private void removeLock(Entity entity, CallbackInfo ci) {
        this.lock = NoOpReadWriteLock.INSTANCE;
    }

    @Inject(method = "setEntry", at = @At("RETURN"))
    private void indexEntry(DataParameter<?> key, Object value, CallbackInfo ci) {
        int id = key.getId();
        if (id < this.celeritas$entriesById.length) {
            this.celeritas$entriesById[id] = this.entries.get(id);
        }
    }

    /**
     * @author rdh
     * @reason look up entries in an array instead of a locked, boxed map
     */
    @Overwrite
    @SuppressWarnings("unchecked")
    private <T> EntityDataManager.DataEntry<T> getEntry(DataParameter<T> key) {
        int id = key.getId();
        return (EntityDataManager.DataEntry<T>) (id < this.celeritas$entriesById.length ? this.celeritas$entriesById[id] : this.entries.get(id));
    }
}
