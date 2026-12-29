package net.nostalgica.reveritas.vulkan.gl;

import static org.lwjgl.system.MemoryUtil.memASCII;
import static org.lwjgl.system.MemoryUtil.memAddress;
import static org.lwjgl.system.MemoryUtil.memAlloc;
import static org.lwjgl.system.MemoryUtil.memGetInt;
import static org.lwjgl.system.MemoryUtil.memPutAddress;
import static org.lwjgl.system.MemoryUtil.memPutFloat;

import java.util.Random;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL20;

public final class SlotTests {
    private static final int SIZE = 64, SCENES = 60, STEPS = 400;
    private static final long MEMORY = memAddress(memAlloc(SIZE * SIZE * 4));

    private static VertexLayout.Draw[] shapes;
    private static int program;

    private SlotTests() {
    }

    public static void run() {
        GlFramebuffers.resizeDefault(SIZE, SIZE);
        GlFixed.glViewport(0, 0, SIZE, SIZE);
        shapes = new VertexLayout.Draw[] {shape(1), shape(2), shape(3)};
        program = program("#version 120\nvoid main() { gl_Position = gl_ModelViewProjectionMatrix * gl_Vertex; gl_FrontColor = vec4(abs(gl_NormalMatrix * gl_Normal), 1.0); }",
                "#version 120\nvoid main() { gl_FragColor = gl_Color; }");
        GlFixed.glEnable(GL11.GL_LIGHT0);
        GlFixed.glEnable(GL11.GL_DEPTH_TEST);
        GlFixed.glDepthFunc(GL11.GL_LEQUAL);
        GlFixed.glDisable(GL11.GL_BLEND);
        GlFixed.glDisable(GL11.GL_TEXTURE_2D);
        for (int i = 0; i < 4; i++) memPutFloat(MEMORY + i * 4L, new float[] {0.3f, 0.5f, 0.8f, 0f}[i]);
        GlFixed.nglLightfv(GL11.GL_LIGHT0, GL11.GL_POSITION, MEMORY);
        for (int seed = 0; seed < SCENES; seed++) {
            int[] shared = scene(seed, false), own = scene(seed, true);
            int colors = 0;
            for (int i = 0; i < shared.length; i++) {
                if (shared[i] != own[i]) throw new AssertionError("scene " + seed + " pixel " + i + ": " + Integer.toHexString(shared[i]) + " instead of " + Integer.toHexString(own[i]));
                if (i > 0 && shared[i] != shared[i - 1]) colors++;
            }
            if (colors < 100) throw new AssertionError("scene " + seed + " shows almost nothing");
        }
        GlFixed.glDisable(GL11.GL_LIGHTING);
        GlFixed.glDisable(GL11.GL_DEPTH_TEST);
        GlFixed.glDisable(GL11.GL_FOG);
        GlFixed.glDepthMask(true);
        GlFixed.glShadeModel(GL11.GL_SMOOTH);
        GlPrograms.glDeleteProgram(program);
        int error = GlGet.glGetError();
        if (error != 0) throw new AssertionError("raised 0x" + Integer.toHexString(error));
        System.out.println("matrix slots ok");
    }

