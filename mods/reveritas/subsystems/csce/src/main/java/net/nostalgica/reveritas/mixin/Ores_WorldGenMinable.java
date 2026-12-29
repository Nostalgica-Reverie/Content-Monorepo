package net.nostalgica.reveritas.mixin;

import com.google.common.base.Predicate;
import java.util.Random;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.gen.feature.WorldGenMinable;
import net.nostalgica.reveritas.csce.OreWorld;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(WorldGenMinable.class)
public class Ores_WorldGenMinable {
    @Shadow
    @Final
    private IBlockState oreBlock;
    @Shadow
    @Final
    private int numberOfBlocks;
    @Shadow
    @Final
    private Predicate<IBlockState> predicate;

    @Inject(method = "generate", at = @At("HEAD"), cancellable = true)
    private void reveritas$placeVein(World world, Random random, BlockPos position, CallbackInfoReturnable<Boolean> cir) {
        if (!(world instanceof OreWorld)) return;
        ((OreWorld) world).reveritas$ores().place(random, position, oreBlock, numberOfBlocks, predicate);
        cir.setReturnValue(true);
    }
}
