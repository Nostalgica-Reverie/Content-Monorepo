package net.nostalgica.reveritas.mixin;

import net.minecraft.entity.Entity;
import net.minecraft.util.text.event.HoverEvent;
import net.nostalgica.reveritas.tweaks.NameTags;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class NameTags_Entity {
    @Inject(method = "getHoverEvent", at = @At("HEAD"), cancellable = true)
    private void reveritas$skipHover(CallbackInfoReturnable<HoverEvent> cir) {
        if (NameTags.isDrawing()) cir.setReturnValue(null);
    }
}
