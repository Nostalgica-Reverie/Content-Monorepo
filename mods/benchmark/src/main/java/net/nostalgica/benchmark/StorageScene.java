package net.nostalgica.benchmark;

import net.minecraft.block.BlockChest;
import net.minecraft.block.BlockEnderChest;
import net.minecraft.block.BlockShulkerBox;
import net.minecraft.block.BlockStandingSign;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.EntityHanging;
import net.minecraft.entity.item.EntityItemFrame;
import net.minecraft.entity.item.EntityPainting;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntitySign;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;

/** A staircase of signs, chests and shulker boxes, with item frames and paintings beside it. Every row is in view. */
final class StorageScene {
    static final int TICKS = 240;
    private static final int DISTANCE = 6;
    private static final int COLUMNS = 20;
    private static final int SIGN_ROWS = 5;
    private static final int STORAGE_ROWS = 20;
    private static final int HANGING_COLUMNS = 3;
    private static final int FIRST_ID = -5_000_000;

    private final Minecraft mc = Minecraft.getMinecraft();
    private final FrameTimes frames = new FrameTimes();

    void place() {
        mc.world.setWorldTime(6000);
        if (Flight.RAIN) Flight.rain();
        mc.player.rotationYaw = -90;
        mc.player.rotationPitch = -15;
        IBlockState chest = Blocks.CHEST.getDefaultState().withProperty(BlockChest.FACING, EnumFacing.WEST);
        IBlockState trapped = Blocks.TRAPPED_CHEST.getDefaultState().withProperty(BlockChest.FACING, EnumFacing.WEST);
        IBlockState ender = Blocks.ENDER_CHEST.getDefaultState().withProperty(BlockEnderChest.FACING, EnumFacing.WEST);
        IBlockState purple = Blocks.PURPLE_SHULKER_BOX.getDefaultState().withProperty(BlockShulkerBox.FACING, EnumFacing.UP);
        IBlockState red = Blocks.RED_SHULKER_BOX.getDefaultState().withProperty(BlockShulkerBox.FACING, EnumFacing.WEST);
        IBlockState[] storage = {chest, chest, trapped, ender, chest, purple, trapped, trapped, red, ender};
        IBlockState sign = Blocks.STANDING_SIGN.getDefaultState().withProperty(BlockStandingSign.ROTATION, 4);
        BlockPos corner = new BlockPos(mc.player).add(DISTANCE, 0, -COLUMNS / 2);
        for (int row = 0; row < SIGN_ROWS + STORAGE_ROWS; row++) {
            for (int column = 0; column < COLUMNS; column++) {
                BlockPos pos = corner.add(row, row, column);
                mc.world.setBlockState(pos.down(), Blocks.STONE.getDefaultState());
                if (row >= SIGN_ROWS) {
                    mc.world.setBlockState(pos, storage[column % storage.length]);
                    continue;
                }
                mc.world.setBlockState(pos, sign);
                TileEntitySign text = (TileEntitySign) mc.world.getTileEntity(pos);
                Benchmark.check(text != null, "no sign at " + pos);
                for (int line = 0; line < text.signText.length; line++) text.signText[line] = new TextComponentString("Row " + row + " line " + line);
            }
            for (int column = 0; column < HANGING_COLUMNS; column++) {
                hang(corner.add(row, row, COLUMNS + 1 + column), row * HANGING_COLUMNS + column);
            }
        }
    }

    private void hang(BlockPos pos, int index) {
        mc.world.setBlockState(pos.east(), Blocks.STONE.getDefaultState());
        EntityHanging hanging;
        if (index % 3 == 2) {
            hanging = new EntityPainting(mc.world, pos, EnumFacing.WEST, "Kebab");
        } else {
            EntityItemFrame frame = new EntityItemFrame(mc.world, pos, EnumFacing.WEST);
            frame.setDisplayedItem(new ItemStack(index % 3 == 0 ? Items.DIAMOND : Items.IRON_PICKAXE));
            hanging = frame;
        }
        mc.world.addEntityToWorld(FIRST_ID - index, hanging);
    }

    void start() {
        frames.start();
    }

    void finish() {
        frames.stop(COLUMNS * STORAGE_ROWS + " chests and " + COLUMNS * SIGN_ROWS + " signs");
        mc.gameSettings.showDebugInfo = false;
    }

    void capture() {
        ScreenShotHelper.saveScreenshot(mc.gameDir, "benchmark-storage-" + System.getProperty("keytrace.playtest") + ".png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
    }
}