    private static int[] scene(int seed, boolean own) {
        Random random = new Random(seed);
        GlFixed.glDepthMask(true);
        GlFramebuffers.glClear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
        GlFixed.glDisable(GL11.GL_LIGHTING);
        GlFixed.glDisable(GL11.GL_FOG);
        GlFixed.glShadeModel(GL11.GL_SMOOTH);
        GlCurrent.glColor4f(1f, 1f, 1f, 1f);
        GlCurrent.glNormal3f(0f, 0f, 1f);
        Matrices.glMatrixMode(GL11.GL_PROJECTION);
        Matrices.glLoadIdentity();
        Matrices.glOrtho(0, SIZE, 0, SIZE, -20, 20);
        Matrices.glMatrixMode(GL11.GL_MODELVIEW);
        Matrices.glLoadIdentity();
        for (int step = 0; step < STEPS; step++) {
            int kind = random.nextInt(12);
            if (kind == 0) toggle(GL11.GL_LIGHTING, random);
            if (kind == 1) toggle(GL11.GL_FOG, random);
            if (kind == 2) GlCurrent.glColor4f(random.nextFloat(), random.nextFloat(), random.nextFloat(), 1f);
            if (kind == 3 && random.nextInt(8) == 0) GlFramebuffers.glClear(GL11.GL_DEPTH_BUFFER_BIT);
            if (kind == 4) GlFixed.glDepthMask(random.nextInt(4) != 0);
            if (kind == 5) GlFixed.glShadeModel(random.nextBoolean() ? GL11.GL_FLAT : GL11.GL_SMOOTH);
            if (kind == 6) GlCurrent.glNormal3f(random.nextFloat(), random.nextFloat(), 1f);
            if (kind == 7) letter(random);
            boolean moves = random.nextInt(8) != 0;
            if (moves) {
                Matrices.glPushMatrix();
                Matrices.glTranslatef(random.nextInt(SIZE), random.nextInt(SIZE), random.nextInt(20) - 10);
                Matrices.glRotatef(random.nextInt(360), random.nextFloat(), random.nextFloat(), random.nextFloat());
                Matrices.glScalef(1f + random.nextFloat(), 1f, 0.5f + random.nextFloat());
            }
            VertexLayout.Draw shape = shapes[random.nextInt(shapes.length)];
            boolean shader = random.nextInt(6) == 0;
            if (shader) GlPrograms.glUseProgram(program);
            boolean twice = seed % 2 == 0 && random.nextInt(10) == 0;
            if (own) GlState.dirty = Dirty.ALL;
            if (own || twice) GlDraw.arrays(shape.array, shape.mode, shape.first, shape.count, 2, 0);
            else shape.run();
            if (shader) GlPrograms.glUseProgram(0);
            if (moves) Matrices.glPopMatrix();
        }
        GlFramebuffers.nglReadPixels(0, 0, SIZE, SIZE, GL12.GL_BGRA, GL11.GL_UNSIGNED_BYTE, MEMORY);
        int[] result = new int[SIZE * SIZE];
        for (int i = 0; i < result.length; i++) result[i] = memGetInt(MEMORY + i * 4L);
        return result;
    }

    private static void letter(Random random) {
        float x = random.nextInt(SIZE), y = random.nextInt(SIZE), z = random.nextInt(20) - 10;
        GlImmediate.glBegin(GL11.GL_QUADS);
        GlImmediate.glVertex3f(x, y, z);
        GlImmediate.glVertex3f(x + 5, y, z);
        GlImmediate.glVertex3f(x + 5, y + 5, z);
        GlImmediate.glVertex3f(x, y + 5, z);
        GlImmediate.glEnd();
    }

    private static void toggle(int capability, Random random) {
        if (random.nextBoolean()) GlFixed.glEnable(capability);
        else GlFixed.glDisable(capability);
    }

    private static VertexLayout.Draw shape(int size) {
        VertexLayout layout = VertexLayout.POSITION.with(Attr.NORMAL, 3);
        float[] corners = {0, 0, 1, 0, 1, 1, 0, 1};
        for (int v = 0; v < 8; v++) {
            float a = corners[v % 4 * 2] * size * 4, b = corners[v % 4 * 2 + 1] * size * 3;
            boolean side = v >= 4;
            long at = MEMORY + (long) v * layout.stride;
            put(at + layout.offsets[Attr.VERTEX], a, side ? 0 : b, side ? b : 0);
            put(at + layout.offsets[Attr.NORMAL], 0, side ? 1 : 0, side ? 0 : 1);
        }
        return layout.store(GL11.GL_QUADS, 8, MEMORY);
    }

    private static void put(long at, float x, float y, float z) {
        memPutFloat(at, x);
        memPutFloat(at + 4, y);
        memPutFloat(at + 8, z);
    }

    private static int program(String vertex, String fragment) {
        int name = GlPrograms.glCreateProgram();
        for (String source : new String[] {vertex, fragment}) {
            int shader = GlPrograms.glCreateShader(source == vertex ? GL20.GL_VERTEX_SHADER : GL20.GL_FRAGMENT_SHADER);
            memPutAddress(MEMORY, memAddress(memASCII(source)));
            GlPrograms.nglShaderSource(shader, 1, MEMORY, 0);
            GlPrograms.glCompileShader(shader);
            GlPrograms.glAttachShader(name, shader);
        }
        GlPrograms.glLinkProgram(name);
        GlPrograms.nglGetProgramiv(name, GL20.GL_LINK_STATUS, MEMORY);
        if (memGetInt(MEMORY) == 0) throw new AssertionError("test program does not link");
        return name;
    }
}
