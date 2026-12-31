package net.nostalgica.benchmark;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.block.BlockChest;
import net.minecraft.block.BlockEnderChest;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityArmorStand;
import net.minecraft.entity.monster.EntityCreeper;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.entity.passive.EntitySheep;
import net.minecraft.init.Blocks;
import net.minecraft.init.Enchantments;
import net.minecraft.init.Items;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.tileentity.TileEntityEnderChest;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

final class ModelScene {
    static final int TICKS = 240;
    private static final boolean LOOKS = Boolean.getBoolean("benchmark.looks");
    private static final int ROWS = 15;
    private static final int COLUMNS = 16;
    private static final int FIRST_ID = -3_000_000;
    private static final String[] MOBS = {
        "zombie", "skeleton", "creeper", "spider", "enderman", "witch", "blaze", "zombie_pigman", "villager", "villager_golem",
        "snowman", "cow", "pig", "sheep", "chicken", "wolf", "ocelot", "horse", "llama", "rabbit",
        "polar_bear", "parrot", "squid", "bat", "slime", "magma_cube", "silverfish", "endermite", "vindication_illager", "wither_skeleton",
    };

    private final Minecraft mc = Minecraft.getMinecraft();
    private final FrameTimes frames = new FrameTimes();

    void place() {
        mc.world.setWorldTime(6000);
        mc.player.rotationYaw = -90;
        mc.player.rotationPitch = 15;
        BlockPos origin = new BlockPos(mc.player);
        IBlockState chest = Blocks.CHEST.getDefaultState().withProperty(BlockChest.FACING, EnumFacing.WEST);
        IBlockState enderChest = Blocks.ENDER_CHEST.getDefaultState().withProperty(BlockEnderChest.FACING, EnumFacing.WEST);
        for (int index = -4; index <= 4; index++) {
            BlockPos pos = origin.add(4, 0, index * 3);
            mc.world.setBlockState(pos, index % 3 == 0 ? enderChest : chest);
            if (index % 3 != 0 && index % 2 == 0) mc.world.setBlockState(pos.south(), chest);
        }
        for (int index = 0; index < ROWS * COLUMNS; index++) {
            EntityLivingBase mob = mob(mc.world, index);
            turn(mob, 90);
            mob.limbSwing = index;
            mob.limbSwingAmount = mob.prevLimbSwingAmount = 0.6F;
            mob.updateBlocked = true;
            mob.setPosition(mc.player.posX + 7 + index / COLUMNS * 1.5, mc.player.posY, mc.player.posZ + (index % COLUMNS - COLUMNS / 2) * 1.5);
            mc.world.addEntityToWorld(FIRST_ID - index, mob);
        }
    }

    void start() {
        frames.start();
    }

    void finish() {
        frames.stop(ROWS * COLUMNS + " mobs");
        mc.gameSettings.showDebugInfo = false;
    }

    void pose() {
        for (int index = 0; index < ROWS * COLUMNS; index++) mc.world.removeEntityFromWorld(FIRST_ID - index);
        mc.displayGuiScreen(new Poses(mc.world));
    }

