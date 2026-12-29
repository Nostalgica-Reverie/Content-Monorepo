package net.nostalgica.benchmark;

import java.util.ArrayDeque;
import java.util.Deque;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiIngameMenu;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiVideoSettings;
import net.minecraft.client.gui.inventory.GuiContainerCreative;
import net.minecraft.util.ScreenShotHelper;

/** Fixed scenes to compare two renderers picture by picture. */
final class Views {
    private static final int SETTLE_TICKS = 100;
    private static final int SCREEN_TICKS = 10;
    private static final int RENDER_DISTANCE = 10;

    private final Minecraft mc = Minecraft.getMinecraft();
    private final Deque<View> views = new ArrayDeque<>();
    private int number;

    Views() {
        place("noon", 0.5, 110, 0.5, -90, 20, "time set 6000");
        place("sunset", 0.5, 110, 0.5, 90, 0, "time set 12800");
        place("night", 0.5, 110, 0.5, -90, -35, "time set 18000");
        place("rain", 0.5, 90, 0.5, -90, 5, "time set 6000", "weather rain 1000");
        place("underwater", 0.5, 104, 0.5, 45, 10, "weather clear 1000", "fill -8 98 -8 8 108 8 minecraft:glass", "fill -7 99 -7 7 107 7 minecraft:water",
            "setblock 3 100 3 minecraft:sea_lantern", "setblock 4 102 2 minecraft:prismarine");
        place("blocks", 0.5, 130, 0.5, 0, 25, "fill -8 128 -8 8 128 24 minecraft:stained_glass 3", "fill -4 129 8 -2 131 8 minecraft:ice", "fill 0 129 8 2 131 8 minecraft:leaves",
            "setblock 4 129 8 minecraft:enchanting_table", "setblock 6 129 8 minecraft:beacon", "setblock -6 129 8 minecraft:chest", "setblock -6 129 10 minecraft:lava",
            "summon minecraft:armor_stand 3 129 5 {NoGravity:1b,ArmorItems:[{},{},{id:\"minecraft:diamond_chestplate\",Count:1b,tag:{ench:[{id:0,lvl:1}]}},{}]}");
        screen("inventory", () -> mc.displayGuiScreen(new GuiContainerCreative(mc.player)));
        screen("pause", () -> mc.displayGuiScreen(new GuiIngameMenu()));
        screen("celeritas-settings", this::openCeleritasSettings);
        screen("video-settings", () -> mc.displayGuiScreen(new GuiVideoSettings(new GuiIngameMenu(), mc.gameSettings)));
    }

    private void openCeleritasSettings() {
        try {
            Class<?> screen = Class.forName("org.taumc.celeritas.impl.gui.CeleritasVideoOptionsScreen");
            mc.displayGuiScreen((GuiScreen) screen.getConstructor(GuiScreen.class).newInstance(new GuiIngameMenu()));
        } catch (ReflectiveOperationException e) {
            Benchmark.log("no Celeritas settings: " + e);
        }
    }

    private void place(String name, double x, double y, double z, float yaw, float pitch, String... commands) {
        views.add(new View(name, SETTLE_TICKS, () -> {
            mc.displayGuiScreen(null);
            mc.gameSettings.renderDistanceChunks = RENDER_DISTANCE;
            mc.player.capabilities.allowFlying = true;
            mc.player.capabilities.isFlying = true;
            mc.player.sendPlayerAbilities();
            mc.player.sendChatMessage("/gamerule doDaylightCycle false");
            mc.player.sendChatMessage("/gamerule doMobSpawning false");
            mc.player.sendChatMessage("/gamerule sendCommandFeedback false");
            mc.player.sendChatMessage("/kill @e[type=!player]");
            for (String command : commands) mc.player.sendChatMessage("/" + command);
            mc.player.sendChatMessage("/tp @p " + x + " " + y + " " + z + " " + yaw + " " + pitch);
        }));
    }

    private void screen(String name, Runnable open) {
        views.add(new View(name, SCREEN_TICKS, open));
    }

    boolean hasNext() {
        return !views.isEmpty();
    }

    /** Opens the next view and returns how many ticks it takes to settle. */
    int open() {
        views.peek().open.run();
        return views.peek().ticks;
    }

    void capture() {
        String name = String.format("view-%02d-%s-%s.png", ++number, views.remove().name, System.getProperty("keytrace.playtest"));
        ScreenShotHelper.saveScreenshot(mc.gameDir, name, mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
    }

    private static final class View {
        private final String name;
        private final int ticks;
        private final Runnable open;

        private View(String name, int ticks, Runnable open) {
            this.name = name;
            this.ticks = ticks;
            this.open = open;
        }
    }
}
