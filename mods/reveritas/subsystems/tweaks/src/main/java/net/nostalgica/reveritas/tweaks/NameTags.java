package net.nostalgica.reveritas.tweaks;

import net.minecraft.client.Minecraft;

public final class NameTags {
    public static boolean drawing;

    private NameTags() {
    }

    public static boolean isDrawing() {
        return drawing && Minecraft.getMinecraft().isCallingFromMinecraftThread();
    }
}
