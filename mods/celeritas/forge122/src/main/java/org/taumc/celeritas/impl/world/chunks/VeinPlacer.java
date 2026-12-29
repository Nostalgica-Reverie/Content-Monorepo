package org.taumc.celeritas.impl.world.chunks;

import com.google.common.base.Predicate;
import net.minecraft.block.Block;
import net.minecraft.block.BlockObserver;
import net.minecraft.block.BlockStone;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Random;

/**
 * Places one ore vein. An ore that replaces stone changes neither light nor height, so it goes straight into the chunk
 * section. Everything else takes the normal way through the world.
 */
public final class VeinPlacer {
    private static final int OPAQUE = 255;
    private static final EnumFacing[] FACINGS = EnumFacing.values();
    /** Only used by the server thread. */
    private static final Map<Block, Boolean> OBSERVERS = new IdentityHashMap<>();

    private final World world;
    private final IBlockState ore;
    private final Predicate<IBlockState> target;
    private final boolean targetIsStone;
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
    /** A vein reaches into four chunks at most. */
    private final Chunk[] chunks = new Chunk[4];
    private IBlockState naturalStone;
    private IBlockState simpleFrom;
    private boolean simple;
    private Block plainNeighbor;

    public VeinPlacer(World world, IBlockState ore, Predicate<IBlockState> target, boolean targetIsStone) {
        this.world = world;
        this.ore = ore;
        this.target = target;
        this.targetIsStone = targetIsStone;
    }

    /** The same shape, order and random numbers as the game's own loop. */
    public void place(Random random, BlockPos position, int size) {
        float angle = random.nextFloat() * (float) Math.PI;
        double startX = position.getX() + 8 + MathHelper.sin(angle) * size / 8, endX = position.getX() + 8 - MathHelper.sin(angle) * size / 8;
        double startZ = position.getZ() + 8 + MathHelper.cos(angle) * size / 8, endZ = position.getZ() + 8 - MathHelper.cos(angle) * size / 8;
        double startY = position.getY() + random.nextInt(3) - 2, endY = position.getY() + random.nextInt(3) - 2;
        for (int i = 0; i < size; i++) {
            float progress = (float) i / size;
            double centerX = startX + (endX - startX) * progress;
            double centerY = startY + (endY - startY) * progress;
            double centerZ = startZ + (endZ - startZ) * progress;
            double spread = random.nextDouble() * size / 16;
            double radius = ((MathHelper.sin((float) Math.PI * progress) + 1) * spread + 1) / 2;
            placeBall(centerX, centerY, centerZ, radius);
        }
    }

    private void placeBall(double centerX, double centerY, double centerZ, double radius) {
        int minY = MathHelper.floor(centerY - radius), maxY = MathHelper.floor(centerY + radius);
        int minZ = MathHelper.floor(centerZ - radius), maxZ = MathHelper.floor(centerZ + radius);
        for (int x = MathHelper.floor(centerX - radius), maxX = MathHelper.floor(centerX + radius); x <= maxX; x++) {
            double offsetX = (x + 0.5 - centerX) / radius;
            double squareX = offsetX * offsetX;
            if (!(squareX < 1)) continue;
            for (int y = minY; y <= maxY; y++) {
                double offsetY = (y + 0.5 - centerY) / radius;
                double squareXY = squareX + offsetY * offsetY;
                if (!(squareXY < 1)) continue;
                for (int z = minZ; z <= maxZ; z++) {
                    double offsetZ = (z + 0.5 - centerZ) / radius;
                    if (squareXY + offsetZ * offsetZ < 1) replace(x, y, z);
                }
            }
        }
    }

    private void replace(int x, int y, int z) {
        IBlockState state = read(x, y, z);
        if (state != naturalStone) {
            if (state == Blocks.AIR.getDefaultState() && targetIsStone) return;
            if (!state.getBlock().isReplaceableOreGen(state, world, cursor.setPos(x, y, z), target)) return;
            if (targetIsStone && state.getBlock() == Blocks.STONE) naturalStone = state;
        }
        if (state != ore) set(new BlockPos(x, y, z), state);
    }

    private IBlockState read(int x, int y, int z) {
        if (y < 0 || y >= 256) return Blocks.AIR.getDefaultState();
        ExtendedBlockStorage section = chunk(x >> 4, z >> 4).getBlockStorageArray()[y >> 4];
        return section == Chunk.NULL_BLOCK_STORAGE ? Blocks.AIR.getDefaultState() : section.get(x & 15, y & 15, z & 15);
    }

    private Chunk chunk(int x, int z) {
        int index = (x & 1) << 1 | z & 1;
        Chunk chunk = chunks[index];
        if (chunk == null || chunk.x != x || chunk.z != z) chunks[index] = chunk = world.getChunk(x, z);
        return chunk;
    }

    private void set(BlockPos pos, IBlockState replaced) {
        if (world.captureBlockSnapshots || !isSimple(pos, replaced)) {
            world.setBlockState(pos, ore, 2);
            return;
        }
        Chunk chunk = chunk(pos.getX() >> 4, pos.getZ() >> 4);
        chunk.getBlockStorageArray()[pos.getY() >> 4].set(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15, ore);
        chunk.markDirty();
        Block block = ore.getBlock();
        if (replaced.getBlock() != block) block.onBlockAdded(world, pos, ore);
        if (chunk.isPopulated()) world.notifyBlockUpdate(pos, replaced, ore, 2);
        notifyObservers(pos, block);
    }

    private boolean isSimple(BlockPos pos, IBlockState replaced) {
        if (replaced == simpleFrom) return simple;
        simpleFrom = replaced;
        return simple = replaced.getBlock().getClass() == BlockStone.class
            && !ore.getBlock().hasTileEntity(ore)
            && ore.getMaterial().blocksMovement()
            && replaced.getLightOpacity(world, pos) == OPAQUE && ore.getLightOpacity(world, pos) == OPAQUE
            && replaced.getLightValue(world, pos) == 0 && ore.getLightValue(world, pos) == 0;
    }

    private void notifyObservers(BlockPos pos, Block changed) {
        for (EnumFacing facing : FACINGS) {
            Block neighbor = read(pos.getX() + facing.getXOffset(), pos.getY() + facing.getYOffset(), pos.getZ() + facing.getZOffset()).getBlock();
            if (neighbor == plainNeighbor) continue;
            if (OBSERVERS.computeIfAbsent(neighbor, VeinPlacer::observes)) {
                world.observedNeighborChanged(pos.offset(facing), changed, pos);
            } else {
                plainNeighbor = neighbor;
            }
        }
    }

    /** Vanilla blocks other than the observer ignore the call. Blocks of mods get it to be sure. */
    private static boolean observes(Block block) {
        return block instanceof BlockObserver || !block.getClass().getName().startsWith("net.minecraft.");
    }
}
