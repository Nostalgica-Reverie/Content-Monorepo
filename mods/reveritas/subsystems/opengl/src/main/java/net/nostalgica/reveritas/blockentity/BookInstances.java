package net.nostalgica.reveritas.blockentity;

import net.minecraft.client.model.ModelBook;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.tileentity.TileEntityEnchantmentTableRenderer;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.tileentity.TileEntityEnchantmentTable;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.MathHelper;

final class BookInstances extends InstancedModel<TileEntityEnchantmentTable> {
    private static final ResourceLocation TEXTURE = new ResourceLocation("textures/entity/enchanting_table_book.png");

    private final ModelBook model = new ModelBook();
    private final ModelRenderer tilted = group(this.model.coverRight, this.model.coverLeft, this.model.bookSpine, this.model.pagesRight,
        this.model.pagesLeft, this.model.flippingPageRight, this.model.flippingPageLeft);
    private final ModelRenderer root = group(this.tilted);

    BookInstances() {
        super(TileEntityEnchantmentTableRenderer.class);
        this.tilted.rotateAngleZ = (float) Math.toRadians(80);
    }

    @Override
    boolean canDraw(TileEntityEnchantmentTable table) {
        return true;
    }

    @Override
    ResourceLocation texture(TileEntityEnchantmentTable table, TileEntitySpecialRenderer<?> renderer) {
        return TEXTURE;
    }

    @Override
    void render(TileEntityEnchantmentTable table, float x, float y, float z, float partialTicks) {
        float time = table.tickCount + partialTicks;
        float turn = table.bookRotation - table.bookRotationPrev;
        while (turn >= PI) turn -= 2 * PI;
        while (turn < -PI) turn += 2 * PI;
        float flip = table.pageFlipPrev + (table.pageFlip - table.pageFlipPrev) * partialTicks;
        float spread = table.bookSpreadPrev + (table.bookSpread - table.bookSpreadPrev) * partialTicks;
        this.model.setRotationAngles(time, page(flip + 0.25F), page(flip + 0.75F), spread, 0, SCALE, null);
        this.root.rotateAngleY = -(table.bookRotationPrev + turn * partialTicks);
        place(this.root, x + 0.5F, y + 0.85F + MathHelper.sin(time * 0.1F) * 0.01F, z + 0.5F);
        this.root.render(SCALE);
    }

    private static float page(float flip) {
        return MathHelper.clamp((flip - MathHelper.fastFloor(flip)) * 1.6F - 0.3F, 0, 1);
    }
}
