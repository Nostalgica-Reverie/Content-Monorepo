package net.nostalgica.reveritas.blockentity;

import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;

abstract class InstancedModel<T extends TileEntity> {
    static final float SCALE = 0.0625F, PI = (float) Math.PI;

    private static final ModelBase EMPTY = new ModelBase() {
    };

    final Class<? extends TileEntitySpecialRenderer<?>> renderer;

    InstancedModel(Class<? extends TileEntitySpecialRenderer<?>> renderer) {
        this.renderer = renderer;
    }

    abstract boolean canDraw(T tileEntity);

    abstract ResourceLocation texture(T tileEntity, TileEntitySpecialRenderer<?> renderer);

    abstract void render(T tileEntity, float x, float y, float z, float partialTicks);

    boolean isTwoSided() {
        return false;
    }

    static ModelRenderer group(ModelRenderer... parts) {
        ModelRenderer group = new ModelRenderer(EMPTY);
        for (ModelRenderer part : parts) group.addChild(part);
        return group;
    }

    static void place(ModelRenderer part, float x, float y, float z) {
        part.offsetX = x;
        part.offsetY = y;
        part.offsetZ = z;
    }

    static void move(ModelRenderer part, float x, float y, float z) {
        part.rotationPointX += x;
        part.rotationPointY += y;
        part.rotationPointZ += z;
    }
}
