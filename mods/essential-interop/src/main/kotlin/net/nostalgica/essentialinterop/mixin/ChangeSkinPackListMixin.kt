package net.nostalgica.essentialinterop.mixin

import com.llamalad7.mixinextras.injector.ModifyReturnValue
import com.llamalad7.mixinextras.injector.wrapoperation.Operation
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation
import net.minecraft.network.chat.Component
import net.nostalgica.essentialinterop.EssentialInterop
import org.spongepowered.asm.mixin.Mixin
import org.spongepowered.asm.mixin.injection.At
import org.spongepowered.asm.mixin.injection.Inject
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo
import wily.legacy.skins.client.changeskin.ChangeSkinPackList
import wily.legacy.skins.skin.SkinIdUtil


@Mixin(ChangeSkinPackList::class)
abstract class ChangeSkinPackListMixin {
    @Inject(method = ["normalizeSpecialPackOrder"], at = [At("RETURN")])
    private fun insertWardrobeEntry(ids: MutableList<String>?, ci: CallbackInfo) {
        if (ids == null || EssentialInterop.WARDROBE_PACK_ID in ids) return
        // Slot 0 is the preferred default pack
        val pinned = setOf(SkinIdUtil.PACK_FAVOURITES, EssentialInterop.MEGA_BUNDLE_PACK_ID)
        val firstUnpinned = (1 until ids.size).firstOrNull { ids[it] !in pinned } ?: ids.size
        ids.add(minOf(firstUnpinned, ids.size), EssentialInterop.WARDROBE_PACK_ID)
    }

    @ModifyReturnValue(method = ["focusedPackOpensStore"], at = [At("RETURN")])
    private fun wardrobeCountsAsStoreEntry(original: Boolean): Boolean =
        original || (this as Any as ChangeSkinPackList).focusedPackId == EssentialInterop.WARDROBE_PACK_ID

    @ModifyReturnValue(method = ["labelForPackId"], at = [At("RETURN")])
    private fun wardrobeLabel(original: Component, packId: String?): Component =
        if (packId == EssentialInterop.WARDROBE_PACK_ID) EssentialInterop.wardrobeLabel else original

    @WrapOperation(
        method = ["orderedPackIds", "firstMovableIndex"],
        at = [At(value = "INVOKE", target = "Lwily/legacy/skins/client/changeskin/ChangeSkinPackList;isSpecialPack(Ljava/lang/String;)Z")],
    )
    private fun wardrobeIsSpecial(packId: String?, original: Operation<Boolean>): Boolean =
        packId == EssentialInterop.WARDROBE_PACK_ID || original.call(packId)
}
