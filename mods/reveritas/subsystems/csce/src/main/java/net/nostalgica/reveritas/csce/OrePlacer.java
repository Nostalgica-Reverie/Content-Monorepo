package net.nostalgica.reveritas.csce;

import com.google.common.base.Predicate;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Random;
import net.minecraft.block.Block;
import net.minecraft.block.BlockNetherrack;
import net.minecraft.block.BlockObserver;
import net.minecraft.block.BlockStone;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.BitArray;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.chunk.BlockStatePaletteRegistry;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.IBlockStatePalette;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import net.nostalgica.reveritas.mixin.Ores_BlockStateContainer;
import net.nostalgica.reveritas.mixin.Ores_World;

public final class OrePlacer {
    private static final int OPAQUE = 255;
    private static final EnumFacing[] FACINGS = EnumFacing.values();
    private static final Class<?>[] ON_ADDED = {World.class, BlockPos.class, IBlockState.class};

    private final World world;
    private final Chunk[] chunks = new Chunk[4];
    private final Section[] sections = new Section[64];
    private final Map<Block, Boolean> observers = new IdentityHashMap<>();
    private final Map<Block, Boolean> reactToAdding = new IdentityHashMap<>();
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

    private boolean busy;
    private int round;
    private Section current;

    private IBlockState ore;
    private Predicate<IBlockState> target;
    private boolean vanillaTarget;
    private boolean oreIsPlain;
    private boolean oreReacts;
    private boolean oreObserves;

    private long[] visited = new long[512];
    private double[] squaresZ = new double[16];
    private boolean skipsVisited;
    private int visitedRows;
    private int originX, originY, originZ;
    private int height;

    public OrePlacer(World world) {
        this.world = world;
        for (int i = 0; i < sections.length; i++) sections[i] = new Section();
    }

    public boolean isBusy() {
        return busy;
    }

    public void place(Random random, BlockPos position, IBlockState ore, int size, Predicate<IBlockState> target) {
        busy = true;
        try {
            begin(position, ore, target);
            placeBalls(random, position, Math.max(0, size));
        } finally {
            busy = false;
        }
    }

    private void begin(BlockPos position, IBlockState ore, Predicate<IBlockState> target) {
        this.ore = ore;
        this.target = target;
        Block block = ore.getBlock();
        vanillaTarget = isVanilla(target);
        oreIsPlain = !world.captureBlockSnapshots && !((Ores_World) world).reveritas$updatesAreImmediate()
            && !block.hasTileEntity(ore) && !block.getTickRandomly() && ore.getMaterial().blocksMovement()
            && ore.getLightOpacity(world, position) == OPAQUE && ore.getLightValue(world, position) == 0;
        oreReacts = reactToAdding.computeIfAbsent(block, OrePlacer::reactsToAdding);
        oreObserves = observes(block);
        forgetSections();
    }

    private void placeBalls(Random random, BlockPos position, int size) {
        float angle = random.nextFloat() * (float) Math.PI;
        float shiftX = MathHelper.sin(angle) * size / 8, shiftZ = MathHelper.cos(angle) * size / 8;
        double startX = position.getX() + 8 + shiftX, endX = position.getX() + 8 - shiftX;
        double startZ = position.getZ() + 8 + shiftZ, endZ = position.getZ() + 8 - shiftZ;
        double startY = position.getY() + random.nextInt(3) - 2, endY = position.getY() + random.nextInt(3) - 2;
        beginVisits(size, startX, endX, startY, endY, startZ, endZ);
        for (int i = 0; i < size; i++) {
            float progress = (float) i / size;
            double spread = random.nextDouble() * size / 16;
            double radius = ((MathHelper.sin((float) Math.PI * progress) + 1) * spread + 1) / 2;
            placeBall(startX + (endX - startX) * progress, startY + (endY - startY) * progress, startZ + (endZ - startZ) * progress, radius);
        }
    }

    private void beginVisits(int size, double startX, double endX, double startY, double endY, double startZ, double endZ) {
        int reach = size / 16 + 2;
        originX = MathHelper.floor(Math.min(startX, endX)) - reach;
        originY = MathHelper.floor(Math.min(startY, endY)) - reach;
        originZ = MathHelper.floor(Math.min(startZ, endZ)) - reach;
        int width = MathHelper.floor(Math.max(startX, endX)) + reach - originX + 1;
        int depth = MathHelper.floor(Math.max(startZ, endZ)) + reach - originZ + 1;
        height = MathHelper.floor(Math.max(startY, endY)) + reach - originY + 1;
        skipsVisited = vanillaTarget && depth <= 64;
        visitedRows = width * height;
        if (visitedRows > visited.length) visited = new long[visitedRows];
        else Arrays.fill(visited, 0, visitedRows, 0);
        if (reach * 2 + 1 > squaresZ.length) squaresZ = new double[reach * 2 + 1];
    }

