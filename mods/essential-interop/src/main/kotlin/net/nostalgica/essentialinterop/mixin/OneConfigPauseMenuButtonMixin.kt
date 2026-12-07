package net.nostalgica.essentialinterop.mixin

import com.llamalad7.mixinextras.injector.wrapoperation.Operation
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation
import org.spongepowered.asm.mixin.Mixin
import org.spongepowered.asm.mixin.Pseudo
import org.spongepowered.asm.mixin.injection.At

@Pseudo
@Mixin(targets = ["org.polyfrost.oneconfig.internal.OneConfig"])
abstract class OneConfigPauseMenuButtonMixin {
    @WrapOperation(
        method = ["init"],
        at = [At(value = "INVOKE", target = "Lorg/polyfrost/oneconfig/internal/compat/PauseMenuButton;register()V")],
        require = 0,
    )
    private fun skipPauseMenuButton(original: Operation<Void>) = Unit
}
