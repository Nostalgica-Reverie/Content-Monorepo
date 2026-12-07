package net.nostalgica.essentialinterop.mixin

import com.llamalad7.mixinextras.injector.ModifyReturnValue
import net.minecraft.network.chat.Component
import net.nostalgica.essentialinterop.EssentialBridge
import net.nostalgica.essentialinterop.EssentialInterop
import org.spongepowered.asm.mixin.Final
import org.spongepowered.asm.mixin.Mixin
import org.spongepowered.asm.mixin.Shadow
import org.spongepowered.asm.mixin.injection.At
import org.spongepowered.asm.mixin.injection.Inject
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo
import wily.legacy.skins.client.changeskin.ChangeSkinPackList
import wily.legacy.skins.client.screen.AbstractChangeSkinScreen

@Mixin(AbstractChangeSkinScreen::class)
abstract class AbstractChangeSkinScreenMixin {
    @Shadow
    @Final
    private lateinit var packList: ChangeSkinPackList

    private val wardrobeFocused: Boolean
        get() = packList.focusedPackId == EssentialInterop.WARDROBE_PACK_ID

    @Inject(method = ["openSkinMegaBundleStore"], at = [At("HEAD")], cancellable = true)
    private fun openWardrobeInstead(ci: CallbackInfo) {
        if (wardrobeFocused && EssentialBridge.openWardrobe()) ci.cancel()
    }

    @ModifyReturnValue(method = ["selectActionLabel"], at = [At("RETURN")])
    private fun wardrobeActionLabel(original: Component?): Component? =
        if (wardrobeFocused) EssentialInterop.wardrobeActionLabel else original
}
