package net.nostalgica.reveritas.csce;

import net.minecraft.world.World;
import net.minecraft.world.chunk.ChunkPrimer;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import net.minecraft.world.gen.IChunkGenerator;
import net.minecraft.world.gen.NoiseGeneratorOctaves;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.terraingen.ChunkGeneratorEvent;
import org.taumc.celeritas.impl.world.chunks.PlainRandom;
import org.taumc.celeritas.impl.world.chunks.SectionFiller;
import org.taumc.celeritas.impl.world.chunks.Terrain;
import org.taumc.celeritas.impl.world.chunks.TerrainWorkers;

public final class Shaping {
    private Shaping() {
    }

    public static boolean areVanilla(NoiseGeneratorOctaves... noises) {
        for (NoiseGeneratorOctaves noise : noises) {
            if (noise.getClass() != NoiseGeneratorOctaves.class) return false;
        }
        return true;
    }

    public static boolean isUndisturbed(IChunkGenerator generator, World world) {
        return !TerrainWorkers.hasListeners(MinecraftForge.EVENT_BUS, new ChunkGeneratorEvent.ReplaceBiomeBlocks(generator, 0, 0, new ChunkPrimer(), world))
            && !TerrainWorkers.hasListeners(MinecraftForge.EVENT_BUS, new ChunkGeneratorEvent.InitNoiseField(generator, new double[0], 0, 0, 0, 0, 0, 0));
    }

    public static Terrain finish(ChunkPrimer blocks, PlainRandom random, World world) {
        ExtendedBlockStorage[] sections = new ExtendedBlockStorage[16];
        SectionFiller.fill(sections, blocks, world.provider.hasSkyLight());
        ((SectionFiller.Ready) blocks).celeritas$setSections(sections);
        return new Terrain(blocks, random.state());
    }
}
