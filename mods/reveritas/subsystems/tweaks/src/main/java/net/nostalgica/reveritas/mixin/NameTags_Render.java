package net.nostalgica.reveritas.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.entity.Entity;
import net.minecraft.util.text.ITextComponent;
import net.nostalgica.reveritas.tweaks.NameTags;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Render.class)
public abstract class NameTags_Render {
    @WrapOperation(method = "renderName(Lnet/minecraft/entity/Entity;DDD)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/Entity;getDisplayName()Lnet/minecraft/util/text/ITextComponent;"))
    private ITextComponent reveritas$onlyText(Entity entity, Operation<ITextComponent> original) {
        NameTags.drawing = true;
        try {
            return original.call(entity);
        } finally {
            NameTags.drawing = false;
        }
    }
}
