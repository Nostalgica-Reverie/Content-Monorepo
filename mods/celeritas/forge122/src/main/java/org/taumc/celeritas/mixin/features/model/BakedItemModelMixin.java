package org.taumc.celeritas.mixin.features.model;

import com.google.common.collect.ImmutableList;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraftforge.client.model.BakedItemModel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.taumc.celeritas.impl.extensions.GuiItemModelExtension;

@Mixin(value = BakedItemModel.class, remap = false)
public class BakedItemModelMixin implements GuiItemModelExtension {
    @Unique
    private ImmutableList<BakedQuad> celeritas$guiQuads;

    @Override
    public ImmutableList<BakedQuad> celeritas$getGuiQuads() {
        return this.celeritas$guiQuads;
    }

    @Override
    public void celeritas$setGuiQuads(ImmutableList<BakedQuad> quads) {
        this.celeritas$guiQuads = quads;
    }
}
