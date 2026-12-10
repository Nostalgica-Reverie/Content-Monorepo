package net.nostalgica.essentialinterop.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.nostalgica.essentialinterop.EssentialInterop;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "wily.legacy.client.screen.compat.SodiumCompat")
abstract class SodiumCompatMixin {
    @WrapOperation(
        method = "<clinit>",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/network/chat/Component;literal(Ljava/lang/String;)Lnet/minecraft/network/chat/MutableComponent;"),
        require = 0
    )
    private static MutableComponent renameSection(String name, Operation<MutableComponent> original) {
        return Component.translatable(EssentialInterop.OPTIONS_SECTION_KEY);
    }
}
