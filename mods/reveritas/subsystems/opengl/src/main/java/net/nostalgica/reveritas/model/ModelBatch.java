package net.nostalgica.reveritas.model;

import static org.taumc.celeritas.lwjgl.LWJGLServiceProvider.LWJGL;

import java.nio.ByteBuffer;
import java.util.List;
import net.minecraft.client.model.ModelBox;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.nostalgica.reveritas.state.StateMemoryInstaller;
import org.apache.logging.log4j.LogManager;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL32;
import org.lwjgl.opengl.GL44;
import org.lwjgl.opengl.GLContext;
import org.lwjgl.opengl.GLSync;
import org.lwjgl.opengl.StateMemory;
import org.embeddedt.embeddium.impl.render.ShaderModBridge;
import org.taumc.celeritas.impl.render.model.ModelQuads;

public final class ModelBatch {
    private static final String MIXIN = "net.nostalgica.reveritas.mixin.Models_ModelRenderer";
    private static final int FLOATS = 8;
    private static final int STRIDE = FLOATS * 4;
    private static final int SECTIONS = 4;
    private static final int SECTION_VERTICES = (8 << 20) / STRIDE;
    private static final int DEPTH = 32;

    private static boolean tried, usable;
    private static int vertexArray;
    private static ByteBuffer vertices;
    private static long address;
    private static final GLSync[] fences = new GLSync[SECTIONS];
    private static final float[][] matrices = new float[DEPTH][12];
    private static final Runnable DRAW = ModelBatch::draw;
    private static int section, first, next;
    private static boolean normalize, rescale;

    private ModelBatch() {
    }

    public static boolean render(ModelRenderer part, float scale) {
        if (VulkanParts.isUsable()) return VulkanParts.render(part, scale);
        if (!StateMemoryInstaller.isRemembering() || !(tried ? usable : prepare()) || ShaderModBridge.areShadersEnabled()) return false;
        int count = count(part, scale, 0);
        if (count < 0) return false;
        if (count == 0) return true;
        float[] view = StateMemory.modelView();
        if (view == null || view[3] != 0 || view[7] != 0 || view[11] != 0 || view[15] != 1) return false;
        float[] matrix = matrices[0];
        for (int column = 0; column < 4; column++) System.arraycopy(view, column * 4, matrix, column * 3, 3);
        reserve(count);
        normalize = GL11.glIsEnabled(GL11.GL_NORMALIZE);
        rescale = GL11.glIsEnabled(GL12.GL_RESCALE_NORMAL);
        write(part, scale, 0);
        StateMemory.defer(DRAW);
        return true;
    }

