package net.nostalgica.reveritas.blockentity;

import net.minecraft.block.BlockShulkerBox;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.model.ModelShulker;
import net.minecraft.client.renderer.entity.RenderShulker;
import net.minecraft.client.renderer.tileentity.TileEntityShulkerBoxRenderer;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.tileentity.TileEntityShulkerBox;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;

final class ShulkerBoxInstances extends InstancedModel<TileEntityShulkerBox> {
    private static final float SMALLER = SCALE * 0.9995F;

    private final ModelShulker model = new ModelShulker();
    private final ModelRenderer turned = group(this.model.base, this.model.lid), root = group(this.turned);
    private final float lidHeight;

    ShulkerBoxInstances() {
        super(TileEntityShulkerBoxRenderer.class);
        this.root.rotateAngleX = PI;
        move(this.model.base, 0, -16, 0);
        move(this.model.lid, 0, -16, 0);
        this.lidHeight = this.model.lid.rotationPointY;
    }

    @Override
    boolean canDraw(TileEntityShulkerBox box) {
        return box.getWorld().getBlockState(box.getPos()).getBlock() instanceof BlockShulkerBox;
    }

    @Override
    ResourceLocation texture(TileEntityShulkerBox box, TileEntitySpecialRenderer<?> renderer) {
        return RenderShulker.SHULKER_ENDERGOLEM_TEXTURE[box.getColor().getMetadata()];
    }

    @Override
    boolean isTwoSided() {
        return true;
    }

    @Override
    void render(TileEntityShulkerBox box, float x, float y, float z, float partialTicks) {
        IBlockState state = box.getWorld().getBlockState(box.getPos());
        EnumFacing facing = state.getBlock() instanceof BlockShulkerBox ? state.getValue(BlockShulkerBox.FACING) : EnumFacing.UP;
        this.turned.rotateAngleX = facing == EnumFacing.UP ? 0 : facing == EnumFacing.DOWN ? PI : PI / 2;
        this.turned.rotateAngleY = facing == EnumFacing.NORTH ? PI : facing == EnumFacing.WEST ? PI / 2 : facing == EnumFacing.EAST ? -PI / 2 : 0;
        float progress = box.getProgress(partialTicks);
        this.model.lid.rotationPointY = this.lidHeight - progress * 8;
        this.model.lid.rotateAngleY = progress * 1.5F * PI;
        place(this.root, x + 0.5F, y + 0.5F, z + 0.5F);
        this.root.render(SMALLER);
    }
}
