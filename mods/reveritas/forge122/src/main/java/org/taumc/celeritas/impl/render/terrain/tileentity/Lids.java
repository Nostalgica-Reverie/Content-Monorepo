package org.taumc.celeritas.impl.render.terrain.tileentity;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.tileentity.TileEntityEnderChest;
import net.minecraft.tileentity.TileEntityShulkerBox;

public final class Lids {
    private Lids() {
    }

    public static boolean isOpen(TileEntity tileEntity) {
        if (tileEntity instanceof TileEntityChest chest) {
            return chest.numPlayersUsing > 0 || chest.lidAngle > 0 || chest.prevLidAngle > 0;
        }
        if (tileEntity instanceof TileEntityEnderChest chest) {
            return chest.numPlayersUsing > 0 || chest.lidAngle > 0 || chest.prevLidAngle > 0;
        }
        return tileEntity instanceof TileEntityShulkerBox box
                && (box.getAnimationStatus() != TileEntityShulkerBox.AnimationStatus.CLOSED || box.getProgress(0) > 0 || box.getProgress(1) > 0);
    }
}