    void capture() {
        ScreenShotHelper.saveScreenshot(mc.gameDir, "benchmark-models-" + System.getProperty("keytrace.playtest") + ".png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
    }

    private static EntityLivingBase mob(World world, int index) {
        String name = MOBS[index % MOBS.length];
        EntityLivingBase mob = (EntityLivingBase) EntityList.createEntityByIDFromName(new ResourceLocation(name), world);
        Benchmark.check(mob != null, "no entity called " + name);
        if (name.equals("zombie")) {
            mob.setItemStackToSlot(EntityEquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
            mob.setItemStackToSlot(EntityEquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
            mob.setItemStackToSlot(EntityEquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
            mob.setItemStackToSlot(EntityEquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
            mob.setItemStackToSlot(EntityEquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        } else if (name.equals("skeleton")) {
            mob.setItemStackToSlot(EntityEquipmentSlot.CHEST, new ItemStack(Items.LEATHER_CHESTPLATE));
            mob.setItemStackToSlot(EntityEquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
        } else if (name.equals("zombie_pigman")) {
            ((EntityZombie) mob).setChild(true);
        }
        return mob;
    }

    private static void dress(EntityLivingBase mob, int index) {
        if (index % 3 == 0) mob.hurtTime = 8;
        if (index % 7 == 5) mob.deathTime = 6;
        if (mob instanceof EntityCreeper) {
            NBTTagCompound powered = new NBTTagCompound();
            powered.setBoolean("powered", true);
            ((EntityCreeper) mob).readEntityFromNBT(powered);
        }
        if (mob instanceof EntitySheep) ((EntitySheep) mob).setFleeceColor(EnumDyeColor.MAGENTA);
        for (ItemStack stack : mob.getEquipmentAndArmor()) {
            if (!stack.isEmpty()) stack.addEnchantment(Enchantments.UNBREAKING, 1);
        }
    }

    private static void turn(EntityLivingBase mob, float yaw) {
        mob.rotationYaw = mob.prevRotationYaw = yaw;
        mob.renderYawOffset = mob.prevRenderYawOffset = yaw;
        mob.rotationYawHead = mob.prevRotationYawHead = yaw;
    }

    private static final class Poses extends GuiScreen {
        private static final int POSE_COLUMNS = 12;
        private static final int BACKGROUND = 0xFF406080;

        private final List<EntityLivingBase> mobs = new ArrayList<>();
        private final List<TileEntity> chests = new ArrayList<>();
        private int cell;

        private Poses(World world) {
            for (int index = 0; index < MOBS.length; index++) {
                EntityLivingBase mob = mob(world, index);
                turn(mob, 0);
                mob.ticksExisted = 40;
                mob.limbSwing = 2;
                mob.limbSwingAmount = mob.prevLimbSwingAmount = 0.6F;
                if (LOOKS) dress(mob, index);
                mobs.add(mob);
            }
            if (LOOKS) addArmorStand(world);
            TileEntityChest open = new TileEntityChest(BlockChest.Type.BASIC);
            open.lidAngle = open.prevLidAngle = 0.6F;
            TileEntityChest large = new TileEntityChest(BlockChest.Type.BASIC);
            large.adjacentChestXPos = new TileEntityChest(BlockChest.Type.BASIC);
            TileEntityEnderChest ender = new TileEntityEnderChest();
            ender.lidAngle = ender.prevLidAngle = 0.3F;
            chests.add(open);
            chests.add(large);
            chests.add(new TileEntityChest(BlockChest.Type.TRAP));
            chests.add(ender);
        }

        private void addArmorStand(World world) {
            EntityArmorStand stand = new EntityArmorStand(world);
            stand.setItemStackToSlot(EntityEquipmentSlot.HEAD, new ItemStack(Items.DIAMOND_HELMET));
            stand.setItemStackToSlot(EntityEquipmentSlot.CHEST, new ItemStack(Items.ELYTRA));
            stand.setItemStackToSlot(EntityEquipmentSlot.LEGS, new ItemStack(Items.GOLDEN_LEGGINGS));
            stand.setItemStackToSlot(EntityEquipmentSlot.FEET, new ItemStack(Items.CHAINMAIL_BOOTS));
            turn(stand, 0);
            dress(stand, 1);
            mobs.add(stand);
        }

        @Override
        public void drawScreen(int mouseX, int mouseY, float partialTicks) {
            mc.getToastGui().clear();
            drawRect(0, 0, width, height, BACKGROUND);
            GlStateManager.enableDepth();
            RenderManager manager = mc.getRenderManager();
            manager.setPlayerViewY(180);
            manager.setRenderShadow(false);
            cell = 0;
            for (int view = 0; view < 2; view++) {
                float yaw = 30 + view * 180;
                float pitch = 20 - view * 40;
                for (EntityLivingBase mob : mobs) {
                    float size = Math.max(mob.height, mob.width * 1.5F);
                    draw(size, yaw, pitch, () -> manager.renderEntity(mob, 0, 0, 0, 0, 1, false));
                }
                for (TileEntity chest : chests) {
                    draw(2, yaw, pitch, () -> TileEntityRendererDispatcher.instance.render(chest, -0.5, 0, -0.5, 1));
                }
            }
            manager.setRenderShadow(true);
        }

        private void draw(float size, float yaw, float pitch, Runnable model) {
            int rows = (2 * (mobs.size() + chests.size()) + POSE_COLUMNS - 1) / POSE_COLUMNS;
            float cellWidth = (float) width / POSE_COLUMNS;
            float cellHeight = (float) height / rows;
            float scale = Math.min(cellWidth, cellHeight) * 0.65F / size;
            GlStateManager.color(1, 1, 1, 1);
            GlStateManager.enableColorMaterial();
            GlStateManager.pushMatrix();
            GlStateManager.translate((cell % POSE_COLUMNS + 0.5F) * cellWidth, (cell / POSE_COLUMNS + 0.8F) * cellHeight, 200);
            GlStateManager.scale(scale, -scale, scale);
            RenderHelper.enableStandardItemLighting();
            GlStateManager.rotate(pitch, 1, 0, 0);
            GlStateManager.rotate(yaw, 0, 1, 0);
            model.run();
            GlStateManager.popMatrix();
            RenderHelper.disableStandardItemLighting();
            GlStateManager.disableRescaleNormal();
            GlStateManager.setActiveTexture(OpenGlHelper.lightmapTexUnit);
            GlStateManager.disableTexture2D();
            GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
            cell++;
        }

        @Override
        public boolean doesGuiPauseGame() {
            return false;
        }
    }
}
