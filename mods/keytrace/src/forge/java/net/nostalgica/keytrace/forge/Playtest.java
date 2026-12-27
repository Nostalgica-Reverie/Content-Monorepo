package net.nostalgica.keytrace.forge;

import java.io.File;
import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiCustomizeSkin;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.ModContainer;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

@Mod(modid = "keytrace", name = "KeyTrace", clientSideOnly = true, acceptedMinecraftVersions = "[1.12.2]")
public final class Playtest {
    private static final String TAG = System.getProperty("keytrace.playtest");
    private static final String WORLD = "playtest";
    private static final int SHORT = 25;
    private static final int LONG = 60;
    private static final int WORLD_TICK_LIMIT = 600;
    private static final int TIMING_RUNS = 20_000;

    private final Minecraft mc = Minecraft.getMinecraft();
    private final Deque<Runnable> steps = new ArrayDeque<>();
    private int wait = LONG;
    private int worldTicks;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        if (TAG == null) return;
        plan();
        MinecraftForge.EVENT_BUS.register(this);
    }

    private void plan() {
        steps.add(() -> {
            mc.gameSettings.pauseOnLostFocus = false;
            mc.displayGuiScreen(new GuiMainMenu());
        });
        captureAndClick("title", "patcher.menu.social");
        steps.add(() -> {
            capture("social");
            mc.displayGuiScreen(new GuiCustomizeSkin(new GuiMainMenu()));
        });
        captureAndClick("skin", "patcher.skins.wardrobe");
        steps.add(() -> capture("wardrobe"));

        startWorld(new WorldSettings(0, GameType.SURVIVAL, false, false, WorldType.FLAT));
        steps.add(this::openPauseMenu);
        captureAndClick("pause", "patcher.menu.invite");
        steps.add(() -> capture("invite"));
        steps.add(this::openPauseMenu);
        captureAndClick("pause-again", "patcher.menu.social");
        steps.add(() -> {
            capture("pause-social");
            mc.displayGuiScreen(new GuiInventory(mc.player));
        });
        steps.add(() -> {
            capture("inventory");
            mc.displayGuiScreen(null);
        });
        steps.add(this::timeRecipes);
        leaveWorld("legacy.menu.exit_without_save");
        captureAndClick("confirm-without-save", "gui.ok");
        steps.add(() -> logSave("left without saving"));

        startWorld(new WorldSettings(0, GameType.SURVIVAL, false, false, WorldType.FLAT));
        leaveWorld("legacy.menu.exit_and_save");
        steps.add(() -> logSave("left and saved"));

        startWorld(null);
        steps.add(() -> capture("world-loaded-again"));
        leaveWorld("legacy.menu.exit_and_save");
        steps.add(() -> logSave("saved again"));

        steps.add(() -> {
            for (ModContainer mod : Loader.instance().getActiveModList()) log("mod " + mod.getModId() + " " + mod.getVersion());
            log("finished");
            mc.shutdown();
        });
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || wait-- > 0 || steps.isEmpty()) return;
        wait = SHORT;
        steps.remove().run();
    }

    private void captureAndClick(String name, String key) {
        steps.add(() -> {
            capture(name);
            click(I18n.format(key));
        });
    }

    private void startWorld(WorldSettings settings) {
        steps.add(() -> {
            worldTicks = 0;
            mc.launchIntegratedServer(WORLD, WORLD, settings);
        });
        steps.add(this::waitForWorld);
    }

    private void waitForWorld() {
        if (mc.player != null && mc.world != null) {
            log("world loaded");
            wait = LONG;
        } else if ((worldTicks += SHORT) < WORLD_TICK_LIMIT) {
            steps.addFirst(this::waitForWorld);
        } else {
            log("world did not load");
            mc.shutdown();
        }
    }

    private void leaveWorld(String exitKey) {
        steps.add(this::openPauseMenu);
        steps.add(() -> click(I18n.format("menu.quit")));
        steps.add(() -> {
            capture("exit");
            if (!click(I18n.format(exitKey))) click(I18n.format("menu.quit"));
        });
    }

    private void logSave(String moment) {
        capture("after-exit");
        File save = new File(mc.gameDir, "saves/" + WORLD);
        log(moment + ": folder=" + save.exists() + " level.dat=" + new File(save, "level.dat").exists());
    }

    private void openPauseMenu() {
        mc.displayGuiScreen(null);
        mc.displayInGameMenu();
    }

    private void capture(String name) {
        ScreenShotHelper.saveScreenshot(mc.gameDir, TAG + "-" + name + ".png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
        GuiScreen screen = mc.currentScreen;
        if (screen == null) {
            log(name + " no screen");
            return;
        }
        StringBuilder line = new StringBuilder(name).append(' ').append(screen.getClass().getName()).append(' ').append(screen.width).append('x').append(screen.height);
        for (GuiButton button : buttons(screen)) line.append(" |").append(button.displayString).append('@').append(button.y);
        log(line.toString());
    }

    private boolean click(String label) {
        wait = LONG;
        GuiScreen screen = mc.currentScreen;
        if (screen == null) {
            log("click " + label + ": no screen");
            return false;
        }
        for (GuiButton button : new ArrayList<>(buttons(screen))) {
            if (!button.displayString.equals(label)) continue;
            try {
                Method mouseClicked = ReflectionHelper.findMethod(GuiScreen.class, "mouseClicked", "func_73864_a", int.class, int.class, int.class);
                mouseClicked.invoke(screen, button.x + 5, button.y + 5, 0);
                log("clicked " + label);
            } catch (ReflectiveOperationException e) {
                log("click " + label + " failed: " + e.getCause());
            }
            return true;
        }
        log("click " + label + ": no such button");
        return false;
    }

    private static List<GuiButton> buttons(GuiScreen screen) {
        return ReflectionHelper.getPrivateValue(GuiScreen.class, screen, "buttonList", "field_146292_n");
    }

    private void timeRecipes() {
        InventoryCrafting miss = grid(Item.getItemFromBlock(Blocks.DIRT), Item.getItemFromBlock(Blocks.COBBLESTONE));
        InventoryCrafting hit = grid(Items.IRON_INGOT, Items.IRON_INGOT);
        time(miss);
        time(hit);
        log("recipes=" + CraftingManager.REGISTRY.getKeys().size() + " miss=" + time(miss) + "ns hit=" + time(hit) + "ns");
    }

    private static InventoryCrafting grid(Item even, Item odd) {
        Container container = new Container() {
            @Override
            public boolean canInteractWith(EntityPlayer player) {
                return true;
            }
        };
        InventoryCrafting grid = new InventoryCrafting(container, 3, 3);
        for (int i = 0; i < 9; i++) grid.setInventorySlotContents(i, new ItemStack(i % 2 == 0 ? even : odd));
        return grid;
    }

    private long time(InventoryCrafting grid) {
        long start = System.nanoTime();
        for (int i = 0; i < TIMING_RUNS; i++) CraftingManager.findMatchingRecipe(grid, mc.world);
        return (System.nanoTime() - start) / TIMING_RUNS;
    }

    private static void log(String message) {
        System.out.println("PLAYTEST " + message);
    }
}
