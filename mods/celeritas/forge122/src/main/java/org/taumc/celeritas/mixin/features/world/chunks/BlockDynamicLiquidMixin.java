package org.taumc.celeritas.mixin.features.world.chunks;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.block.BlockDynamicLiquid;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.taumc.celeritas.impl.world.chunks.SlopeFinder;

@Mixin(BlockDynamicLiquid.class)
public abstract class BlockDynamicLiquidMixin extends BlockLiquid {
    protected BlockDynamicLiquidMixin(Material material) {
        super(material);
    }

    @Shadow
    private int getSlopeFindDistance(World world) {
        throw new AssertionError();
    }

    @Shadow
    private boolean isBlocked(World world, BlockPos pos, IBlockState state) {
        throw new AssertionError();
    }

    @WrapOperation(method = "getPossibleFlowDirections", at = @At(value = "INVOKE", target = "Lnet/minecraft/block/BlockDynamicLiquid;getSlopeDistance(Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;ILnet/minecraft/util/EnumFacing;)I"))
    private int findSlope(BlockDynamicLiquid liquid, World world, BlockPos from, int distance, EnumFacing back, Operation<Integer> original, @Local(argsOnly = true) BlockPos origin, @Share("finder") LocalRef<SlopeFinder> finder) {
        if (finder.get() == null) finder.set(new SlopeFinder(origin, getSlopeFindDistance(world), pos -> celeritas$kind(world, pos)));
        return finder.get().distance(from, distance, back);
    }

    @Unique
    private int celeritas$kind(World world, BlockPos pos) {
        IBlockState state = world.getBlockState(pos);
        if (isBlocked(world, pos, state) || state.getMaterial() == material && state.getValue(LEVEL) <= 0) return SlopeFinder.CLOSED;
        BlockPos below = pos.down();
        return isBlocked(world, below, world.getBlockState(below)) ? SlopeFinder.OPEN : SlopeFinder.EDGE;
    }
}
