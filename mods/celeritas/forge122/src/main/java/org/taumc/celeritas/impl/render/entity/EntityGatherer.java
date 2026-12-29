package org.taumc.celeritas.impl.render.entity;

import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.Entity;
import net.minecraft.util.ClassInheritanceMultiMap;
import net.minecraft.world.chunk.Chunk;
import org.taumc.celeritas.mixin.core.terrain.ChunkAccessor;
import org.taumc.celeritas.mixin.core.terrain.ChunkProviderClientAccessor;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public class EntityGatherer {
    public static final int NUM_PASSES = 2;

    private final List<Entity>[] entityLists;
    private final Consumer<Entity> addEntity;
    private final List<ClassInheritanceMultiMap<Entity>> filledLists = new ArrayList<>();
    private WeakReference<WorldClient> filledWorld = new WeakReference<>(null);
    private int filledChanges;

    @SuppressWarnings("unchecked")
    public EntityGatherer() {
        this.entityLists = new List[NUM_PASSES];
        for (int i = 0; i < NUM_PASSES; i++) {
            this.entityLists[i] = new ArrayList<>();
        }
        var entityLists = this.entityLists;
        this.addEntity = entity -> {
            for (int i = 0; i < NUM_PASSES; i++) {
                if (entity.shouldRenderInPass(i)) {
                    entityLists[i].add(entity);
                }
            }
        };
    }

    public void clear() {
        for (int i = 0; i < NUM_PASSES; i++) {
            entityLists[i].clear();
        }
    }

    public List<Entity>[] getLoadedEntityList(WorldClient world) {
        Consumer<Entity> addEntity = this.addEntity;
        // Iterate directly over chunk entity lists where possible - mods may create multipart entities that are not
        // added to the main loadedEntityList.
        if (world.getChunkProvider() instanceof ChunkProviderClientAccessor provider) {
            this.updateFilledLists(world, provider);
            for (ClassInheritanceMultiMap<Entity> map : this.filledLists) {
                map.forEach(addEntity);
            }
        } else {
            // Best we can do is the loaded entity list - this will miss some multipart entities
            world.loadedEntityList.forEach(addEntity);
        }
        return this.entityLists;
    }

    /** Visiting every loaded chunk is slow, and which of them hold entities rarely changes from one frame to the next. */
    private void updateFilledLists(WorldClient world, ChunkProviderClientAccessor provider) {
        // Read first, so a change while collecting leads to another update.
        int changes = EntityListChanges.count();
        if (this.filledWorld.get() == world && this.filledChanges == changes) {
            return;
        }
        this.filledLists.clear();
        for (Chunk chunk : provider.celeritas$getLoadedChunks().values()) {
            if (!((ChunkAccessor) chunk).celeritas$getHasEntities()) {
                continue;
            }
            for (ClassInheritanceMultiMap<Entity> map : chunk.getEntityLists()) {
                if (!map.isEmpty()) {
                    this.filledLists.add(map);
                }
            }
        }
        this.filledWorld = new WeakReference<>(world);
        this.filledChanges = changes;
    }
}
