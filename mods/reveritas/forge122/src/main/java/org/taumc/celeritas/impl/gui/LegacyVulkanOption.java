package org.taumc.celeritas.impl.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.taumc.celeritas.core.VulkanLaunch;

import java.lang.reflect.Field;
import java.util.List;
import java.util.function.BooleanSupplier;

public final class LegacyVulkanOption {
    private static final Logger LOGGER = LogManager.getLogger("Reveritas");
    private static final String PACKAGE = "wily.legacy.client.";

    private final GuiScreen screen;
    private boolean wanted = VulkanLaunch.isWanted();

    private LegacyVulkanOption(GuiScreen screen) {
        this.screen = screen;
    }

    @SuppressWarnings("unchecked")
    public static void addTo(GuiScreen screen) {
        try {
            Field options = Class.forName(PACKAGE + "screen.LegacyOptionsScreen").getDeclaredField("options");
            options.setAccessible(true);
            ((List<Object>) options.get(screen)).add(new LegacyVulkanOption(screen).createTickBox());
        } catch (ReflectiveOperationException e) {
            LOGGER.warn("Could not add Vulkan to Legacy4J's graphics settings", e);
        }
    }

    private GuiButton createTickBox() throws ReflectiveOperationException {
        boolean supported = VulkanLaunch.isSupported();
        String label = I18n.format(supported ? "reveritas.legacy.vulkan" : "reveritas.legacy.vulkan.unsupported");
        Class<?> tickBox = Class.forName(PACKAGE + "gui.TickBox");
        GuiButton button = (GuiButton) tickBox.getConstructor(String.class, BooleanSupplier.class, Runnable.class)
                .newInstance(label, (BooleanSupplier) () -> supported && wanted, (Runnable) this::toggle);
        tickBox.getMethod("enabledWhen", BooleanSupplier.class).invoke(button, (BooleanSupplier) () -> supported);
        return button;
    }

    private void toggle() {
        if (wanted) {
            save(false);
            if (VulkanLaunch.isActive()) show("info", new Class<?>[] {GuiScreen.class, String.class, String.class}, screen, title(), I18n.format("reveritas.legacy.vulkan.off"));
        } else if (VulkanLaunch.isActive()) {
            save(true);
        } else {
            Runnable accept = () -> {
                save(true);
                Minecraft.getMinecraft().displayGuiScreen(screen);
            };
            show("confirm", new Class<?>[] {GuiScreen.class, String.class, String.class, Runnable.class}, screen, title(), I18n.format("reveritas.legacy.vulkan.on"), accept);
        }
    }

    private void save(boolean value) {
        wanted = value;
        VulkanLaunch.setWanted(value);
    }

    private static String title() {
        return I18n.format("reveritas.legacy.vulkan");
    }

    private static void show(String kind, Class<?>[] types, Object... arguments) {
        try {
            Class<?> dialog = Class.forName(PACKAGE + "screen.LegacyConfirmationScreen");
            Minecraft.getMinecraft().displayGuiScreen((GuiScreen) dialog.getMethod(kind, types).invoke(null, arguments));
        } catch (ReflectiveOperationException e) {
            LOGGER.warn("Could not open Legacy4J's dialog", e);
        }
    }
}
