package org.taumc.celeritas.impl.render.terrain.tileentity;

import com.google.common.collect.ImmutableList;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.tileentity.TileEntity;
import org.embeddedt.embeddium.impl.render.chunk.data.MinecraftBuiltRenderSectionData;

import java.util.ArrayList;
import java.util.List;

public final class MeshedSectionData extends MinecraftBuiltRenderSectionData<TextureAtlasSprite, TileEntity> {
    public List<TileEntity> meshedBlockEntities = new ArrayList<>();
    public final List<ItemFrameMeshes.Placed> frames;

    public MeshedSectionData(List<ItemFrameMeshes.Placed> frames) {
        this.frames = frames;
    }

    @Override
    public void bake() {
        super.bake();
        this.meshedBlockEntities = ImmutableList.copyOf(this.meshedBlockEntities);
    }

    public void markMeshed() {
        mark(this.culledBlockEntities, false);
        mark(this.globalBlockEntities, false);
        mark(this.meshedBlockEntities, true);
        this.frames.forEach(frame -> frame.mark(true));
    }

    public void unmarkFrames() {
        this.frames.forEach(frame -> frame.mark(false));
    }

    private static void mark(List<TileEntity> tileEntities, boolean meshed) {
        for (TileEntity tileEntity : tileEntities) {
            ((MeshedBlockEntity) tileEntity).celeritas$setMeshed(meshed);
        }
    }

    @Override
    public boolean equals(Object other) {
        return super.equals(other) && this.meshedBlockEntities.equals(((MeshedSectionData) other).meshedBlockEntities)
                && this.frames.equals(((MeshedSectionData) other).frames);
    }

    @Override
    public int hashCode() {
        return (super.hashCode() * 31 + this.meshedBlockEntities.hashCode()) * 31 + this.frames.hashCode();
    }
}
