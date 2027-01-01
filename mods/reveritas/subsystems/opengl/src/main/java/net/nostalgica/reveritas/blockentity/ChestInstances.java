package net.nostalgica.reveritas.blockentity;

import net.minecraft.block.BlockChest;
import net.minecraft.client.model.ModelChest;
import net.minecraft.client.model.ModelLargeChest;
import net.minecraft.client.renderer.tileentity.TileEntityChestRenderer;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.util.ResourceLocation;
import org.taumc.celeritas.mixin.features.render.tileentity.TileEntityChestRendererAccessor;

final class ChestInstances extends InstancedModel<TileEntityChest> {
    private static final ResourceLocation NORMAL = texture("normal"), NORMAL_LARGE = texture("normal_double");
    private static final ResourceLocation TRAPPED = texture("trapped"), TRAPPED_LARGE = texture("trapped_double");
    private static final ResourceLocation CHRISTMAS = texture("christmas"), CHRISTMAS_LARGE = texture("christmas_double");

    private final LidModel single = new LidModel(new ModelChest()), large = new LidModel(new ModelLargeChest());

    ChestInstances() {
        super(TileEntityChestRenderer.class);
    }

    static ResourceLocation texture(String name) {
        return new ResourceLocation("textures/entity/chest/" + name + ".png");
    }

    @Override
    boolean canDraw(TileEntityChest chest) {
        return LidModel.isFacing(chest.getBlockMetadata());
    }

    @Override
    ResourceLocation texture(TileEntityChest chest, TileEntitySpecialRenderer<?> renderer) {
        chest.checkForAdjacentChests();
        if (chest.adjacentChestXNeg != null || chest.adjacentChestZNeg != null) return null;
        boolean isLarge = isLarge(chest);
        if (((TileEntityChestRendererAccessor) renderer).celeritas$isChristmas()) return isLarge ? CHRISTMAS_LARGE : CHRISTMAS;
        if (chest.getChestType() == BlockChest.Type.TRAP) return isLarge ? TRAPPED_LARGE : TRAPPED;
        return isLarge ? NORMAL_LARGE : NORMAL;
    }

    private static boolean isLarge(TileEntityChest chest) {
        return chest.adjacentChestXPos != null || chest.adjacentChestZPos != null;
    }

    @Override
    void render(TileEntityChest chest, float x, float y, float z, float partialTicks) {
        int metadata = chest.getBlockMetadata();
        float lid = chest.prevLidAngle + (chest.lidAngle - chest.prevLidAngle) * partialTicks;
        if (!isLarge(chest)) {
            this.single.render(x, y, z, metadata, lid);
            return;
        }
        if (metadata == 2 && chest.adjacentChestXPos != null) x++;
        if (metadata == 5 && chest.adjacentChestZPos != null) z++;
        this.large.render(x, y, z, metadata, lid);
    }
}
