package net.nostalgica.benchmark;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.init.PotionTypes;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.PotionUtils;
import net.minecraft.util.ScreenShotHelper;

final class ItemScene {
    static final int TICKS = 240;
    private static final int ROWS = 20;
    private static final int COLUMNS = 30;

    private final Minecraft mc = Minecraft.getMinecraft();
    private final FrameTimes frames = new FrameTimes();
    private final List<ItemStack> plain = new ArrayList<>();
    private final List<ItemStack> special = new ArrayList<>();
    private int nextId = -2_000_000;

    ItemScene() {
        plain.add(new ItemStack(Items.DIAMOND));
        plain.add(new ItemStack(Items.IRON_PICKAXE));
        plain.add(new ItemStack(Items.APPLE));
        plain.add(new ItemStack(Items.BONE));
        plain.add(new ItemStack(Blocks.STONE));
        plain.add(new ItemStack(Blocks.GRASS));
        ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
        sword.addEnchantment(Enchantment.getEnchantmentByLocation("sharpness"), 1);
        special.add(sword);
        special.add(PotionUtils.addPotionToItemStack(new ItemStack(Items.POTIONITEM), PotionTypes.HEALING));
        special.add(new ItemStack(Blocks.CHEST));
    }

    void place() {
        mc.world.setWorldTime(6000);
        mc.player.rotationYaw = -90;
        mc.player.rotationPitch = 25;
        List<ItemStack> all = new ArrayList<>(plain);
        all.addAll(special);
        for (int slot = 0; slot < all.size(); slot++) mc.player.inventory.setInventorySlotContents(slot, all.get(slot).copy());
        for (int row = 0; row < ROWS; row++) {
            for (int column = 0; column < COLUMNS; column++) {
                int index = row * COLUMNS + column;
                ItemStack stack = index % 10 == 0 ? special.get(index / 10 % special.size()) : plain.get(index % plain.size());
                EntityItem item = new EntityItem(mc.world, mc.player.posX + 2.5 + row * 0.7, mc.player.posY, mc.player.posZ + (column - COLUMNS / 2) * 0.7, stack.copy());
                item.motionX = item.motionY = item.motionZ = 0;
                item.hoverStart = 0;
                mc.world.addEntityToWorld(nextId--, item);
            }
        }
    }

    void start() {
        frames.start();
    }

    void finish() {
        frames.stop(ROWS * COLUMNS + " dropped items");
        mc.gameSettings.showDebugInfo = false;
    }

    void capture() {
        ScreenShotHelper.saveScreenshot(mc.gameDir, "benchmark-items-" + System.getProperty("keytrace.playtest") + ".png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
    }
}
