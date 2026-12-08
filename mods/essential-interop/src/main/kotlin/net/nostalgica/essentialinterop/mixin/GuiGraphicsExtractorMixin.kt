package net.nostalgica.essentialinterop.mixin

import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.renderer.entity.state.EntityRenderState
import org.joml.Quaternionf
import org.joml.Vector3f
import org.spongepowered.asm.mixin.Mixin
import org.spongepowered.asm.mixin.injection.At
import org.spongepowered.asm.mixin.injection.Inject
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo

@Mixin(GuiGraphicsExtractor::class)
abstract class GuiGraphicsExtractorMixin {
    @Inject(method = ["entity"], at = [At("HEAD")])
    private fun dropNameTag(
        state: EntityRenderState,
        scale: Float,
        translation: Vector3f,
        rotation: Quaternionf,
        overrideCameraAngle: Quaternionf?,
        x0: Int,
        y0: Int,
        x1: Int,
        y1: Int,
        ci: CallbackInfo,
    ) {
        state.nameTag = null
    }
}
