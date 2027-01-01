package net.nostalgica.benchmark;

import net.minecraft.block.Block;
import net.minecraft.block.BlockBed;
import net.minecraft.block.BlockBanner;
import net.minecraft.block.BlockChest;
import net.minecraft.block.BlockEnderChest;
import net.minecraft.block.BlockShulkerBox;
import net.minecraft.block.BlockStandingSign;
import net.minecraft.block.BlockWallSign;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.EntityHanging;
import net.minecraft.entity.item.EntityItemFrame;
import net.minecraft.entity.item.EntityPainting;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.ItemBanner;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityBanner;
import net.minecraft.tileentity.TileEntityBed;
import net.minecraft.tileentity.TileEntitySign;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;

final class StorageScene {
    static final int TICKS = 240;
    private static final int DISTANCE = 6;
    private static final int COLUMNS = 20;
    private static final int SIGN_ROWS = 5;
    private static final int STORAGE_ROWS = 20;
    private static final int HANGING_COLUMNS = 3;
    private static final int FIRST_ID = -5_000_000;
    private static final int ROTATIONS = 16;
    private static final int LOOKS_DISTANCE = 5;
    private static final int CRACK = 6;
    private static final int FRAMES = 13;
    private static final int FIRST_FRAME = -6_000_000;
    private static final String LIVE = System.getProperty("benchmark.live", "");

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
                    if (LIVE.equals("banners")) {
                        banner(pos, column);
                        continue;
                    }
                    mc.world.setBlockState(pos, storage[column % storage.length]);
                    if (LIVE.equals("lids")) use(pos, 1);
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

    private void banner(BlockPos pos, int index) {
        if (index % 5 == 4) {
            mc.world.setBlockState(pos, Blocks.ENCHANTING_TABLE.getDefaultState());
            return;
        }
        color(pos, Blocks.STANDING_BANNER.getDefaultState().withProperty(BlockBanner.ROTATION, 4 + index % 3), index);
    }

