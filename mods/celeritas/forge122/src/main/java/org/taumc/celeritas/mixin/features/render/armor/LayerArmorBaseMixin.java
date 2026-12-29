package org.taumc.celeritas.mixin.features.render.armor;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.entity.layers.LayerArmorBase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LayerArmorBase.class)
public class LayerArmorBaseMixin {
    @WrapOperation(
            method = "getArmorResource(Lnet/minecraft/entity/Entity;Lnet/minecraft/item/ItemStack;Lnet/minecraft/inventory/EntityEquipmentSlot;Ljava/lang/String;)Lnet/minecraft/util/ResourceLocation;",
            at = @At(value = "INVOKE", target = "Ljava/lang/String;format(Ljava/lang/String;[Ljava/lang/Object;)Ljava/lang/String;", remap = false),
            remap = false
    )
    private String joinName(String format, Object[] parts, Operation<String> original) {
        if (format.equals("%s:textures/models/armor/%s_layer_%d%s.png")) {
            return parts[0] + ":textures/models/armor/" + parts[1] + "_layer_" + parts[2] + parts[3] + ".png";
        }
        return original.call(format, parts);
    }
}
