package net.nostalgica.reveritas.blockentity;

import net.minecraft.client.model.ModelChest;
import net.minecraft.client.model.ModelRenderer;

final class LidModel {
    private final ModelChest model;
    private final ModelRenderer root;

    LidModel(ModelChest model) {
        this.model = model;
        this.root = InstancedModel.group(model.chestKnob, model.chestLid, model.chestBelow);
        this.root.rotateAngleX = InstancedModel.PI;
        InstancedModel.move(model.chestKnob, -8, -8, -8);
        InstancedModel.move(model.chestLid, -8, -8, -8);
        InstancedModel.move(model.chestBelow, -8, -8, -8);
    }

    static boolean isFacing(int metadata) {
        return metadata >= 2 && metadata <= 5;
    }

    void render(float x, float y, float z, int metadata, float lid) {
        float shut = 1 - lid;
        float turned = -(1 - shut * shut * shut) * InstancedModel.PI / 2;
        this.model.chestLid.rotateAngleX = turned;
        this.model.chestKnob.rotateAngleX = turned;
        int angle = metadata == 2 ? 180 : metadata == 4 ? 90 : metadata == 5 ? -90 : 0;
        this.root.rotateAngleY = (float) Math.toRadians(-angle);
        InstancedModel.place(this.root, x + 0.5F, y + 0.5F, z + 0.5F);
        this.root.render(InstancedModel.SCALE);
    }
}