    private void placeBall(double centerX, double centerY, double centerZ, double radius) {
        int minY = Math.max(0, MathHelper.floor(centerY - radius)), maxY = Math.min(255, MathHelper.floor(centerY + radius));
        int minZ = MathHelper.floor(centerZ - radius), lengthZ = MathHelper.floor(centerZ + radius) - minZ + 1;
        for (int i = 0; i < lengthZ; i++) {
            double offsetZ = (minZ + i + 0.5 - centerZ) / radius;
            squaresZ[i] = offsetZ * offsetZ;
        }
        for (int x = MathHelper.floor(centerX - radius), maxX = MathHelper.floor(centerX + radius); x <= maxX; x++) {
            double offsetX = (x + 0.5 - centerX) / radius;
            double squareX = offsetX * offsetX;
            if (!(squareX < 1)) continue;
            for (int y = minY; y <= maxY; y++) {
                double offsetY = (y + 0.5 - centerY) / radius;
                double squareXY = squareX + offsetY * offsetY;
                if (!(squareXY < 1)) continue;
                if (skipsVisited) {
                    placeNewInRow(x, y, minZ, lengthZ, squareXY);
                    continue;
                }
                for (int i = 0; i < lengthZ; i++) {
                    if (squareXY + squaresZ[i] < 1) replace(x, y, minZ + i);
                }
            }
        }
    }

    private void placeNewInRow(int x, int y, int minZ, int lengthZ, double squareXY) {
        long blocks = 0;
        for (int i = 0; i < lengthZ; i++) {
            if (squareXY + squaresZ[i] < 1) blocks |= 1L << i;
        }
        int row = (x - originX) * height + y - originY;
        blocks = blocks << minZ - originZ & ~visited[row];
        visited[row] |= blocks;
        for (; blocks != 0; blocks &= blocks - 1) replace(x, y, originZ + Long.numberOfTrailingZeros(blocks));
    }

    private void replace(int x, int y, int z) {
        Section section = section(x >> 4, y >> 4, z >> 4);
        if (section.storage == null) {
            IBlockState air = Blocks.AIR.getDefaultState();
            if (air != ore && isReplaceable(air, x, y, z)) placeSlowly(x, y, z);
            return;
        }
        int index = (y & 15) << 8 | (z & 15) << 4 | x & 15;
        int id = section.storage.getAt(index);
        long bit = id < 64 ? 1L << id : 0;
        if ((section.kept & bit) != 0) return;
        if ((section.replaced & bit) == 0 && !examine(section, id, bit, x, y, z)) return;
        // The Nether has no height map until blocks are placed the normal way.
        if (y >= section.chunk.getHeightValue(x & 15, z & 15)) {
            placeSlowly(x, y, z);
            return;
        }
        IBlockState replaced = section.chunk.isPopulated() ? section.palette.getBlockState(id) : null;
        section.put(index, ore);
        section.chunk.markDirty();
        if (oreReacts || replaced != null) announce(new BlockPos(x, y, z), replaced);
        notifyObservers(section, x, y, z);
    }

    private boolean examine(Section section, int id, long bit, int x, int y, int z) {
        IBlockState state = section.palette.getBlockState(id);
        if (state == null) state = Blocks.AIR.getDefaultState();
        if (state == ore) {
            section.kept |= bit;
            return false;
        }
        boolean lasting = vanillaTarget && isVanilla(state.getBlock());
        if (!isReplaceable(state, x, y, z)) {
            if (lasting) section.kept |= bit;
            return false;
        }
        if (!oreIsPlain || !isPlain(state, x, y, z)) {
            placeSlowly(x, y, z);
            return false;
        }
        if (lasting) section.replaced |= bit;
        return true;
    }

    private boolean isReplaceable(IBlockState state, int x, int y, int z) {
        return state.getBlock().isReplaceableOreGen(state, world, cursor.setPos(x, y, z), target);
    }

    private boolean isPlain(IBlockState state, int x, int y, int z) {
        Class<?> type = state.getBlock().getClass();
        cursor.setPos(x, y, z);
        return (type == BlockStone.class || type == BlockNetherrack.class)
            && state.getLightOpacity(world, cursor) == OPAQUE && state.getLightValue(world, cursor) == 0;
    }

    private void placeSlowly(int x, int y, int z) {
        world.setBlockState(new BlockPos(x, y, z), ore, 2);
        forgetSections();
    }

