package net.nostalgica.reveritas.model;

import static org.taumc.celeritas.lwjgl.LWJGLServiceProvider.LWJGL;

import com.google.common.io.Resources;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.model.ModelRenderer;
import org.apache.logging.log4j.LogManager;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL31;
import org.lwjgl.opengl.GL32;
import org.lwjgl.opengl.GL44;
import org.lwjgl.opengl.GLContext;
import org.lwjgl.opengl.GLSync;
import org.lwjgl.opengl.StateMemory;

final class PosedParts {
    private static final int MESH_VERTICES = 1 << 18;
    private static final int STRIDE = PartMesh.FLOATS * 4;
    private static final int POSE = 80, CORNERS = 36;
    private static final int SECTIONS = 4, SECTION_PARTS = 1 << 15, MODEL_PARTS = 1 << 10;
    private static final int LIGHTING = 1, LIGHT0 = 2, LIGHT1 = 4, COLOR_MATERIAL = 8, NORMALIZE = 16, RESCALE = 32;

    private static final Map<PartMesh, PartMesh> placed = new HashMap<>();
    private static final GLSync[] fences = new GLSync[SECTIONS];
    private static final Runnable DRAW = PosedParts::draw;

    private static int program, vertexArray, meshes;
    private static int[] storage;
    private static ByteBuffer poseMemory;
    private static long poseAddress;
    private static int meshEnd, generation;
    private static int section, first, next, flags;
    private static float[] color, light;

    private PosedParts() {
    }

    static boolean prepare() {
        if (!GLContext.getCapabilities().OpenGL44) return false;
        try {
            program = link();
        } catch (IOException | IllegalStateException e) {
            LogManager.getLogger("Reveritas").warn("Drawing model parts separately, because the shader for them doesn't work", e);
            return false;
        }
        meshes = GL15.glGenBuffers();
        GL15.glBindBuffer(GL31.GL_COPY_WRITE_BUFFER, meshes);
        GL44.glBufferStorage(GL31.GL_COPY_WRITE_BUFFER, (long) MESH_VERTICES * STRIDE, GL44.GL_DYNAMIC_STORAGE_BIT);
        int poses = GL15.glGenBuffers();
        storage = new int[] {meshes, poses};
        poseMemory = map(poses);
        GL15.glBindBuffer(GL31.GL_COPY_WRITE_BUFFER, 0);
        if (poseMemory == null) return false;
        poseAddress = LWJGL.memAddress(poseMemory);

        vertexArray = GL30.glGenVertexArrays();
        GL30.glBindVertexArray(vertexArray);
        GL30.glBindVertexArray(0);
        return true;
    }

    private static ByteBuffer map(int buffer) {
        long bytes = (long) SECTIONS * SECTION_PARTS * POSE;
        int access = GL30.GL_MAP_WRITE_BIT | GL44.GL_MAP_PERSISTENT_BIT | GL44.GL_MAP_COHERENT_BIT;
        GL15.glBindBuffer(GL31.GL_COPY_WRITE_BUFFER, buffer);
        GL44.glBufferStorage(GL31.GL_COPY_WRITE_BUFFER, bytes, access);
        return GL30.glMapBufferRange(GL31.GL_COPY_WRITE_BUFFER, 0, bytes, access, null);
    }

    private static int link() throws IOException {
        String source = Resources.toString(PosedParts.class.getResource("/assets/reveritas/shaders/parts.vsh"), StandardCharsets.UTF_8);
        int shader = GL20.glCreateShader(GL20.GL_VERTEX_SHADER);
        GL20.glShaderSource(shader, "#version 430 compatibility\n#define RADIAL_FOG " + GLContext.getCapabilities().GL_NV_fog_distance + "\n" + source);
        GL20.glCompileShader(shader);
        if (GL20.glGetShaderi(shader, GL20.GL_COMPILE_STATUS) == 0) throw new IllegalStateException(GL20.glGetShaderInfoLog(shader, 4096));
        int linked = GL20.glCreateProgram();
        GL20.glAttachShader(linked, shader);
        GL20.glLinkProgram(linked);
        if (GL20.glGetProgrami(linked, GL20.GL_LINK_STATUS) == 0) throw new IllegalStateException(GL20.glGetProgramInfoLog(linked, 4096));
        GL20.glDeleteShader(shader);
        return linked;
    }