    private static boolean prepare() {
        tried = true;
        if (Boolean.getBoolean("reveritas.separateModelParts") || !isKnown() || !GLContext.getCapabilities().OpenGL44) return false;
        long size = (long) SECTIONS * SECTION_VERTICES * STRIDE;
        int buffer = GL15.glGenBuffers();
        int access = GL30.GL_MAP_WRITE_BIT | GL44.GL_MAP_PERSISTENT_BIT | GL44.GL_MAP_COHERENT_BIT;
        vertexArray = GL30.glGenVertexArrays();
        GL30.glBindVertexArray(vertexArray);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, buffer);
        GL44.glBufferStorage(GL15.GL_ARRAY_BUFFER, size, access);
        ByteBuffer mapped = GL30.glMapBufferRange(GL15.GL_ARRAY_BUFFER, 0, size, access, null);
        GL13.glClientActiveTexture(GL13.GL_TEXTURE0);
        GL11.glVertexPointer(3, GL11.GL_FLOAT, STRIDE, 0);
        GL11.glTexCoordPointer(2, GL11.GL_FLOAT, STRIDE, 12);
        GL11.glNormalPointer(GL11.GL_FLOAT, STRIDE, 20);
        GL11.glEnableClientState(GL11.GL_VERTEX_ARRAY);
        GL11.glEnableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
        GL11.glEnableClientState(GL11.GL_NORMAL_ARRAY);
        GL30.glBindVertexArray(0);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
        if (mapped == null) {
            LogManager.getLogger("Reveritas").warn("Drawing model parts separately, because the driver gave no memory for them");
            return false;
        }
        vertices = mapped;
        address = LWJGL.memAddress(mapped);
        return usable = true;
    }

    static boolean isKnown() {
        return EssentialParts.isKnown() ? ModelQuads.isVanilla(ModelRenderer.class, MIXIN, EssentialParts.MIXIN) : ModelQuads.isVanilla(ModelRenderer.class, MIXIN);
    }

    private static int count(ModelRenderer part, float scale, int depth) {
        if (part.getClass() != ModelRenderer.class || depth == DEPTH) return -1;
        if (part.isHidden || !part.showModel) return 0;
        if (EssentialParts.isBent(part)) return -1;
        float[] mesh = ((JoinedPart) part).reveritas$getMesh(scale);
        if (mesh == null) return -1;
        int count = mesh.length / FLOATS;
        List<ModelRenderer> children = part.childModels;
        if (children != null) {
            for (int i = 0; i < children.size(); i++) {
                int more = count(children.get(i), scale, depth + 1);
                if (more < 0) return -1;
                count += more;
            }
        }
        return count > SECTION_VERTICES ? -1 : count;
    }

    private static void reserve(int count) {
        if (next + count <= (section + 1) * SECTION_VERTICES) return;
        StateMemory.before();
        fences[section] = GL32.glFenceSync(GL32.GL_SYNC_GPU_COMMANDS_COMPLETE, 0);
        section = (section + 1) % SECTIONS;
        GLSync fence = fences[section];
        if (fence != null) {
            while (GL32.glClientWaitSync(fence, GL32.GL_SYNC_FLUSH_COMMANDS_BIT, 1_000_000_000L) == GL32.GL_TIMEOUT_EXPIRED) ;
            GL32.glDeleteSync(fence);
            fences[section] = null;
        }
        first = next = section * SECTION_VERTICES;
    }

    private static void draw() {
        int count = next - first;
        int start = first;
        first = next;
        if (count == 0) return;
        int mode = GL11.glGetInteger(GL11.GL_MATRIX_MODE);
        if (mode != GL11.GL_MODELVIEW) GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPushMatrix();
        GL11.glLoadIdentity();
        GL30.glBindVertexArray(vertexArray);
        GL11.glDrawArrays(GL11.GL_QUADS, start, count);
        GL30.glBindVertexArray(0);
        GL11.glPopMatrix();
        if (mode != GL11.GL_MODELVIEW) GL11.glMatrixMode(mode);
    }

    private static void write(ModelRenderer part, float scale, int depth) {
        if (part.isHidden || !part.showModel) return;
        float[] m = matrices[depth];
        translate(m, part.offsetX, part.offsetY, part.offsetZ);
        translate(m, part.rotationPointX * scale, part.rotationPointY * scale, part.rotationPointZ * scale);
        if (part.rotateAngleZ != 0) turn(m, 0, 3, part.rotateAngleZ);
        if (part.rotateAngleY != 0) turn(m, 6, 0, part.rotateAngleY);
        if (part.rotateAngleX != 0) turn(m, 3, 6, part.rotateAngleX);
        put(m, ((JoinedPart) part).reveritas$getMesh(scale));
        List<ModelRenderer> children = part.childModels;
        if (children == null) return;
        for (int i = 0; i < children.size(); i++) {
            System.arraycopy(m, 0, matrices[depth + 1], 0, 12);
            write(children.get(i), scale, depth + 1);
        }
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

    private static void put(float[] m, float[] mesh) {
        float m0 = m[0], m1 = m[1], m2 = m[2], m3 = m[3], m4 = m[4], m5 = m[5], m6 = m[6], m7 = m[7], m8 = m[8], m9 = m[9], m10 = m[10], m11 = m[11];
        float n0 = m4 * m8 - m5 * m7, n1 = m5 * m6 - m3 * m8, n2 = m3 * m7 - m4 * m6;
        float n3 = m2 * m7 - m1 * m8, n4 = m0 * m8 - m2 * m6, n5 = m1 * m6 - m0 * m7;
        float n6 = m1 * m5 - m2 * m4, n7 = m2 * m3 - m0 * m5, n8 = m0 * m4 - m1 * m3;
        float determinant = m0 * n0 + m1 * n1 + m2 * n2;
        float inverse = determinant == 0 ? 0 : 1 / determinant;
        if (rescale && !normalize) inverse = Math.signum(determinant) / (float) Math.sqrt(n6 * n6 + n7 * n7 + n8 * n8);
        long at = address + (long) next * STRIDE;
        next += mesh.length / FLOATS;
        for (int quad = 0; quad < mesh.length; quad += FLOATS * 4) {
            float a = mesh[quad + 5], b = mesh[quad + 6], c = mesh[quad + 7];
            float nx = (n0 * a + n3 * b + n6 * c) * inverse, ny = (n1 * a + n4 * b + n7 * c) * inverse, nz = (n2 * a + n5 * b + n8 * c) * inverse;
            if (normalize) {
                float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
                if (length > 0) {
                    nx /= length;
                    ny /= length;
                    nz /= length;
                }
            }
            for (int i = quad; i < quad + FLOATS * 4; i += FLOATS, at += STRIDE) {
                float x = mesh[i], y = mesh[i + 1], z = mesh[i + 2];
                LWJGL.memPutFloat(at, m0 * x + m3 * y + m6 * z + m9);
                LWJGL.memPutFloat(at + 4, m1 * x + m4 * y + m7 * z + m10);
                LWJGL.memPutFloat(at + 8, m2 * x + m5 * y + m8 * z + m11);
                LWJGL.memPutFloat(at + 12, mesh[i + 3]);
                LWJGL.memPutFloat(at + 16, mesh[i + 4]);
                LWJGL.memPutFloat(at + 20, nx);
                LWJGL.memPutFloat(at + 24, ny);
                LWJGL.memPutFloat(at + 28, nz);
            }
        }
    }

    public static float[] mesh(List<ModelBox> boxes, float scale) {
        for (ModelBox box : boxes) {
            if (!ModelQuads.canJoin(box)) return null;
        }
        return build(boxes, scale);
    }

    private static float[] build(List<ModelBox> boxes, float scale) {
        BufferBuilder buffer = new BufferBuilder(0x1000);
        buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.OLDMODEL_POSITION_TEX_NORMAL);
        for (ModelBox box : boxes) ModelQuads.write(box, buffer, scale);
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
}
