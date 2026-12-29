package org.taumc.celeritas.mixin.features.world.chunks;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.biome.BiomeProvider;
import net.minecraft.world.gen.MapGenBase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.taumc.celeritas.impl.world.chunks.BiomeUser;
import org.taumc.celeritas.impl.world.chunks.PlainRandom;

import java.util.Random;

@Mixin(MapGenBase.class)
public class MapGenBaseMixin implements BiomeUser {
    @Unique
    private BiomeProvider celeritas$biomes;

    @Override
    public void celeritas$useBiomes(BiomeProvider biomes) {
        celeritas$biomes = biomes;
    }

    @Override
    public BiomeProvider celeritas$biomes() {
        return celeritas$biomes;
    }

    @ModifyExpressionValue(method = "<init>", at = @At(value = "NEW", target = "()Ljava/util/Random;"))
    private Random usePlainRandom(Random random) {
        return new PlainRandom();
    }
}
