package net.nostalgica.reveritas.mixin;

import net.minecraft.block.state.IBlockState;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.nostalgica.reveritas.tweaks.BlockStamps;
import net.nostalgica.reveritas.tweaks.StampedChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Chunk.class)
public abstract class Particles_Chunk implements StampedChunk {
    @Shadow
    @Final
    private World world;
    @Unique
    private long reveritas$stamp;

    @Override
    public long reveritas$stamp() {
        return this.reveritas$stamp;
    }

    @Inject(method = "setBlockState", at = @At("RETURN"))
    private void reveritas$blockChanged(BlockPos pos, IBlockState state, CallbackInfoReturnable<IBlockState> cir) {
        if (cir.getReturnValue() != null && this.world.isRemote) this.reveritas$stamp = BlockStamps.next();
    }

    @Inject(method = "read", at = @At("RETURN"))
    private void reveritas$received(PacketBuffer buffer, int sections, boolean full, CallbackInfo ci) {
        if (this.world.isRemote) this.reveritas$stamp = BlockStamps.next();
    }
}
