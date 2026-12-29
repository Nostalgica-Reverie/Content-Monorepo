package net.nostalgica.reveritas.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import java.util.Random;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderHell;
import net.minecraft.world.chunk.ChunkPrimer;
import net.minecraft.world.gen.ChunkGeneratorHell;
import net.minecraft.world.gen.MapGenBase;
import net.minecraft.world.gen.MapGenCavesHell;
import net.minecraft.world.gen.NoiseGeneratorOctaves;
import net.minecraft.world.gen.structure.MapGenNetherBridge;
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

@Mixin(ChunkGeneratorHell.class)
public abstract class Nether_ChunkGeneratorHell implements TerrainSource {
    @Shadow
    @Final
    private World world;
    @Shadow
    @Final
    private boolean generateStructures;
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
    private NoiseGeneratorOctaves slowsandGravelNoiseGen;
    @Shadow
    private NoiseGeneratorOctaves netherrackExculsivityNoiseGen;
    @Shadow
    public NoiseGeneratorOctaves scaleNoise;
    @Shadow
    public NoiseGeneratorOctaves depthNoise;
    @Shadow
    private MapGenNetherBridge genNetherBridge;
    @Shadow
    private MapGenBase genNetherCaves;
    @Unique
    private TerrainWorkers reveritas$workers;
    @Unique
    private boolean reveritas$askedForWorkers;

    @Shadow
    public abstract void prepareHeights(int x, int z, ChunkPrimer primer);

    @Shadow
    public abstract void buildSurfaces(int x, int z, ChunkPrimer primer);

    @Override
    public TerrainWorkers celeritas$workers() {
        if (!reveritas$askedForWorkers) {
            reveritas$askedForWorkers = true;
            if (reveritas$isVanilla()) {
                reveritas$workers = TerrainWorkers.create(world, () -> (TerrainSource) new ChunkGeneratorHell(world, generateStructures, world.getSeed()));
            }
        }
        return reveritas$workers;
    }

    @Unique
    private boolean reveritas$isVanilla() {
        return ((Object) this).getClass() == ChunkGeneratorHell.class && world.provider.getClass() == WorldProviderHell.class
            && rand instanceof PlainRandom
            && genNetherBridge.getClass() == MapGenNetherBridge.class && genNetherCaves.getClass() == MapGenCavesHell.class
            && Shaping.areVanilla(lperlinNoise1, lperlinNoise2, perlinNoise1, slowsandGravelNoiseGen, netherrackExculsivityNoiseGen, scaleNoise, depthNoise)
            && Shaping.isUndisturbed((ChunkGeneratorHell) (Object) this, world);
    }

    @Override
    public Terrain celeritas$shape(int x, int z) {
        rand.setSeed(x * 341873128712L + z * 132897987541L);
        ChunkPrimer blocks = new ChunkPrimer();
        prepareHeights(x, z, blocks);
        buildSurfaces(x, z, blocks);
        genNetherCaves.generate(world, x, z, blocks);
        return Shaping.finish(blocks, (PlainRandom) rand, world);
    }

    @ModifyExpressionValue(method = "generateChunk", at = @At(value = "NEW", target = "()Lnet/minecraft/world/chunk/ChunkPrimer;"))
    private ChunkPrimer reveritas$takeTerrain(ChunkPrimer empty, @Local(argsOnly = true, ordinal = 0) int x, @Local(argsOnly = true, ordinal = 1) int z, @Share("terrain") LocalRef<Terrain> terrain) {
        if (reveritas$workers == null) return empty;
        Terrain ready = reveritas$workers.take(x, z);
        if (ready == null) return empty;
        terrain.set(ready);
        // Decorating the chunk goes on with the numbers that shaping it left behind.
        ((PlainRandom) rand).continueFrom(ready.randomState);
        return ready.blocks;
    }

    @WrapOperation(method = "generateChunk", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/gen/ChunkGeneratorHell;prepareHeights(IILnet/minecraft/world/chunk/ChunkPrimer;)V"))
    private void reveritas$skipShape(ChunkGeneratorHell generator, int x, int z, ChunkPrimer blocks, Operation<Void> original, @Share("terrain") LocalRef<Terrain> terrain) {
        if (terrain.get() == null) original.call(generator, x, z, blocks);
    }

    @WrapOperation(method = "generateChunk", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/gen/ChunkGeneratorHell;buildSurfaces(IILnet/minecraft/world/chunk/ChunkPrimer;)V"))
    private void reveritas$skipSurface(ChunkGeneratorHell generator, int x, int z, ChunkPrimer blocks, Operation<Void> original, @Share("terrain") LocalRef<Terrain> terrain) {
        if (terrain.get() == null) original.call(generator, x, z, blocks);
    }

    @WrapOperation(method = "generateChunk", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/gen/MapGenBase;generate(Lnet/minecraft/world/World;IILnet/minecraft/world/chunk/ChunkPrimer;)V"))
    private void reveritas$skipCaves(MapGenBase caves, World world, int x, int z, ChunkPrimer blocks, Operation<Void> original, @Share("terrain") LocalRef<Terrain> terrain) {
        if (terrain.get() == null) original.call(caves, world, x, z, blocks);
    }
}
