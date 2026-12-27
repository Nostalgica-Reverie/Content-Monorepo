package org.taumc.celeritas.impl.extensions;

import com.google.common.collect.ImmutableList;
import net.minecraft.client.renderer.block.model.BakedQuad;

public interface GuiItemModelExtension {
    /**
     * The quads to draw when this item model is shown flat in a GUI, or null to use Forge's default.
     */
    ImmutableList<BakedQuad> celeritas$getGuiQuads();

    void celeritas$setGuiQuads(ImmutableList<BakedQuad> quads);
}
