package net.nostalgica.reveritas.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import java.util.Random;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderEnd;
import net.minecraft.world.chunk.ChunkPrimer;
import net.minecraft.world.gen.ChunkGeneratorEnd;
import net.minecraft.world.gen.NoiseGeneratorOctaves;
import net.minecraft.world.gen.NoiseGeneratorSimplex;
import net.minecraft.world.gen.structure.MapGenEndCity;
import net.nostalgica.reveritas.csce.Shaping;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.taumc.celeritas.impl.world.chunks.PlainRandom;
import org.taumc.celeritas.impl.world.chunks.Terrain;
import org.taumc.celeritas.impl.world.chunks.TerrainSource;
import org.taumc.celeritas.impl.world.chunks.TerrainWorkers;

@Mixin(ChunkGeneratorEnd.class)
public abstract class End_ChunkGeneratorEnd implements TerrainSource {
    @Shadow
    @Final
    private Random rand;
    @Shadow
    private NoiseGeneratorOctaves lperlinNoise1;
    @Shadow
    private NoiseGeneratorOctaves lperlinNoise2;
    @Shadow
    private NoiseGeneratorOctaves perlinNoise1;
    @Shadow
    public NoiseGeneratorOctaves noiseGen5;
    @Shadow
    public NoiseGeneratorOctaves noiseGen6;
    @Shadow
    @Final
    private World world;
    @Shadow
    @Final
    private boolean mapFeaturesEnabled;
    @Shadow
    @Final
    private BlockPos spawnPoint;
    @Shadow
    private MapGenEndCity endCityGen;
    @Shadow
    private NoiseGeneratorSimplex islandNoise;
    @Unique
    private TerrainWorkers reveritas$workers;
    @Unique
    private boolean reveritas$askedForWorkers;

    @Shadow
    public abstract void setBlocksInChunk(int x, int z, ChunkPrimer primer);

    @Shadow
    public abstract void buildSurfaces(ChunkPrimer primer);

    @Override
    public TerrainWorkers celeritas$workers() {
        if (!reveritas$askedForWorkers) {
            reveritas$askedForWorkers = true;
            if (reveritas$isVanilla()) {
                reveritas$workers = TerrainWorkers.create(world, () -> (TerrainSource) new ChunkGeneratorEnd(world, mapFeaturesEnabled, world.getSeed(), spawnPoint));
            }
        }
        return reveritas$workers;
    }

    @Unique
    private boolean reveritas$isVanilla() {
        return ((Object) this).getClass() == ChunkGeneratorEnd.class && world.provider.getClass() == WorldProviderEnd.class
            && rand instanceof PlainRandom
            && endCityGen.getClass() == MapGenEndCity.class && islandNoise.getClass() == NoiseGeneratorSimplex.class
            && Shaping.areVanilla(lperlinNoise1, lperlinNoise2, perlinNoise1, noiseGen5, noiseGen6)
            && Shaping.isUndisturbed((ChunkGeneratorEnd) (Object) this, world);
    }

    @Override
    public Terrain celeritas$shape(int x, int z) {
        rand.setSeed(x * 341873128712L + z * 132897987541L);
        ChunkPrimer blocks = new ChunkPrimer();
        setBlocksInChunk(x, z, blocks);
        buildSurfaces(blocks);
        return Shaping.finish(blocks, (PlainRandom) rand, world);
    }

    @ModifyExpressionValue(method = "generateChunk", at = @At(value = "NEW", target = "()Lnet/minecraft/world/chunk/ChunkPrimer;"))
    private ChunkPrimer reveritas$takeTerrain(ChunkPrimer empty, @Local(argsOnly = true, ordinal = 0) int x, @Local(argsOnly = true, ordinal = 1) int z, @Share("terrain") LocalRef<Terrain> terrain) {
        if (reveritas$workers == null) return empty;
        Terrain ready = reveritas$workers.take(x, z);
        if (ready == null) return empty;
        terrain.set(ready);
        ((PlainRandom) rand).continueFrom(ready.randomState);
        return ready.blocks;
    }

    @WrapOperation(method = "generateChunk", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/gen/ChunkGeneratorEnd;setBlocksInChunk(IILnet/minecraft/world/chunk/ChunkPrimer;)V"))
    private void reveritas$skipShape(ChunkGeneratorEnd generator, int x, int z, ChunkPrimer blocks, Operation<Void> original, @Share("terrain") LocalRef<Terrain> terrain) {
        if (terrain.get() == null) original.call(generator, x, z, blocks);
    }

    @WrapOperation(method = "generateChunk", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/gen/ChunkGeneratorEnd;buildSurfaces(Lnet/minecraft/world/chunk/ChunkPrimer;)V"))
    private void reveritas$skipSurface(ChunkGeneratorEnd generator, ChunkPrimer blocks, Operation<Void> original, @Share("terrain") LocalRef<Terrain> terrain) {
        if (terrain.get() == null) original.call(generator, blocks);
    }
}
