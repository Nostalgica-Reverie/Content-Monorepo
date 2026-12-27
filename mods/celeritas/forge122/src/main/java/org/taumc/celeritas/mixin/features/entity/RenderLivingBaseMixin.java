package org.taumc.celeritas.mixin.features.entity;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.entity.RenderLivingBase;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(RenderLivingBase.class)
public class RenderLivingBaseMixin {
    @WrapOperation(
            method = "applyRotations",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/EntityLivingBase;getName()Ljava/lang/String;")
    )
    private String skipDefaultName(EntityLivingBase entity, Operation<String> original) {
        return entity instanceof EntityPlayer || entity.hasCustomName() ? original.call(entity) : null;
    }
}
