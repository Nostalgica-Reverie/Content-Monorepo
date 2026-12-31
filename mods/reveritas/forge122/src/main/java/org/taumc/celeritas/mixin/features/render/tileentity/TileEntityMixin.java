package org.taumc.celeritas.mixin.features.render.tileentity;

import net.minecraft.tileentity.TileEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.taumc.celeritas.impl.render.terrain.tileentity.MeshedBlockEntity;

@Mixin(TileEntity.class)
public abstract class TileEntityMixin implements MeshedBlockEntity {
    @Unique
    private boolean celeritas$meshed;

    @Override
    public boolean celeritas$isMeshed() {
        return this.celeritas$meshed;
    }

    @Override
    public void celeritas$setMeshed(boolean meshed) {
        this.celeritas$meshed = meshed;
    }
}
