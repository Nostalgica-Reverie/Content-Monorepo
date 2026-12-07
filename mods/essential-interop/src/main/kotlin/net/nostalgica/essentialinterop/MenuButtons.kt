package net.nostalgica.essentialinterop

import net.minecraft.client.gui.components.AbstractWidget
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.components.Renderable
import net.minecraft.network.chat.Component
import wily.legacy.client.screen.RenderableVList

internal fun RenderableVList.insertButton(
    label: Component,
    after: Component? = null,
    fallbackIndex: Int = renderables.size,
    onPress: () -> Unit,
) {
    if (renderables.any { it.hasLabel(label) }) return
    val anchor = after?.let { anchorLabel -> renderables.indexOfFirst { it.hasLabel(anchorLabel) } } ?: -1
    val index = if (anchor >= 0) anchor + 1 else fallbackIndex.coerceIn(0, renderables.size)
    renderables.add(index, Button.builder(label) { onPress() }.build())
}

private fun Renderable.hasLabel(label: Component) = this is AbstractWidget && message.string == label.string