    static boolean render(ModelRenderer part, float scale, float[][] matrices) {
        if (StateMemory.program() != 0) return false;
        reserve();
        flags = flag(GL11.GL_LIGHTING, LIGHTING) | flag(GL11.GL_LIGHT0, LIGHT0) | flag(GL11.GL_LIGHT1, LIGHT1)
            | flag(GL11.GL_COLOR_MATERIAL, COLOR_MATERIAL) | flag(GL11.GL_NORMALIZE, NORMALIZE) | flag(GL12.GL_RESCALE_NORMAL, RESCALE);
        color = StateMemory.color();
        light = StateMemory.light();
        int start = next;
        boolean complete = add(part, scale, matrices, 0, start + MODEL_PARTS);
        if (!complete) next = Math.max(start, first);
        if (next > first) StateMemory.defer(DRAW);
        return complete;
    }

    private static int flag(int name, int value) {
        return GL11.glIsEnabled(name) ? value : 0;
    }

    private static boolean add(ModelRenderer part, float scale, float[][] matrices, int depth, int limit) {
        if (part.getClass() != ModelRenderer.class || depth == matrices.length) return false;
        if (part.isHidden || !part.showModel) return true;
        if (EssentialParts.isBent(part)) return false;
        PartMesh mesh = ((JoinedPart) part).reveritas$getMesh(scale);
        if (mesh == null || next + mesh.boxes() > limit) return false;
        float[] m = matrices[depth];
        ModelBatch.pose(m, part, scale);
        if (mesh.vertices.length > 0) put(m, mesh);
        List<ModelRenderer> children = part.childModels;
        if (children == null) return true;
        for (int i = 0; i < children.size(); i++) {
            if (depth + 1 < matrices.length) System.arraycopy(m, 0, matrices[depth + 1], 0, 12);
            if (!add(children.get(i), scale, matrices, depth + 1, limit)) return false;
        }
        return true;
    }

    private static void put(float[] m, PartMesh mesh) {
        if (mesh.generation != generation) place(mesh);
        for (int box = 0; box < mesh.boxes(); box++, next++) {
            long at = poseAddress + (long) next * POSE;
            for (int row = 0; row < 3; row++, at += 16) {
                LWJGL.memPutFloat(at, m[row]);
                LWJGL.memPutFloat(at + 4, m[3 + row]);
                LWJGL.memPutFloat(at + 8, m[6 + row]);
                LWJGL.memPutFloat(at + 12, m[9 + row]);
            }
            for (int i = 0; i < 4; i++) LWJGL.memPutFloat(at + i * 4, color[i]);
            LWJGL.memPutFloat(at + 16, light[0]);
            LWJGL.memPutFloat(at + 20, light[1]);
            LWJGL.memPutInt(at + 24, flags);
            LWJGL.memPutInt(at + 28, mesh.place + box * PartMesh.BOX);
        }
    }

    private static void place(PartMesh mesh) {
        PartMesh same = placed.get(mesh);
        if (same == null) {
            if (meshEnd + mesh.count() > MESH_VERTICES) {
                StateMemory.before();
                if (next > first) draw();
                GL11.glFinish();
                placed.clear();
                meshEnd = 0;
                generation++;
            }
            FloatBuffer vertices = BufferUtils.createFloatBuffer(mesh.vertices.length);
            vertices.put(mesh.vertices).flip();
            GL15.glBindBuffer(GL31.GL_COPY_WRITE_BUFFER, meshes);
            GL15.glBufferSubData(GL31.GL_COPY_WRITE_BUFFER, (long) meshEnd * STRIDE, vertices);
            GL15.glBindBuffer(GL31.GL_COPY_WRITE_BUFFER, 0);
            mesh.place = meshEnd;
            meshEnd += mesh.count();
            placed.put(mesh, mesh);
            same = mesh;
        }
        mesh.place = same.place;
        mesh.generation = generation;
    }

    private static void reserve() {
        if (next + MODEL_PARTS <= (section + 1) * SECTION_PARTS) return;
        StateMemory.before();
        fences[section] = GL32.glFenceSync(GL32.GL_SYNC_GPU_COMMANDS_COMPLETE, 0);
        section = (section + 1) % SECTIONS;
        await(section);
        first = next = section * SECTION_PARTS;
    }

    private static void await(int section) {
        GLSync fence = fences[section];
        if (fence == null) return;
        while (GL32.glClientWaitSync(fence, GL32.GL_SYNC_FLUSH_COMMANDS_BIT, 1_000_000_000L) == GL32.GL_TIMEOUT_EXPIRED) ;
        GL32.glDeleteSync(fence);
        fences[section] = null;
    }

    private static void draw() {
        int count = next - first;
        int start = first;
        first = next;
        if (count == 0) return;
        StateMemory.drawOwn(program, vertexArray, storage, start * CORNERS, count * CORNERS);
    }
}
