package net.nostalgica.reveritas.model;

import java.nio.ByteBuffer;
import java.util.List;
import net.minecraft.client.model.ModelBox;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.nostalgica.reveritas.state.StateMemoryInstaller;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.StateMemory;
import org.embeddedt.embeddium.impl.render.ShaderModBridge;
import org.taumc.celeritas.impl.render.model.ModelQuads;

public final class ModelBatch {
    private static final String MIXIN = "net.nostalgica.reveritas.mixin.Models_ModelRenderer";
    private static final int DEPTH = 32;

    private static final float[][] matrices = new float[DEPTH][12];
    private static boolean tried, usable;

    private ModelBatch() {
    }

    public static boolean render(ModelRenderer part, float scale) {
        if (VulkanParts.isUsable()) return VulkanParts.render(part, scale);
        if (!StateMemoryInstaller.isRemembering() || !(tried ? usable : prepare()) || ShaderModBridge.areShadersEnabled()) return false;
        float[] view = StateMemory.modelView();
        if (view == null || view[3] != 0 || view[7] != 0 || view[11] != 0 || view[15] != 1) return false;
        float[] matrix = matrices[0];
        for (int column = 0; column < 4; column++) System.arraycopy(view, column * 4, matrix, column * 3, 3);
        return PosedParts.render(part, scale, matrices);
    }

    private static boolean prepare() {
        tried = true;
        return usable = !Boolean.getBoolean("reveritas.separateModelParts") && isKnown() && PosedParts.prepare();
    }

    static boolean isKnown() {
        return EssentialParts.isKnown() ? ModelQuads.isVanilla(ModelRenderer.class, MIXIN, EssentialParts.MIXIN) : ModelQuads.isVanilla(ModelRenderer.class, MIXIN);
    }

    static void pose(float[] m, ModelRenderer part, float scale) {
        translate(m, part.offsetX, part.offsetY, part.offsetZ);
        translate(m, part.rotationPointX * scale, part.rotationPointY * scale, part.rotationPointZ * scale);
        if (part.rotateAngleZ != 0) turn(m, 0, 3, part.rotateAngleZ);
        if (part.rotateAngleY != 0) turn(m, 6, 0, part.rotateAngleY);
        if (part.rotateAngleX != 0) turn(m, 3, 6, part.rotateAngleX);
    }

    private static void translate(float[] m, float x, float y, float z) {
        if (x == 0 && y == 0 && z == 0) return;
        for (int row = 0; row < 3; row++) m[9 + row] += m[row] * x + m[3 + row] * y + m[6 + row] * z;
    }

    private static void turn(float[] m, int a, int b, float radians) {
        float sin = (float) Math.sin(radians), cos = (float) Math.cos(radians);
        for (int row = 0; row < 3; row++) {
            float from = m[a + row], to = m[b + row];
            m[a + row] = from * cos + to * sin;
            m[b + row] = to * cos - from * sin;
        }
    }

    public static PartMesh mesh(List<ModelBox> boxes, float scale) {
        for (ModelBox box : boxes) {
            if (!ModelQuads.canJoin(box)) return null;
        }
        return new PartMesh(build(boxes, scale));
    }

    private static float[] build(List<ModelBox> boxes, float scale) {
        BufferBuilder buffer = new BufferBuilder(0x1000);
        buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.OLDMODEL_POSITION_TEX_NORMAL);
        for (ModelBox box : boxes) ModelQuads.write(box, buffer, scale);
        buffer.finishDrawing();
        ByteBuffer bytes = buffer.getByteBuffer();
        int stride = buffer.getVertexFormat().getSize();
        float[] mesh = new float[(buffer.getVertexCount() + PartMesh.BOX - 1) / PartMesh.BOX * PartMesh.BOX * PartMesh.FLOATS];
        for (int vertex = 0; vertex < buffer.getVertexCount(); vertex++) {
            for (int i = 0; i < 5; i++) mesh[vertex * PartMesh.FLOATS + i] = bytes.getFloat(vertex * stride + i * 4);
            for (int i = 0; i < 3; i++) mesh[vertex * PartMesh.FLOATS + 5 + i] = bytes.get(vertex * stride + 20 + i) / 127.0F;
        }
        return mesh;
    }
}
