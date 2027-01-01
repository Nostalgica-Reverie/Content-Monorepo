package net.nostalgica.reveritas.blockentity;

import net.minecraft.client.model.ModelBanner;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.BannerTextures;
import net.minecraft.client.renderer.tileentity.TileEntityBannerRenderer;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.init.Blocks;
import net.minecraft.tileentity.TileEntityBanner;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;

final class BannerInstances extends InstancedModel<TileEntityBanner> {
    private static final float SMALLER = SCALE * 0.6666667F;

    private final ModelBanner model = new ModelBanner();
    private final ModelRenderer root = group(this.model.bannerSlate, this.model.bannerStand, this.model.bannerTop);

    BannerInstances() {
        super(TileEntityBannerRenderer.class);
        this.root.rotateAngleX = PI;
        this.model.bannerSlate.rotationPointY = -32;
    }

    @Override
    boolean canDraw(TileEntityBanner banner) {
        return true;
    }

    @Override
    ResourceLocation texture(TileEntityBanner banner, TileEntitySpecialRenderer<?> renderer) {
        return BannerTextures.BANNER_DESIGNS.getResourceLocation(banner.getPatternResourceLocation(), banner.getPatternList(), banner.getColorList());
    }

    @Override
    void render(TileEntityBanner banner, float x, float y, float z, float partialTicks) {
        BlockPos pos = banner.getPos();
        int metadata = banner.getBlockMetadata();
        float time = (float) (pos.getX() * 7 + pos.getY() * 9 + pos.getZ() * 13) + (float) banner.getWorld().getTotalWorldTime() + partialTicks;
        this.model.bannerSlate.rotateAngleX = (-0.0125F + 0.01F * MathHelper.cos(time * PI * 0.02F)) * PI;
        boolean stands = banner.getBlockType() == Blocks.STANDING_BANNER;
        this.model.bannerStand.showModel = stands;
        int angle = metadata == 2 ? 180 : metadata == 4 ? 90 : metadata == 5 ? -90 : 0;
        float turn = (float) -Math.toRadians(stands ? metadata * 360 / 16.0F : angle);
        this.root.rotateAngleY = turn;
        if (stands) {
            place(this.root, x + 0.5F, y + 0.5F, z + 0.5F);
        } else {
            place(this.root, x + 0.5F - 0.4375F * (float) Math.sin(turn), y - 0.16666667F - 0.3125F, z + 0.5F - 0.4375F * (float) Math.cos(turn));
        }
        this.root.render(SMALLER);
    }
}
