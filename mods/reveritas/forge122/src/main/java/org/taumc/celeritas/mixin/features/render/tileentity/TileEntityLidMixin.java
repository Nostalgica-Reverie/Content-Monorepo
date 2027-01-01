package org.taumc.celeritas.mixin.features.render.tileentity;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.tileentity.TileEntityEnderChest;
import net.minecraft.tileentity.TileEntityShulkerBox;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.taumc.celeritas.impl.render.terrain.tileentity.BlockEntityMeshes;
import org.taumc.celeritas.impl.render.terrain.tileentity.Lids;

@Mixin({ TileEntityChest.class, TileEntityEnderChest.class, TileEntityShulkerBox.class })
public abstract class TileEntityLidMixin extends TileEntity {
    @Unique
    private boolean celeritas$open;

    @Inject(method = "update", at = @At("RETURN"))
    private void celeritas$rebuildForLid(CallbackInfo ci) {
        boolean open = Lids.isOpen(this);
        if (open != this.celeritas$open) {
            this.celeritas$open = open;
            BlockEntityMeshes.rebuild(this);
        }
    }
}
