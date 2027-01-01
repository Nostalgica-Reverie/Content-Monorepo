package net.nostalgica.reveritas.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.entity.Entity;
import net.nostalgica.reveritas.spark.RecordedTags;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Render.class)
public abstract class Spark_Render {
    @WrapOperation(method = "renderLivingLabel(Lnet/minecraft/entity/Entity;Ljava/lang/String;DDDI)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/EntityRenderer;drawNameplate(Lnet/minecraft/client/gui/FontRenderer;Ljava/lang/String;FFFIFFZZ)V"))
    private void reveritas$recordTag(FontRenderer font, String text, float x, float y, float z, int shift, float yaw, float pitch, boolean frontal, boolean sneaking, Operation<Void> original, @Local(argsOnly = true) Entity entity) {
        if (RecordedTags.canRecord(entity, font)) {
            RecordedTags.draw(font, text, x, y, z, shift, yaw, pitch, frontal, sneaking, () -> original.call(font, text, x, y, z, shift, yaw, pitch, frontal, sneaking));
        } else {
            original.call(font, text, x, y, z, shift, yaw, pitch, frontal, sneaking);
        }
    }
}
