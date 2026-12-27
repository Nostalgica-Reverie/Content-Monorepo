package net.nostalgica.patcher.forge;

import java.util.List;
import java.util.stream.Collectors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiCustomizeSkin;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import wily.legacy.client.LegacyRenderUtil;
import wily.legacy.client.screen.LegacyPauseScreen;

public final class EssentialButtons {
    @SubscribeEvent
    public void addButtons(GuiScreenEvent.InitGuiEvent.Post event) {
        GuiScreen screen = event.getGui();
        List<GuiButton> buttons = event.getButtonList();
        if (buttons.isEmpty()) {
            return;
        }
        if (screen instanceof GuiMainMenu) {
            insert(buttons, 1, "patcher.menu.social", EssentialBridge::openSocialMenu);
            layOut(buttons, screen.height);
        } else if (screen instanceof LegacyPauseScreen) {
            int index = indexAfter(buttons, I18n.format("gui.advancements"));
            insert(buttons, index, "patcher.menu.social", EssentialBridge::openSocialMenu);
            insert(buttons, index + 1, "patcher.menu.invite", EssentialBridge::openInviteMenu);
            layOut(buttons, screen.height);
        } else if (screen instanceof GuiCustomizeSkin) {
            GuiButton done = buttons.get(buttons.size() - 1);
            EssentialButton wardrobe = new EssentialButton(done, "patcher.skins.wardrobe", EssentialBridge::openWardrobe);
            wardrobe.y += done.height + 4;
            buttons.add(wardrobe);
        }
    }

    @SubscribeEvent
    public void press(GuiScreenEvent.ActionPerformedEvent.Pre event) {
        if (event.getButton() instanceof EssentialButton) {
            event.setCanceled(true);
            event.getButton().playPressSound(Minecraft.getMinecraft().getSoundHandler());
            ((EssentialButton) event.getButton()).action.run();
        }
    }

    private static void insert(List<GuiButton> buttons, int index, String key, Runnable action) {
        buttons.add(index, new EssentialButton(buttons.get(0), key, action));
    }

    private static int indexAfter(List<GuiButton> buttons, String label) {
        for (int i = 0; i < buttons.size(); i++) {
            if (buttons.get(i).displayString.equals(label)) {
                return i + 1;
            }
        }
        return buttons.size() - 1;
    }

    private static void layOut(List<GuiButton> buttons, int screenHeight) {
        GuiButton first = buttons.get(0);
        List<GuiButton> column = buttons.stream()
            .filter(button -> button.x == first.x && button.width == first.width)
            .collect(Collectors.toList());
        int pitch = LegacyRenderUtil.getMenuButtonPitch();
        int top = Math.min(LegacyRenderUtil.getMenuTop(screenHeight), screenHeight - column.size() * pitch);
        for (int i = 0; i < column.size(); i++) {
            column.get(i).y = top + i * pitch;
        }
    }
}
