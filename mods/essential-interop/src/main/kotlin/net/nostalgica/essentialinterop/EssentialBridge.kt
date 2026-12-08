package net.nostalgica.essentialinterop

import net.fabricmc.loader.api.FabricLoader
import org.slf4j.LoggerFactory

object EssentialBridge {
    private const val PLATFORM_CLASS = "gg.essential.util.GuiEssentialPlatform"
    private const val INVITE_FLOW_CLASS = "gg.essential.gui.sps.InviteOrHostModalFlowKt"
    private val logger = LoggerFactory.getLogger(EssentialInterop.MOD_ID)
    private val platformType: Class<*> by lazy { Class.forName(PLATFORM_CLASS) }
    private val platform: Any by lazy {
        val companion = platformType.getField("Companion").get(null)
        companion.javaClass.getMethod("getPlatform").invoke(companion)
    }

    val isLoaded: Boolean get() = FabricLoader.getInstance().isModLoaded(EssentialInterop.ESSENTIAL_ID)

    fun openWardrobe(): Boolean = attempt("openWardrobe") { callPlatform("openWardrobe", parameterCount = 1) }
    fun openSocialMenu(): Boolean = attempt("openSocialMenu") { callPlatform("openSocialMenu", parameterCount = 2) }
    fun openInviteMenu(): Boolean = attempt("launchInviteOrHostModalFlow") {
        Class.forName(INVITE_FLOW_CLASS).getMethod("launchInviteOrHostModalFlow").invoke(null)
    }

    private fun callPlatform(name: String, parameterCount: Int) {
        val method = platformType.methods.first { it.name == name && it.parameterCount == parameterCount }
        method.invoke(platform, *arrayOfNulls<Any>(parameterCount))
    }

    private inline fun attempt(action: String, block: () -> Unit): Boolean =
        runCatching(block)
            .onFailure { logger.warn("Essential action '{}' failed: {}", action, it.toString()) }
            .isSuccess
}
