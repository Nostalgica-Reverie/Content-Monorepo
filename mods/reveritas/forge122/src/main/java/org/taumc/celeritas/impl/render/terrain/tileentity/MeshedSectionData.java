package org.taumc.celeritas.impl.render.terrain.tileentity;

import com.google.common.collect.ImmutableList;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.tileentity.TileEntity;
import org.embeddedt.embeddium.impl.render.chunk.data.MinecraftBuiltRenderSectionData;

import java.util.ArrayList;
import java.util.List;

public final class MeshedSectionData extends MinecraftBuiltRenderSectionData<TextureAtlasSprite, TileEntity> {
    public List<TileEntity> meshedBlockEntities = new ArrayList<>();

    @Override
    public void bake() {
        super.bake();
        this.meshedBlockEntities = ImmutableList.copyOf(this.meshedBlockEntities);
    }

    public void markMeshed() {
        mark(this.culledBlockEntities, false);
        mark(this.globalBlockEntities, false);
        mark(this.meshedBlockEntities, true);
    }

    private static void mark(List<TileEntity> tileEntities, boolean meshed) {
        for (TileEntity tileEntity : tileEntities) {
            ((MeshedBlockEntity) tileEntity).celeritas$setMeshed(meshed);
        }
    }

    @Override
    public boolean equals(Object other) {
        return super.equals(other) && this.meshedBlockEntities.equals(((MeshedSectionData) other).meshedBlockEntities);
    }

    @Override
    public int hashCode() {
        return super.hashCode() * 31 + this.meshedBlockEntities.hashCode();
    }
}
