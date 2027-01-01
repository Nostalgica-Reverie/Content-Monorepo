package org.taumc.celeritas.mixin.features.render.tileentity;

import net.minecraft.item.EnumDyeColor;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityBed;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.taumc.celeritas.impl.render.terrain.tileentity.BlockEntityMeshes;

@Mixin(TileEntityBed.class)
public abstract class TileEntityBedMixin extends TileEntity {
    @Shadow
    private EnumDyeColor color;
    @Unique
    private EnumDyeColor celeritas$drawnColor;

    @Inject(method = { "setColor", "readFromNBT" }, at = @At("RETURN"))
    private void celeritas$rebuildForColor(CallbackInfo ci) {
        if (this.color != this.celeritas$drawnColor) {
            this.celeritas$drawnColor = this.color;
            BlockEntityMeshes.rebuild(this);
        }
    }
}
