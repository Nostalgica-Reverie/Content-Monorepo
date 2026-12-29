package org.taumc.celeritas.mixin.features.world.chunks;

import com.google.common.base.Predicate;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.gen.feature.WorldGenMinable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.taumc.celeritas.impl.world.chunks.VeinPlacer;

import java.util.Random;

@Mixin(WorldGenMinable.class)
public class WorldGenMinableMixin {
    @Shadow
    @Final
    private IBlockState oreBlock;
    @Shadow
    @Final
    private int numberOfBlocks;
    @Shadow
    @Final
    private Predicate<IBlockState> predicate;
    @Unique
    private boolean celeritas$replacesStone;

    @Inject(method = "<init>(Lnet/minecraft/block/state/IBlockState;I)V", at = @At("RETURN"))
    private void rememberStone(IBlockState ore, int size, CallbackInfo ci) {
        celeritas$replacesStone = true;
    }

    @Inject(method = "generate", at = @At("HEAD"), cancellable = true)
    private void placeVein(World world, Random random, BlockPos position, CallbackInfoReturnable<Boolean> cir) {
        if (!(world instanceof WorldServer)) return;
        new VeinPlacer(world, oreBlock, predicate, celeritas$replacesStone).place(random, position, numberOfBlocks);
        cir.setReturnValue(true);
    }
}
