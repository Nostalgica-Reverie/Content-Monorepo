package net.nostalgica.patcher.mixin

import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.Screen
import net.nostalgica.patcher.EssentialBridge
import net.nostalgica.patcher.Patcher
import org.spongepowered.asm.mixin.Mixin
import org.spongepowered.asm.mixin.injection.At
import org.spongepowered.asm.mixin.injection.Inject
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo

@Mixin(Minecraft::class)
abstract class MinecraftMixin {
    @Inject(method = ["setScreen"], at = [At("HEAD")], cancellable = true)
    private fun redirectToEssential(screen: Screen?, ci: CallbackInfo) {
        val opened = when (screen?.javaClass?.name) {
            Patcher.STORE_SCREEN_CLASS -> EssentialBridge.openWardrobe()

            Patcher.FRIENDS_SCREEN_CLASS ->
                if ((this as Any as Minecraft).level != null) EssentialBridge.openInviteMenu() else EssentialBridge.openSocialMenu()

            else -> false
        }
        if (opened) ci.cancel()
    }
}
