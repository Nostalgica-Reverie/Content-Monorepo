package net.nostalgica.patcher.mixin

import net.minecraft.client.gui.screens.PauseScreen
import net.minecraft.client.gui.screens.TitleScreen
import net.nostalgica.patcher.EssentialBridge
import net.nostalgica.patcher.Patcher
import net.nostalgica.patcher.insertButton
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
                Patcher.socialLabel,
                after = Patcher.miniGamesLabel,
                fallbackIndex = 1,
                onPress = EssentialBridge::openSocialMenu,
            )

            is PauseScreen -> {
                list.insertButton(
                    Patcher.socialLabel,
                    after = Patcher.advancementsLabel,
                    fallbackIndex = list.renderables.size - 1,
                    onPress = EssentialBridge::openSocialMenu,
                )
                list.insertButton(
                    Patcher.inviteLabel,
                    after = Patcher.socialLabel,
                    onPress = EssentialBridge::openInviteMenu,
                )
            }
        }
    }
}
