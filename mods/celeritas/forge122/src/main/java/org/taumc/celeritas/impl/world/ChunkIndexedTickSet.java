package org.taumc.celeritas.impl.world;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.NextTickListEntry;
import net.minecraft.world.gen.structure.StructureBoundingBox;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.TreeSet;

/**
 * Pending block ticks in vanilla's order, also indexed by chunk.
 *
 * @author rdh (original in Sarcio)
 */
public class ChunkIndexedTickSet extends TreeSet<NextTickListEntry> {
    private final Long2ObjectMap<List<NextTickListEntry>> byChunk = new Long2ObjectOpenHashMap<>();

    @Override
    public boolean add(NextTickListEntry tick) {
        if (!super.add(tick)) {
            return false;
        }
        long key = chunkKey(tick);
        List<NextTickListEntry> ticks = this.byChunk.get(key);
        if (ticks == null) {
            this.byChunk.put(key, ticks = new ArrayList<>(4));
        }
        ticks.add(tick);
        return true;
    }

    @Override
    public boolean remove(Object tick) {
        if (!super.remove(tick)) {
            return false;
        }
        this.unindex((NextTickListEntry) tick);
        return true;
    }

    @Override
    public NextTickListEntry pollFirst() {
        return this.unindexPolled(super.pollFirst());
    }

    @Override
    public NextTickListEntry pollLast() {
        return this.unindexPolled(super.pollLast());
    }

    @Override
    public void clear() {
        super.clear();
        this.byChunk.clear();
    }

    @Override
    public Iterator<NextTickListEntry> iterator() {
        Iterator<NextTickListEntry> ticks = super.iterator();
        return new TickIterator(ticks) {
            @Override
            void remove(NextTickListEntry tick) {
                ticks.remove();
                ChunkIndexedTickSet.this.unindex(tick);
            }
        };
    }

    public Iterator<NextTickListEntry> iterator(StructureBoundingBox bounds) {
        return new TickIterator(this.ticksIn(bounds).iterator()) {
            @Override
            void remove(NextTickListEntry tick) {
                ChunkIndexedTickSet.this.remove(tick);
            }
        };
    }

    private List<NextTickListEntry> ticksIn(StructureBoundingBox bounds) {
        List<NextTickListEntry> result = new ArrayList<>();
        for (int x = bounds.minX >> 4; x <= (bounds.maxX - 1) >> 4; x++) {
            for (int z = bounds.minZ >> 4; z <= (bounds.maxZ - 1) >> 4; z++) {
                List<NextTickListEntry> ticks = this.byChunk.get(ChunkPos.asLong(x, z));
                if (ticks != null) {
                    result.addAll(ticks);
                }
            }
        }
        result.sort(null);
        return result;
    }

    private NextTickListEntry unindexPolled(NextTickListEntry tick) {
        if (tick != null) {
            this.unindex(tick);
        }
        return tick;
    }

    private void unindex(NextTickListEntry tick) {
        long key = chunkKey(tick);
        List<NextTickListEntry> ticks = this.byChunk.get(key);
        // NextTickListEntry.equals ignores the time, so it can match a different tick.
        ticks.removeIf(other -> other.compareTo(tick) == 0);
        if (ticks.isEmpty()) {
            this.byChunk.remove(key);
        }
    }

    private static long chunkKey(NextTickListEntry tick) {
        return ChunkPos.asLong(tick.position.getX() >> 4, tick.position.getZ() >> 4);
    }

    private abstract static class TickIterator implements Iterator<NextTickListEntry> {
        private final Iterator<NextTickListEntry> ticks;
        private NextTickListEntry last;

        TickIterator(Iterator<NextTickListEntry> ticks) {
            this.ticks = ticks;
        }

        abstract void remove(NextTickListEntry tick);

        @Override
        public boolean hasNext() {
            return this.ticks.hasNext();
        }

        @Override
        public NextTickListEntry next() {
            return this.last = this.ticks.next();
        }

        @Override
        public void remove() {
            this.remove(this.last);
        }
    }
}
