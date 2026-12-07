package net.nostalgica.essentialinterop.mixin

import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.Screen
import net.nostalgica.essentialinterop.EssentialBridge
import net.nostalgica.essentialinterop.EssentialInterop
import org.spongepowered.asm.mixin.Mixin
import org.spongepowered.asm.mixin.injection.At
import org.spongepowered.asm.mixin.injection.Inject
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo

@Mixin(Minecraft::class)
abstract class MinecraftMixin {
    @Inject(method = ["setScreen"], at = [At("HEAD")], cancellable = true)
    private fun redirectStoreToWardrobe(screen: Screen?, ci: CallbackInfo) {
        if (screen?.javaClass?.name == EssentialInterop.STORE_SCREEN_CLASS && EssentialBridge.openWardrobe()) ci.cancel()
    }
}
