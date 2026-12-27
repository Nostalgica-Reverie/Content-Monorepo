package net.nostalgica.patcher.forge;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.resources.I18n;

final class EssentialButton extends GuiButton {
    private static final int ID = 0x7A7C4;

    final Runnable action;

    EssentialButton(GuiButton template, String key, Runnable action) {
        super(ID, template.x, template.y, template.width, template.height, I18n.format(key));
        this.action = action;
    }
}
