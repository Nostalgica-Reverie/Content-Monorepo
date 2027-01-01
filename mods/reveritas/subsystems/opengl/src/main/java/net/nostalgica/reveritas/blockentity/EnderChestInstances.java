package net.nostalgica.reveritas.blockentity;

import net.minecraft.client.model.ModelChest;
import net.minecraft.client.renderer.tileentity.TileEntityEnderChestRenderer;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.tileentity.TileEntityEnderChest;
import net.minecraft.util.ResourceLocation;

final class EnderChestInstances extends InstancedModel<TileEntityEnderChest> {
    private static final ResourceLocation TEXTURE = ChestInstances.texture("ender");

    private final LidModel model = new LidModel(new ModelChest());

    EnderChestInstances() {
        super(TileEntityEnderChestRenderer.class);
    }

    @Override
    boolean canDraw(TileEntityEnderChest chest) {
        return LidModel.isFacing(chest.getBlockMetadata());
    }

    @Override
    ResourceLocation texture(TileEntityEnderChest chest, TileEntitySpecialRenderer<?> renderer) {
        return TEXTURE;
    }

    @Override
    void render(TileEntityEnderChest chest, float x, float y, float z, float partialTicks) {
        this.model.render(x, y, z, chest.getBlockMetadata(), chest.prevLidAngle + (chest.lidAngle - chest.prevLidAngle) * partialTicks);
    }
}
