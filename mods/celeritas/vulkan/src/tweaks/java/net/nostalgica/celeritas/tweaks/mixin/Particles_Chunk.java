package net.nostalgica.celeritas.tweaks.mixin;

import net.minecraft.block.state.IBlockState;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.nostalgica.celeritas.tweaks.BlockStamps;
import net.nostalgica.celeritas.tweaks.StampedChunk;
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
    private long celeritas$stamp;

    @Override
    public long celeritas$stamp() {
        return this.celeritas$stamp;
    }

    @Inject(method = "setBlockState", at = @At("RETURN"))
    private void celeritas$blockChanged(BlockPos pos, IBlockState state, CallbackInfoReturnable<IBlockState> cir) {
        if (cir.getReturnValue() != null && this.world.isRemote) this.celeritas$stamp = BlockStamps.next();
    }

    @Inject(method = "read", at = @At("RETURN"))
    private void celeritas$received(PacketBuffer buffer, int sections, boolean full, CallbackInfo ci) {
        if (this.world.isRemote) this.celeritas$stamp = BlockStamps.next();
    }
}
