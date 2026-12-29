package org.taumc.celeritas.mixin.features.render.model;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import net.minecraft.client.model.ModelBox;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.taumc.celeritas.impl.render.model.JoinedPart;
import org.taumc.celeritas.impl.render.model.ModelBatch;
import org.taumc.celeritas.impl.render.model.ModelQuads;

import java.util.List;

// Both injectors are optional, so that another mod can overwrite compileDisplayList.
@Mixin(ModelRenderer.class)
public abstract class ModelRendererMixin implements JoinedPart {
    @Shadow
    public List<ModelBox> cubeList;

    @Shadow
    private boolean compiled;

    @Unique
    private float[] celeritas$mesh;

    @Unique
    private boolean celeritas$meshBuilt;

    @Shadow
    private void compileDisplayList(float scale) {
    }

    @Override
    public float[] celeritas$getMesh(float scale) {
        if (!this.compiled) {
            this.compileDisplayList(scale);
            this.celeritas$meshBuilt = false;
        }
        if (!this.celeritas$meshBuilt) {
            this.celeritas$mesh = ModelBatch.mesh(this.cubeList, scale);
            this.celeritas$meshBuilt = true;
        }
        return this.celeritas$mesh;
    }

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void celeritas$renderJoined(float scale, CallbackInfo ci) {
        if (ModelBatch.render((ModelRenderer) (Object) this, scale)) ci.cancel();
    }

    @WrapOperation(
            method = "compileDisplayList",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/ModelBox;render(Lnet/minecraft/client/renderer/BufferBuilder;F)V"),
            require = 0
    )
    private void celeritas$joinQuads(ModelBox box, BufferBuilder buffer, float scale, Operation<Void> original, @Share("joining") LocalBooleanRef joining) {
        if (ModelQuads.canJoin(box)) {
            if (!joining.get()) {
                buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.OLDMODEL_POSITION_TEX_NORMAL);
                joining.set(true);
            }
            ModelQuads.write(box, buffer, scale);
        } else {
            celeritas$drawJoined(joining);
            original.call(box, buffer, scale);
        }
    }

    @Inject(
            method = "compileDisplayList",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GlStateManager;glEndList()V"),
            require = 0
    )
    private void celeritas$drawLastQuads(float scale, CallbackInfo ci, @Share("joining") LocalBooleanRef joining) {
        celeritas$drawJoined(joining);
    }

    @Unique
    private static void celeritas$drawJoined(LocalBooleanRef joining) {
        if (joining.get()) {
            joining.set(false);
            Tessellator.getInstance().draw();
        }
    }
}
