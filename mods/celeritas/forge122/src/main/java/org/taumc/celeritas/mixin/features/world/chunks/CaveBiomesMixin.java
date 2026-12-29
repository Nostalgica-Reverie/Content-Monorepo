package org.taumc.celeritas.mixin.features.world.chunks;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.init.Biomes;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.BiomeProvider;
import net.minecraft.world.gen.MapGenCaves;
import net.minecraft.world.gen.MapGenRavine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.taumc.celeritas.impl.world.chunks.BiomeUser;

@Mixin({MapGenCaves.class, MapGenRavine.class})
public class CaveBiomesMixin {
    /** The chunk does not exist yet, so the world would ask its biome provider as well. */
    @WrapOperation(method = "*", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/World;getBiome(Lnet/minecraft/util/math/BlockPos;)Lnet/minecraft/world/biome/Biome;"))
    private Biome askOwnBiomes(World world, BlockPos pos, Operation<Biome> original) {
        BiomeProvider biomes = ((BiomeUser) this).celeritas$biomes();
        return biomes == null ? original.call(world, pos) : biomes.getBiome(pos, Biomes.PLAINS);
    }
}
