package net.nostalgica.essentialinterop

import net.minecraft.network.chat.Component

object EssentialInterop {
    const val MOD_ID = "essential_interop"
    const val WARDROBE_PACK_ID = "nostalgica:essential_wardrobe"
    const val MEGA_BUNDLE_PACK_ID = "legacy:skinpack_megabundle"
    const val STORE_SCREEN_CLASS = "wily.legacy.client.screen.Legacy4JStoreScreen"
    const val MINI_GAMES_KEY = "minimega.menu.minigames"

    val miniGamesLabel: Component get() = Component.translatable(MINI_GAMES_KEY)
    val advancementsLabel: Component get() = Component.translatable("gui.advancements")

    val socialLabel: Component get() = Component.translatable("$MOD_ID.menu.social")
    val inviteLabel: Component get() = Component.translatable("$MOD_ID.menu.invite")
    val wardrobeLabel: Component get() = Component.translatable("$MOD_ID.skins.wardrobe")
    val wardrobeActionLabel: Component get() = Component.translatable("$MOD_ID.skins.wardrobe.action")
}
