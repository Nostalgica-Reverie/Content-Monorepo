//? if >=26.3 {
/*package net.nostalgica.patcher.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ShaderManager.class)
abstract class ShaderManagerMixin {
    // Sodium no longer defines USE_FOG and now expects camera-relative positions.
    @ModifyExpressionValue(
        method = "loadShader",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/server/packs/resources/Resource;readAllAsString()Ljava/lang/String;")
    )
    private static String updateLegacyWaters(String source, @Local(argsOnly = true) Identifier location) {
        if (!location.toString().equals("legacy:shaders/core/sodium_terrain.vsh") || source.contains("u_CameraOffset")) {
            return source;
        }
        return source
            .replace("#ifdef USE_FOG", "#if 1")
            .replace("_vert_position + translation;", "_vert_position + translation - u_CameraOffset;");
    }
}
*///?}
