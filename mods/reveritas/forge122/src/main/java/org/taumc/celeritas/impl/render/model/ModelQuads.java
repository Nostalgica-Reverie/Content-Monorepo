package org.taumc.celeritas.impl.render.model;

import net.minecraft.client.model.ModelBox;
import net.minecraft.client.model.PositionTextureVertex;
import net.minecraft.client.model.TexturedQuad;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.math.Vec3d;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.transformer.meta.MixinMerged;
import org.taumc.celeritas.mixin.features.render.model.ModelBoxAccessor;
import org.taumc.celeritas.mixin.features.render.model.TexturedQuadAccessor;

import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.List;

public final class ModelQuads {
    private static final Logger LOGGER = LogManager.getLogger("Reveritas");
    private static final boolean ENABLED = isVanilla(ModelBox.class) && isVanilla(TexturedQuad.class);

    private ModelQuads() {
    }

    public static boolean canJoin(ModelBox box) {
        if (!ENABLED || box.getClass() != ModelBox.class) {
            return false;
        }
        for (TexturedQuad quad : ((ModelBoxAccessor) box).celeritas$getQuadList()) {
            if (quad.getClass() != TexturedQuad.class) {
                return false;
            }
        }
        return true;
    }

    public static void write(ModelBox box, BufferBuilder buffer, float scale) {
        for (TexturedQuad quad : ((ModelBoxAccessor) box).celeritas$getQuadList()) {
            PositionTextureVertex[] vertices = quad.vertexPositions;
            Vec3d toFirst = vertices[1].vector3D.subtractReverse(vertices[0].vector3D);
            Vec3d toThird = vertices[1].vector3D.subtractReverse(vertices[2].vector3D);
            Vec3d normal = toThird.crossProduct(toFirst).normalize();
            float sign = ((TexturedQuadAccessor) quad).celeritas$isNormalInverted() ? -1.0F : 1.0F;
            float normalX = sign * (float) normal.x;
            float normalY = sign * (float) normal.y;
            float normalZ = sign * (float) normal.z;
            for (int i = 0; i < 4; i++) {
                PositionTextureVertex vertex = vertices[i];
                buffer.pos(vertex.vector3D.x * (double) scale, vertex.vector3D.y * (double) scale, vertex.vector3D.z * (double) scale)
                        .tex(vertex.texturePositionX, vertex.texturePositionY)
                        .normal(normalX, normalY, normalZ)
                        .endVertex();
            }
        }
    }

    static float[] mesh(List<ModelBox> boxes, float scale) {
        BufferBuilder buffer = new BufferBuilder(0x1000);
        buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.OLDMODEL_POSITION_TEX_NORMAL);
        for (ModelBox box : boxes) write(box, buffer, scale);
        buffer.finishDrawing();
        ByteBuffer bytes = buffer.getByteBuffer();
        int stride = buffer.getVertexFormat().getSize();
        float[] mesh = new float[buffer.getVertexCount() * 8];
        for (int vertex = 0; vertex < buffer.getVertexCount(); vertex++) {
            for (int i = 0; i < 5; i++) mesh[vertex * 8 + i] = bytes.getFloat(vertex * stride + i * 4);
            for (int i = 0; i < 3; i++) mesh[vertex * 8 + 5 + i] = bytes.get(vertex * stride + 20 + i) / 127.0F;
        }
        return mesh;
    }

    /** Joined quads skip these classes' own drawing code, so a mod that changes it has to be left alone. */
    static boolean isVanilla(Class<?> type, String... known) {
        for (Method method : type.getDeclaredMethods()) {
            MixinMerged merged = method.getAnnotation(MixinMerged.class);
            if (merged != null && !merged.mixin().startsWith("org.taumc.celeritas.") && !Arrays.asList(known).contains(merged.mixin())) {
                LOGGER.info("Drawing model quads separately, because {} changes {}", merged.mixin(), type.getName());
                return false;
            }
        }
        return true;
    }
}
