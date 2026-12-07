package net.nostalgica.essentialinterop.mixin

import net.minecraft.client.gui.screens.PauseScreen
import net.minecraft.client.gui.screens.TitleScreen
import net.nostalgica.essentialinterop.EssentialBridge
import net.nostalgica.essentialinterop.EssentialInterop
import net.nostalgica.essentialinterop.insertButton
import org.spongepowered.asm.mixin.Mixin
import org.spongepowered.asm.mixin.injection.At
import org.spongepowered.asm.mixin.injection.Inject
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo
import wily.legacy.client.screen.RenderableVList

@Mixin(RenderableVList::class)
abstract class RenderableVListMixin {
    @Inject(method = ["init(Ljava/lang/String;IIII)V"], at = [At("HEAD")])
    private fun addEssentialButtons(name: String, left: Int, top: Int, width: Int, height: Int, ci: CallbackInfo) {
        val list = this as Any as RenderableVList
        when (list.screen) {
            is TitleScreen -> list.insertButton(
                EssentialInterop.socialLabel,
                after = EssentialInterop.miniGamesLabel,
                fallbackIndex = 1,
                onPress = EssentialBridge::openSocialMenu,
            )

            is PauseScreen -> {
                list.insertButton(
                    EssentialInterop.socialLabel,
                    after = EssentialInterop.advancementsLabel,
                    fallbackIndex = list.renderables.size - 1,
                    onPress = EssentialBridge::openSocialMenu,
                )
                list.insertButton(
                    EssentialInterop.inviteLabel,
                    after = EssentialInterop.socialLabel,
                    onPress = EssentialBridge::openInviteMenu,
                )
            }
        }
    }
}
