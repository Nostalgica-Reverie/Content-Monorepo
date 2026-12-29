package org.taumc.celeritas.mixin.features.world.chunks;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.BiomeProvider;
import net.minecraft.world.chunk.ChunkPrimer;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import net.minecraft.world.gen.ChunkGeneratorOverworld;
import net.minecraft.world.gen.ChunkGeneratorSettings;
import net.minecraft.world.gen.MapGenBase;
import net.minecraft.world.gen.MapGenCaves;
import net.minecraft.world.gen.MapGenRavine;
import net.minecraft.world.gen.NoiseGeneratorOctaves;
import net.minecraft.world.gen.NoiseGeneratorPerlin;
import net.minecraft.world.gen.structure.MapGenMineshaft;
import net.minecraft.world.gen.structure.MapGenScatteredFeature;
import net.minecraft.world.gen.structure.MapGenStronghold;
import net.minecraft.world.gen.structure.MapGenVillage;
import net.minecraft.world.gen.structure.StructureOceanMonument;
import net.minecraft.world.gen.structure.WoodlandMansion;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.taumc.celeritas.impl.world.chunks.BiomeUser;
import org.taumc.celeritas.impl.world.chunks.SectionFiller;
import org.taumc.celeritas.impl.world.chunks.Terrain;
import org.taumc.celeritas.impl.world.chunks.OverworldSource;
import org.taumc.celeritas.impl.world.chunks.TerrainWorkers;

import java.util.Random;

@Mixin(ChunkGeneratorOverworld.class)
public abstract class ChunkGeneratorOverworldMixin implements OverworldSource {
    @Shadow
    @Final
    private Random rand;
    @Shadow
    @Final
    private World world;
    @Shadow
    @Final
    private boolean mapFeaturesEnabled;
    @Shadow
    private ChunkGeneratorSettings settings;
    @Shadow
    private NoiseGeneratorOctaves minLimitPerlinNoise;
    @Shadow
    private NoiseGeneratorOctaves maxLimitPerlinNoise;
    @Shadow
    private NoiseGeneratorOctaves mainPerlinNoise;
    @Shadow
    private NoiseGeneratorPerlin surfaceNoise;
    @Shadow
    public NoiseGeneratorOctaves scaleNoise;
    @Shadow
    public NoiseGeneratorOctaves depthNoise;
    @Shadow
    private MapGenBase caveGenerator;
    @Shadow
    private MapGenBase ravineGenerator;
    @Shadow
    private MapGenStronghold strongholdGenerator;
    @Shadow
    private MapGenVillage villageGenerator;
    @Shadow
    private MapGenMineshaft mineshaftGenerator;
    @Shadow
    private MapGenScatteredFeature scatteredFeatureGenerator;
    @Shadow
    private StructureOceanMonument oceanMonumentGenerator;
    @Shadow
    private WoodlandMansion woodlandMansionGenerator;
    @Unique
    private String celeritas$options;
    /** Only set in copies for other threads. */
    @Unique
    private BiomeProvider celeritas$biomes;
    @Unique
    private TerrainWorkers celeritas$workers;
    @Unique
    private boolean celeritas$askedForWorkers;

    @Shadow
    public abstract void setBlocksInChunk(int x, int z, ChunkPrimer primer);

    @Shadow
    public abstract void replaceBiomeBlocks(int x, int z, ChunkPrimer primer, Biome[] biomes);

    @Inject(method = "<init>", at = @At("RETURN"))
    private void rememberOptions(World world, long seed, boolean structures, String options, CallbackInfo ci) {
        celeritas$options = options;
    }

    @Override
    public TerrainWorkers celeritas$workers() {
        if (!celeritas$askedForWorkers) {
            celeritas$askedForWorkers = true;
            celeritas$workers = TerrainWorkers.create(world, (ChunkGeneratorOverworld) (Object) this, mapFeaturesEnabled, celeritas$options);
        }
        return celeritas$workers;
    }

    @Override
    public boolean celeritas$isVanilla() {
        return caveGenerator.getClass() == MapGenCaves.class && ravineGenerator.getClass() == MapGenRavine.class
            && strongholdGenerator.getClass() == MapGenStronghold.class && villageGenerator.getClass() == MapGenVillage.class
            && mineshaftGenerator.getClass() == MapGenMineshaft.class && scatteredFeatureGenerator.getClass() == MapGenScatteredFeature.class
            && oceanMonumentGenerator.getClass() == StructureOceanMonument.class && woodlandMansionGenerator.getClass() == WoodlandMansion.class
            && minLimitPerlinNoise.getClass() == NoiseGeneratorOctaves.class && maxLimitPerlinNoise.getClass() == NoiseGeneratorOctaves.class
            && mainPerlinNoise.getClass() == NoiseGeneratorOctaves.class && surfaceNoise.getClass() == NoiseGeneratorPerlin.class
            && scaleNoise.getClass() == NoiseGeneratorOctaves.class && depthNoise.getClass() == NoiseGeneratorOctaves.class;
    }

