package org.taumc.celeritas.mixin.features.render.entity;

import net.minecraft.entity.EntityHanging;
import net.minecraft.entity.item.EntityItemFrame;
import net.minecraft.network.datasync.DataParameter;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.taumc.celeritas.impl.render.terrain.CeleritasWorldRenderer;
import org.taumc.celeritas.impl.render.terrain.tileentity.ItemFrameMeshes;
import org.taumc.celeritas.impl.render.terrain.tileentity.MeshedFrame;

@Mixin(EntityItemFrame.class)
public abstract class EntityItemFrameMixin extends EntityHanging implements MeshedFrame {
    @Unique
    private int celeritas$meshedKind;
    @Unique
    private boolean celeritas$hadMap;

    private EntityItemFrameMixin(World world) {
        super(world);
    }

    @Override
    public int celeritas$getMeshedKind() {
        return this.celeritas$meshedKind;
    }

    @Override
    public void celeritas$setMeshedKind(int kind) {
        this.celeritas$meshedKind = kind;
    }

    @Inject(method = "notifyDataManagerChange", at = @At("RETURN"))
    private void celeritas$rebuildForMap(DataParameter<?> key, CallbackInfo ci) {
        if (!this.world.isRemote) {
            return;
        }
        boolean map = ItemFrameMeshes.isMap((EntityItemFrame) (Object) this);
        BlockPos pos = this.getHangingPosition();
        CeleritasWorldRenderer renderer = CeleritasWorldRenderer.instanceNullable();
        if (map == this.celeritas$hadMap || pos == null || renderer == null) {
            return;
        }
        this.celeritas$hadMap = map;
        renderer.scheduleRebuildForChunk(pos.getX() >> 4, pos.getY() >> 4, pos.getZ() >> 4, false);
    }
}