    private void announce(BlockPos pos, IBlockState replaced) {
        if (oreReacts) {
            ore.getBlock().onBlockAdded(world, pos, ore);
            if (!isVanilla(ore.getBlock())) forgetSections();
        }
        if (replaced != null) world.notifyBlockUpdate(pos, replaced, ore, 2);
    }

    private void notifyObservers(Section section, int x, int y, int z) {
        boolean inside = (x + 1 & 15) > 1 && (y + 1 & 15) > 1 && (z + 1 & 15) > 1;
        if (inside && isQuiet(section)) return;
        for (EnumFacing facing : FACINGS) {
            int nextX = x + facing.getXOffset(), nextY = y + facing.getYOffset(), nextZ = z + facing.getZOffset();
            if (nextY < 0 || nextY > 255) continue;
            Section next = section(nextX >> 4, nextY >> 4, nextZ >> 4);
            if (isQuiet(next) || !observes(next.get(nextX, nextY, nextZ).getBlock())) continue;
            world.observedNeighborChanged(new BlockPos(nextX, nextY, nextZ), ore.getBlock(), new BlockPos(x, y, z));
            forgetSections();
        }
    }

    private boolean isQuiet(Section section) {
        if (section.storage == null) return true;
        if (oreObserves) return false;
        if (!section.listened) {
            section.listened = true;
            section.quiet = hasNoObservers(section.palette);
        }
        return section.quiet;
    }

    private boolean hasNoObservers(IBlockStatePalette palette) {
        if (palette instanceof BlockStatePaletteRegistry) return false;
        IBlockState state;
        for (int id = 0; id < 256 && (state = palette.getBlockState(id)) != null; id++) {
            if (observes(state.getBlock())) return false;
        }
        return true;
    }

    private boolean observes(Block block) {
        Boolean known = observers.get(block);
        if (known == null) observers.put(block, known = block instanceof BlockObserver || !isVanilla(block));
        return known;
    }

    private static boolean reactsToAdding(Block block) {
        for (Class<?> type = block.getClass(); type != Block.class; type = type.getSuperclass()) {
            for (Method method : type.getDeclaredMethods()) {
                if (Arrays.equals(method.getParameterTypes(), ON_ADDED)) return true;
            }
        }
        return false;
    }

    private static boolean isVanilla(Object object) {
        return object.getClass().getName().startsWith("net.minecraft.");
    }

    private void forgetSections() {
        round++;
        current = null;
    }

    private Section section(int x, int y, int z) {
        Section section = current;
        if (section != null && section.y == y && section.x == x && section.z == z) return section;
        section = sections[(x & 1) << 5 | (z & 1) << 4 | y];
        if (section.round != round || section.x != x || section.z != z) {
            Chunk chunk = chunk(x, z);
            section.open(chunk, x, y, z, round);
        }
        return current = section;
    }

    private Chunk chunk(int x, int z) {
        int index = (x & 1) << 1 | z & 1;
        Chunk chunk = chunks[index];
        if (chunk != null && chunk.x == x && chunk.z == z && chunk.isLoaded() && !chunk.unloadQueued) return chunk;
        chunk = world.getChunk(x, z);
        forgetSections();
        Arrays.fill(visited, 0, visitedRows, 0);
        return chunks[index] = chunk;
    }

    private static final class Section {
        private int x, y, z;
        private int round;
        private Chunk chunk;
        private Ores_BlockStateContainer blocks;
        private IBlockStatePalette palette;
        private BitArray storage;
        private long kept;
        private long replaced;
        private int oreId;
        private boolean listened;
        private boolean quiet;

        private void open(Chunk chunk, int x, int y, int z, int round) {
            this.chunk = chunk;
            this.x = x;
            this.y = y;
            this.z = z;
            this.round = round;
            listened = false;
            ExtendedBlockStorage section = chunk.getBlockStorageArray()[y];
            if (section == Chunk.NULL_BLOCK_STORAGE) {
                blocks = null;
                palette = null;
                storage = null;
                return;
            }
            blocks = (Ores_BlockStateContainer) section.getData();
            readPalette();
        }

        private void readPalette() {
            palette = blocks.reveritas$getPalette();
            storage = blocks.reveritas$getStorage();
            kept = replaced = 0;
            oreId = -1;
        }

        private void put(int index, IBlockState ore) {
            int id = oreId;
            if (id < 0) {
                id = palette.idFor(ore);
                if (blocks.reveritas$getPalette() != palette) readPalette();
                oreId = id;
            }
            storage.setAt(index, id);
        }

        private IBlockState get(int x, int y, int z) {
            IBlockState state = palette.getBlockState(storage.getAt((y & 15) << 8 | (z & 15) << 4 | x & 15));
            return state == null ? Blocks.AIR.getDefaultState() : state;
        }
    }
}
