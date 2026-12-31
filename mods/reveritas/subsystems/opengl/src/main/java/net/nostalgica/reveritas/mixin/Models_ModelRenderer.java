package net.nostalgica.reveritas.mixin;

import java.util.List;
import net.minecraft.client.model.ModelBox;
import net.minecraft.client.model.ModelRenderer;
import net.nostalgica.reveritas.model.JoinedPart;
import net.nostalgica.reveritas.model.ModelBatch;
import net.nostalgica.reveritas.model.PartMesh;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ModelRenderer.class)
public abstract class Models_ModelRenderer implements JoinedPart {
    @Shadow
    public List<ModelBox> cubeList;

    @Shadow
    private boolean compiled;

    @Unique
    private PartMesh reveritas$mesh;

    @Unique
    private boolean reveritas$meshBuilt;

    @Shadow
    private int displayList;

    @Shadow
    private void compileDisplayList(float scale) {
    }

    @Override
    public PartMesh reveritas$getMesh(float scale) {
        if (!this.compiled) {
            this.compileDisplayList(scale);
            this.reveritas$meshBuilt = false;
        }
        if (!this.reveritas$meshBuilt) {
            this.reveritas$mesh = ModelBatch.mesh(this.cubeList, scale);
            this.reveritas$meshBuilt = true;
        }
        return this.reveritas$mesh;
    }

    @Override
    public int reveritas$getList(float scale) {
        if (!this.compiled) this.compileDisplayList(scale);
        return this.displayList;
    }

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void reveritas$renderJoined(float scale, CallbackInfo ci) {
        if (ModelBatch.render((ModelRenderer) (Object) this, scale)) ci.cancel();
    }
}