    @Override
    public void celeritas$useBiomes(BiomeProvider biomes) {
        celeritas$biomes = biomes;
        ((BiomeUser) caveGenerator).celeritas$useBiomes(biomes);
        ((BiomeUser) ravineGenerator).celeritas$useBiomes(biomes);
    }

    /** The first half of {@code generateChunk}. */
    @Override
    public Terrain celeritas$shape(int x, int z) {
        rand.setSeed(x * 341873128712L + z * 132897987541L);
        ChunkPrimer blocks = new ChunkPrimer();
        setBlocksInChunk(x, z, blocks);
        Biome[] biomes = celeritas$biomes.getBiomes(null, x * 16, z * 16, 16, 16);
        boolean plain = TerrainWorkers.arePlain(biomes);
        if (plain) {
            replaceBiomeBlocks(x, z, blocks, biomes);
            if (settings.useCaves) caveGenerator.generate(world, x, z, blocks);
            if (settings.useRavines) ravineGenerator.generate(world, x, z, blocks);
            ExtendedBlockStorage[] sections = new ExtendedBlockStorage[16];
            SectionFiller.fill(sections, blocks, world.provider.hasSkyLight());
            ((SectionFiller.Ready) blocks).celeritas$setSections(sections);
        }
        celeritas$biomes.cleanupCache();
        return new Terrain(blocks, biomes, plain);
    }

    @ModifyExpressionValue(method = "setBlocksInChunk", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/World;getBiomeProvider()Lnet/minecraft/world/biome/BiomeProvider;"))
    private BiomeProvider askOwnBiomes(BiomeProvider biomes) {
        return celeritas$biomes == null ? biomes : celeritas$biomes;
    }

    @ModifyExpressionValue(method = "generateChunk", at = @At(value = "NEW", target = "()Lnet/minecraft/world/chunk/ChunkPrimer;"))
    private ChunkPrimer takeTerrain(ChunkPrimer empty, @Local(argsOnly = true, ordinal = 0) int x, @Local(argsOnly = true, ordinal = 1) int z, @Share("terrain") LocalRef<Terrain> terrain) {
        if (celeritas$workers == null) return empty;
        terrain.set(celeritas$workers.take(x, z));
        return terrain.get() == null ? empty : terrain.get().blocks;
    }

    @WrapOperation(method = "generateChunk", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/gen/ChunkGeneratorOverworld;setBlocksInChunk(IILnet/minecraft/world/chunk/ChunkPrimer;)V"))
    private void skipShape(ChunkGeneratorOverworld generator, int x, int z, ChunkPrimer blocks, Operation<Void> original, @Share("terrain") LocalRef<Terrain> terrain) {
        if (terrain.get() == null) original.call(generator, x, z, blocks);
    }

    @WrapOperation(method = "generateChunk", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/biome/BiomeProvider;getBiomes([Lnet/minecraft/world/biome/Biome;IIII)[Lnet/minecraft/world/biome/Biome;"))
    private Biome[] reuseBiomes(BiomeProvider provider, Biome[] reused, int x, int z, int width, int depth, Operation<Biome[]> original, @Share("terrain") LocalRef<Terrain> terrain) {
        return terrain.get() == null ? original.call(provider, reused, x, z, width, depth) : terrain.get().biomes;
    }

    @WrapOperation(method = "generateChunk", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/gen/ChunkGeneratorOverworld;replaceBiomeBlocks(IILnet/minecraft/world/chunk/ChunkPrimer;[Lnet/minecraft/world/biome/Biome;)V"))
    private void skipSurface(ChunkGeneratorOverworld generator, int x, int z, ChunkPrimer blocks, Biome[] biomes, Operation<Void> original, @Share("terrain") LocalRef<Terrain> terrain) {
        if (terrain.get() == null || !terrain.get().finished) original.call(generator, x, z, blocks, biomes);
    }

    @WrapOperation(method = "generateChunk", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/gen/MapGenBase;generate(Lnet/minecraft/world/World;IILnet/minecraft/world/chunk/ChunkPrimer;)V"))
    private void skipCaves(MapGenBase caves, World world, int x, int z, ChunkPrimer blocks, Operation<Void> original, @Share("terrain") LocalRef<Terrain> terrain) {
        if (terrain.get() == null || !terrain.get().finished || caves != caveGenerator && caves != ravineGenerator) original.call(caves, world, x, z, blocks);
    }
}
