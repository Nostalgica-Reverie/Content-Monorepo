package org.taumc.celeritas.mixin.features.world.chunks;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.gen.ChunkGeneratorEnd;
import net.minecraft.world.gen.ChunkGeneratorHell;
import net.minecraft.world.gen.ChunkGeneratorOverworld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.taumc.celeritas.impl.world.chunks.PlainRandom;

import java.util.Random;

@Mixin({ChunkGeneratorOverworld.class, ChunkGeneratorHell.class, ChunkGeneratorEnd.class})
public class GeneratorRandomMixin {
    /** It has not given any number yet, so it can be replaced by one with the same seed. */
    @ModifyExpressionValue(method = "<init>*", at = @At(value = "NEW", target = "(J)Ljava/util/Random;"))
    private Random usePlainRandom(Random random, @Local(argsOnly = true) long seed) {
        return new PlainRandom(seed);
    }
}