    private void color(BlockPos pos, IBlockState state, int color) {
        mc.world.setBlockState(pos, state);
        ((TileEntityBanner) mc.world.getTileEntity(pos)).setItemValues(ItemBanner.makeBanner(EnumDyeColor.byMetadata(color % 4 * 3 + 1), null), false);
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

    void pose() {
        mc.player.rotationYaw = 90;
        mc.player.rotationPitch = 5;
        BlockPos corner = new BlockPos(mc.player).add(-LOOKS_DISTANCE, 0, -ROTATIONS / 2);
        for (int rotation = 0; rotation < ROTATIONS; rotation++) {
            sign(corner.add(-rotation % 2, 0, rotation), Blocks.STANDING_SIGN.getDefaultState().withProperty(BlockStandingSign.ROTATION, rotation), rotation % 4 == 3 ? "" : "Turn " + rotation);
        }
        BlockPos wall = corner.up(2);
        for (int i = 0; i < EnumFacing.HORIZONTALS.length; i++) {
            EnumFacing facing = EnumFacing.HORIZONTALS[i];
            sign(wall.add(0, 0, i * 2), Blocks.WALL_SIGN.getDefaultState().withProperty(BlockWallSign.FACING, facing), facing.getName());
            BlockPos chest = wall.add(-1, 1, i * 4);
            mc.world.setBlockState(chest, Blocks.CHEST.getDefaultState().withProperty(BlockChest.FACING, facing));
            mc.world.setBlockState(chest.offset(facing.rotateY()), Blocks.CHEST.getDefaultState().withProperty(BlockChest.FACING, facing));
            mc.world.setBlockState(chest.up(2), Blocks.TRAPPED_CHEST.getDefaultState().withProperty(BlockChest.FACING, facing));
            mc.world.setBlockState(chest.add(0, 2, 2), Blocks.ENDER_CHEST.getDefaultState().withProperty(BlockEnderChest.FACING, facing));
        }
        frames(corner.up());
        IBlockState front = Blocks.WALL_SIGN.getDefaultState().withProperty(BlockWallSign.FACING, EnumFacing.EAST);
        BlockPos cracked = wall.add(0, 0, EnumFacing.HORIZONTALS.length * 2);
        sign(cracked, front, "Cracked");
        mc.renderGlobal.sendBlockBreakProgress(FIRST_ID, cracked, CRACK);
        mc.renderGlobal.sendBlockBreakProgress(FIRST_ID - 1, wall.add(-1, 1, 0), CRACK);
        mc.renderGlobal.sendBlockBreakProgress(FIRST_ID - 2, wall.add(-1, 1, 8).offset(EnumFacing.HORIZONTALS[2].rotateY()), CRACK);
        sign(cracked.add(0, 0, 2), front, "Edited").lineBeingEdited = 0;
        sign(cracked.add(0, 0, 4), front, "");
    }

    private void frames(BlockPos corner) {
        for (int i = 0; i < FRAMES; i++) {
            EnumFacing facing = i < 8 ? EnumFacing.HORIZONTALS[i % 4] : EnumFacing.EAST;
            frame(corner.add(0, 0, i), i, facing, i < 4 ? ItemStack.EMPTY : i < 8 ? new ItemStack(Items.DIAMOND) : i < 10 ? new ItemStack(Items.FILLED_MAP) : new ItemStack(Items.IRON_PICKAXE)).setGlowing(i == 11);
        }
    }

    private EntityItemFrame frame(BlockPos pos, int index, EnumFacing facing, ItemStack item) {
        EntityItemFrame frame = new EntityItemFrame(mc.world, pos, facing);
        frame.setDisplayedItem(item);
        mc.world.addEntityToWorld(FIRST_FRAME - index, frame);
        return frame;
    }

    private TileEntitySign sign(BlockPos pos, IBlockState state, String text) {
        mc.world.setBlockState(pos, state);
        TileEntitySign sign = (TileEntitySign) mc.world.getTileEntity(pos);
        Benchmark.check(sign != null, "no sign at " + pos);
        sign.signText[0] = new TextComponentString(text);
        if (!text.isEmpty()) {
            sign.signText[1] = new TextComponentString("\u00a7cRed \u00a79Blue \u00a7aGreen");
            sign.signText[2] = new TextComponentString("\u00a7lBold \u00a7r\u00a7oItalic");
            sign.signText[3] = new TextComponentString("\u00a7nUnder \u00a7e\u00a7mStrike");
        }
        return sign;
    }

    void captureLooks() {
        save("benchmark-looks-");
    }

    void change() {
        BlockPos wall = new BlockPos(mc.player).add(-LOOKS_DISTANCE, 2, -ROTATIONS / 2);
        mc.world.setBlockToAir(wall);
        sign(wall.add(0, 0, 2), Blocks.WALL_SIGN.getDefaultState().withProperty(BlockWallSign.FACING, EnumFacing.EAST), "Replaced");
        BlockPos frames = wall.down();
        mc.world.removeEntityFromWorld(FIRST_FRAME - 12);
        ((EntityItemFrame) mc.world.getEntityByID(FIRST_FRAME - 10)).setDisplayedItem(new ItemStack(Items.FILLED_MAP));
        ((EntityItemFrame) mc.world.getEntityByID(FIRST_FRAME - 9)).setDisplayedItem(ItemStack.EMPTY);
        frame(frames.add(0, 0, FRAMES), FRAMES, EnumFacing.EAST, ItemStack.EMPTY);
        mc.gameSettings.renderDistanceChunks += 2;
        mc.refreshResources();
    }

    void captureChanged() {
        save("benchmark-changed-");
    }

    void poseBoxes() {
        mc.player.rotationYaw = 180;
        mc.player.rotationPitch = -15;
        BlockPos corner = boxes();
        Block[] shulkers = {Blocks.WHITE_SHULKER_BOX, Blocks.LIME_SHULKER_BOX, Blocks.SILVER_SHULKER_BOX, Blocks.BLUE_SHULKER_BOX, Blocks.ORANGE_SHULKER_BOX, Blocks.BLACK_SHULKER_BOX};
        for (EnumFacing facing : EnumFacing.VALUES) {
            mc.world.setBlockState(corner.add(facing.getIndex() * 2, 2, -1), shulkers[facing.getIndex()].getDefaultState().withProperty(BlockShulkerBox.FACING, facing));
        }
        for (int i = 0; i < EnumFacing.HORIZONTALS.length; i++) {
            EnumFacing facing = EnumFacing.HORIZONTALS[i];
            color(corner.add(i * 2 + 1, 2, -1), Blocks.WALL_BANNER.getDefaultState().withProperty(BlockBanner.FACING, facing), i);
            color(corner.add(i * 2 + 1, 0, -3), Blocks.STANDING_BANNER.getDefaultState().withProperty(BlockBanner.ROTATION, i * 3), i + 1);
            mc.world.setBlockState(corner.add(i * 3 + 1, 1, -3), Blocks.ENCHANTING_TABLE.getDefaultState());
            BlockPos foot = corner.add(i * 3, 0, 0);
            IBlockState bed = Blocks.BED.getDefaultState().withProperty(BlockBed.FACING, facing);
            bed(foot, bed.withProperty(BlockBed.PART, BlockBed.EnumPartType.FOOT), i);
            bed(foot.offset(facing), bed.withProperty(BlockBed.PART, BlockBed.EnumPartType.HEAD), i);
            BlockPos chest = corner.add(i * 3, 4, -2);
            IBlockState large = (i % 2 == 0 ? Blocks.CHEST : Blocks.TRAPPED_CHEST).getDefaultState().withProperty(BlockChest.FACING, facing);
            mc.world.setBlockState(chest, large);
            mc.world.setBlockState(chest.offset(facing.rotateY()), large);
            mc.world.setBlockState(corner.add(i * 2, 6, -2), Blocks.TRAPPED_CHEST.getDefaultState().withProperty(BlockChest.FACING, facing));
            mc.world.setBlockState(corner.add(i * 2 + 1, 6, -2), Blocks.ENDER_CHEST.getDefaultState().withProperty(BlockEnderChest.FACING, facing));
        }
    }

    private BlockPos boxes() {
        return new BlockPos(mc.player).add(-5, 0, -4);
    }

    private void bed(BlockPos pos, IBlockState state, int color) {
        mc.world.setBlockState(pos, state);
        ((TileEntityBed) mc.world.getTileEntity(pos)).setColor(EnumDyeColor.byMetadata(color * 5));
    }

    void use(int players) {
        BlockPos corner = boxes();
        for (EnumFacing facing : EnumFacing.VALUES) use(corner.add(facing.getIndex() * 2, 2, -1), players);
        for (int i = 0; i < EnumFacing.HORIZONTALS.length; i += 3) {
            BlockPos chest = corner.add(i * 3, 4, -2);
            use(chest, players);
            use(chest.offset(EnumFacing.HORIZONTALS[i].rotateY()), players);
        }
        for (int i = 0; i < 4; i++) use(corner.add(i, 6, -2), players);
    }

    private void use(BlockPos pos, int players) {
        TileEntity tileEntity = mc.world.getTileEntity(pos);
        Benchmark.check(tileEntity != null, "nothing to open at " + pos);
        tileEntity.receiveClientEvent(1, players);
    }

    void breakHalf() {
        BlockPos corner = boxes();
        mc.world.setBlockToAir(corner.add(3, 4, -2));
        ((TileEntityBed) mc.world.getTileEntity(corner)).setColor(EnumDyeColor.LIME);
    }

    void captureBoxes(String state) {
        save("benchmark-boxes-" + state + "-");
    }

    void capture() {
        save("benchmark-storage-");
    }

    private void save(String name) {
        ScreenShotHelper.saveScreenshot(mc.gameDir, name + System.getProperty("keytrace.playtest") + ".png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
    }
}
