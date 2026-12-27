package org.taumc.celeritas.mixin.features.model;

import com.google.common.collect.ImmutableList;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraftforge.client.model.BakedItemModel;
import net.minecraftforge.client.model.BakedModelWrapper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.taumc.celeritas.impl.extensions.GuiItemModelExtension;

/**
 * Draws a flat item in GUIs with the quads its model provided for that purpose, rather than every south-facing quad.
 */
@Mixin(targets = "net.minecraftforge.client.model.BakedItemModel$BakedGuiItemModel", remap = false)
public abstract class BakedGuiItemModelMixin extends BakedModelWrapper<BakedItemModel> {
    protected BakedGuiItemModelMixin(BakedItemModel originalModel) {
        super(originalModel);
    }

    @ModifyExpressionValue(method = { "getQuads", "func_188616_a" }, at = @At(value = "FIELD", target = "Lnet/minecraftforge/client/model/BakedItemModel$BakedGuiItemModel;quads:Lcom/google/common/collect/ImmutableList;"))
    private ImmutableList<BakedQuad> celeritas$useGuiQuads(ImmutableList<BakedQuad> quads) {
        ImmutableList<BakedQuad> guiQuads = ((GuiItemModelExtension) this.originalModel).celeritas$getGuiQuads();
        return guiQuads != null ? guiQuads : quads;
    }
}
