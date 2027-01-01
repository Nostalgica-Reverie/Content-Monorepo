package net.nostalgica.reveritas.vulkan.gl;

import static org.lwjgl.system.MemoryUtil.memAddress;
import static org.lwjgl.system.MemoryUtil.memAlloc;
import static org.lwjgl.system.MemoryUtil.memGetInt;
import static org.lwjgl.system.MemoryUtil.memPutInt;

import java.util.Random;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

public final class TraceTests {
    private static final int SIZE = 64, SCENES = 150, STEPS = 30;
    private static final long MEMORY = memAddress(memAlloc(SIZE * SIZE * 4));
    private static final int[] SWITCHES = {GL11.GL_LIGHTING, GL11.GL_BLEND, GL11.GL_ALPHA_TEST, GL11.GL_TEXTURE_2D, GL11.GL_DEPTH_TEST};

    private static final int[] textures = new int[2];
    private static int shapes, built;
    private static boolean builds;

    private TraceTests() {
    }

    public static void run() {
        GlFramebuffers.resizeDefault(SIZE, SIZE);
        GlFixed.glViewport(0, 0, SIZE, SIZE);
        GlAttribs.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        Random pixels = new Random(3);
        for (int i = 0; i < textures.length; i++) {
            GlTextures.nglGenTextures(1, MEMORY);
            textures[i] = memGetInt(MEMORY);
            GlTextures.glBindTexture(GL11.GL_TEXTURE_2D, textures[i]);
            for (int p = 0; p < 16; p++) memPutInt(MEMORY + p * 4L, pixels.nextInt() | 0x40000000);
            GlTextures.nglTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, 4, 4, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, MEMORY);
            GlTextures.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
            GlTextures.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        }
        GlFixed.set(GL11.GL_LIGHT0, true);
        GlFixed.set(GL11.GL_COLOR_MATERIAL, true);
        shapes = GlLists.glGenLists(2);
        built = GlLists.glGenLists(1);
        compile(shapes, 3);
        compile(shapes + 1, 2);
        for (int seed = 0; seed < SCENES; seed++) replays(seed);
        noticesChangedLists();
        rejectsLeftovers();
        GlLists.glDeleteLists(shapes, 2);
        GlLists.glDeleteLists(built, 1);
        GlAttribs.glPopAttrib();
        for (int i = 0; i < textures.length; i++) memPutInt(MEMORY + i * 4L, textures[i]);
        GlTextures.nglDeleteTextures(textures.length, MEMORY);
        int error = GlGet.glGetError();
        if (error != 0) throw new AssertionError("raised 0x" + Integer.toHexString(error));
        System.out.println("recordings ok");
    }

    private static void replays(int seed) {
        builds = false;
        begin();
        draw(seed);
        int[] expected = end();
        begin();
        builds = seed % 3 == 0;
        long first = record(seed, true);
        int list = Trace.list();
        int[] whileRecording = end();
        builds = false;
        begin();
        long second = record(seed, false);
        end();
        begin();
        GlLists.glCallList(list);
        int[] replayed = end();
        if (first == 0 || first != second) throw new AssertionError("recording " + seed + " gave " + first + ", then " + second);
        same(expected, whileRecording, "recording " + seed);
        same(expected, replayed, "replaying " + seed);
        begin();
        long other = record(seed + SCENES, false);
        end();
        if (other == first) throw new AssertionError("recordings " + seed + " and " + (seed + SCENES) + " look the same");
        GlLists.glDeleteLists(list, 1);
    }

    private static void noticesChangedLists() {
        begin();
        long first = traced(() -> GlLists.glCallList(shapes));
        compile(shapes, 4);
        long second = traced(() -> GlLists.glCallList(shapes));
        end();
        if (first == 0 || second == 0 || first == second) throw new AssertionError("a changed list went unnoticed");
    }

    private static void rejectsLeftovers() {
        begin();
        if (traced(() -> GlFixed.set(GL11.GL_BLEND, !GlState.blend)) != 0) throw new AssertionError("kept a recording that changes blending");
        if (traced(() -> GlTextures.glBindTexture(GL11.GL_TEXTURE_2D, textures[1])) != 0) throw new AssertionError("kept a recording that changes the texture");
        if (traced(Matrices::glLoadIdentity) != 0) throw new AssertionError("kept a recording that replaces the matrix");
        end();
    }

    private static long traced(Runnable drawing) {
        Trace.start(Trace.key(), false);
        drawing.run();
        return Trace.stop();
    }

    private static long record(int seed, boolean keep) {
        Trace.start(Trace.key(), keep);
        GlGet.nglGetIntegerv(GL11.GL_LIST_INDEX, MEMORY);
        if (memGetInt(MEMORY) != 0) throw new AssertionError("the recording shows up as an open list");
        draw(seed);
        return Trace.stop();
    }

    private static void begin() {
        GlAttribs.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GlFramebuffers.glClear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
        Matrices.glMatrixMode(GL11.GL_PROJECTION);
        Matrices.glLoadIdentity();
        Matrices.glOrtho(0, SIZE, 0, SIZE, -20, 20);
        Matrices.glMatrixMode(GL11.GL_MODELVIEW);
        Matrices.glLoadIdentity();
        GlTextures.glBindTexture(GL11.GL_TEXTURE_2D, textures[0]);
        GlCurrent.glColor4f(1f, 1f, 1f, 1f);
    }

    private static int[] end() {
        GlAttribs.glPopAttrib();
        GlFramebuffers.nglReadPixels(0, 0, SIZE, SIZE, GL12.GL_BGRA, GL11.GL_UNSIGNED_BYTE, MEMORY);
        int[] result = new int[SIZE * SIZE];
        for (int i = 0; i < result.length; i++) result[i] = memGetInt(MEMORY + i * 4L);
        return result;
    }

    private static void same(int[] expected, int[] found, String what) {
        for (int i = 0; i < found.length; i++) {
            if (found[i] != expected[i]) throw new AssertionError(what + " pixel " + i + ": " + Integer.toHexString(found[i]) + " instead of " + Integer.toHexString(expected[i]));
        }
    }

    private static void draw(int seed) {
        Random random = new Random(seed);
        GlAttribs.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        for (int step = 0; step < STEPS; step++) {
            change(random);
            Matrices.glPushMatrix();
            Matrices.glTranslatef(random.nextInt(SIZE), random.nextInt(SIZE), random.nextInt(20) - 10);
            Matrices.glRotatef(random.nextInt(360), 0.2f, 0.3f, 1f);
            switch (random.nextInt(4)) {
                case 0 -> GlLists.glCallList(shapes + random.nextInt(2));
                case 1 -> {
                    int size = 1 + random.nextInt(3);
                    if (builds) compile(built, 2);
                    Matrices.glScalef(size, size, 1f);
                    shape(2);
                }
                default -> shape(1 + random.nextInt(4));
            }
            Matrices.glPopMatrix();
        }
        GlAttribs.glPopAttrib();
    }

    private static void change(Random random) {
        switch (random.nextInt(4)) {
            case 0 -> {
                int capability = SWITCHES[random.nextInt(SWITCHES.length)];
                if (random.nextBoolean()) GlFixed.glEnable(capability);
                else GlFixed.glDisable(capability);
            }
            case 1 -> GlTextures.glBindTexture(GL11.GL_TEXTURE_2D, textures[random.nextInt(2)]);
            case 2 -> GlCurrent.glColor4f(random.nextFloat(), random.nextFloat(), 1f, random.nextFloat());
            default -> GlFixed.glBlendFunc(GL11.GL_SRC_ALPHA, random.nextBoolean() ? GL11.GL_ONE : GL11.GL_ONE_MINUS_SRC_ALPHA);
        }
    }

    private static void compile(int list, int size) {
        GlLists.glNewList(list, GL11.GL_COMPILE);
        shape(size);
        GlLists.glEndList();
    }

    private static void shape(int size) {
        GlImmediate.glBegin(GL11.GL_QUADS);
        GlImmediate.attribute(Attr.NORMAL, 3, 0f, 0f, 1f, 1f);
        for (int v = 0; v < 4; v++) {
            int x = v == 1 || v == 2 ? 1 : 0, y = v >= 2 ? 1 : 0;
            GlImmediate.attribute(Attr.TEXCOORD0, 2, x, y, 0f, 1f);
            GlImmediate.glVertex3f(x * size * 5, y * size * 4, 0f);
        }
        GlImmediate.glEnd();
    }
}
