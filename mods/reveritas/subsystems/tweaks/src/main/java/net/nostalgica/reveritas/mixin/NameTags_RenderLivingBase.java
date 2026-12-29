package net.nostalgica.reveritas.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.entity.RenderLivingBase;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.text.ITextComponent;
import net.nostalgica.reveritas.tweaks.NameTags;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(RenderLivingBase.class)
public abstract class NameTags_RenderLivingBase {
    @WrapOperation(method = "renderName(Lnet/minecraft/entity/EntityLivingBase;DDD)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/EntityLivingBase;getDisplayName()Lnet/minecraft/util/text/ITextComponent;"))
    private ITextComponent reveritas$onlyText(EntityLivingBase entity, Operation<ITextComponent> original) {
        NameTags.drawing = true;
        try {
            return original.call(entity);
        } finally {
            NameTags.drawing = false;
        }
    }
}
