//? if >=1.21.2 {
package net.nostalgica.patcher.mixin;

import com.llamalad7.mixinextras.sugar.Local;
//? if >=26.1 {
import net.minecraft.client.renderer.state.gui.pip.GuiEntityRenderState;
//?} else
//import net.minecraft.client.gui.render.state.pip.GuiEntityRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiEntityRenderState.class)
abstract class GuiEntityRenderStateMixin {
    @Inject(method = "<init>*", at = @At("TAIL"))
    private void dropNameTag(CallbackInfo ci, @Local(argsOnly = true) EntityRenderState state) {
        state.nameTag = null;
    }
}
//?}
