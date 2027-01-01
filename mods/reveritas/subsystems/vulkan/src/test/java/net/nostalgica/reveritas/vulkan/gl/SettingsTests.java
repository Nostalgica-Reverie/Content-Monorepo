package net.nostalgica.reveritas.vulkan.gl;

import static org.lwjgl.system.MemoryUtil.memAddress;
import static org.lwjgl.system.MemoryUtil.memAlloc;
import static org.lwjgl.system.MemoryUtil.memGetInt;
import static org.lwjgl.system.MemoryUtil.memPutInt;

import java.util.Random;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

public final class SettingsTests {
    private static final int SIZE = 64, SCENES = 120, STEPS = 300;
    private static final long MEMORY = memAddress(memAlloc(SIZE * SIZE * 4));
    private static final int[] SWITCHES = {GL11.GL_LIGHTING, GL11.GL_LIGHT0, GL11.GL_LIGHT1, GL11.GL_COLOR_MATERIAL, GL11.GL_BLEND, GL11.GL_ALPHA_TEST, GL11.GL_FOG,
            GL12.GL_RESCALE_NORMAL, GL11.GL_NORMALIZE, GL11.GL_TEXTURE_2D};
    private static final int[] FILTERS = {GL11.GL_NEAREST, GL11.GL_LINEAR};
    private static final int[] TRACKED = {GL11.GL_AMBIENT_AND_DIFFUSE, GL11.GL_DIFFUSE, GL11.GL_EMISSION};

    private static final int[] textures = new int[3];
    private static int lists;

    private SettingsTests() {
    }

    public static void run() {
        GlFramebuffers.resizeDefault(SIZE, SIZE);
        GlFixed.glViewport(0, 0, SIZE, SIZE);
        GlAttribs.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        Random pixels = new Random(7);
        for (int i = 0; i < textures.length; i++) {
            GlTextures.nglGenTextures(1, MEMORY);
            textures[i] = memGetInt(MEMORY);
            GlTextures.glBindTexture(GL11.GL_TEXTURE_2D, textures[i]);
            for (int p = 0; p < 16; p++) memPutInt(MEMORY + p * 4L, pixels.nextInt() | 0x40000000);
            GlTextures.nglTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, 4, 4, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, MEMORY);
            GlTextures.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
            GlTextures.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        }
        GlFixed.glFogf(GL11.GL_FOG_DENSITY, 0.03f);
        lists = GlLists.glGenLists(3);
        for (int i = 0; i < 3; i++) {
            GlLists.glNewList(lists + i, GL11.GL_COMPILE);
            shape(i + 1);
            GlLists.glEndList();
        }
        for (int seed = 0; seed < SCENES; seed++) {
            int[] shared = scene(seed, false), own = scene(seed, true);
            int colors = 0;
            for (int i = 0; i < shared.length; i++) {
                if (shared[i] != own[i]) throw new AssertionError("settings scene " + seed + " pixel " + i + ": " + Integer.toHexString(shared[i]) + " instead of " + Integer.toHexString(own[i]));
                if (i > 0 && shared[i] != shared[i - 1]) colors++;
            }
            if (colors < 100) throw new AssertionError("settings scene " + seed + " shows almost nothing");
        }
        GlLists.glDeleteLists(lists, 3);
        GlAttribs.glPopAttrib();
        for (int i = 0; i < textures.length; i++) memPutInt(MEMORY + i * 4L, textures[i]);
        GlTextures.nglDeleteTextures(textures.length, MEMORY);
        int error = GlGet.glGetError();
        if (error != 0) throw new AssertionError("raised 0x" + Integer.toHexString(error));
        System.out.println("settings ok");
    }

    private static int[] scene(int seed, boolean own) {
        Random random = new Random(seed);
        GlAttribs.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        for (int texture : textures) {
            GlTextures.glBindTexture(GL11.GL_TEXTURE_2D, texture);
            GlTextures.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
            GlTextures.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        }
        GlFramebuffers.glClear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
        Matrices.glMatrixMode(GL11.GL_PROJECTION);
        Matrices.glLoadIdentity();
        Matrices.glOrtho(0, SIZE, 0, SIZE, -20, 20);
        Matrices.glMatrixMode(GL11.GL_MODELVIEW);
        Matrices.glLoadIdentity();
        for (int step = 0; step < STEPS; step++) {
            if (random.nextInt(3) == 0) {
                for (int i = random.nextInt(4); i >= 0; i--) change(random);
            } else if (random.nextBoolean()) {
                excursion(random, own);
            }
            Matrices.glPushMatrix();
            Matrices.glTranslatef(random.nextInt(SIZE), random.nextInt(SIZE), random.nextInt(20) - 10);
            Matrices.glRotatef(random.nextInt(4) * 90 + 20, 0.2f, 0.3f, 1f);
            if (own) GlState.dirty = Dirty.ALL;
            int list = lists + random.nextInt(3);
            if (random.nextInt(3) == 0) ModelParts.item(list, random.nextInt(3) == 0 ? random.nextInt() | 0x80000000 : -1);
            else if (random.nextInt(6) == 0) shape(1 + random.nextInt(3));
            else GlLists.glCallList(list);
            Matrices.glPopMatrix();
        }
        GlAttribs.glPopAttrib();
        GlFramebuffers.nglReadPixels(0, 0, SIZE, SIZE, GL12.GL_BGRA, GL11.GL_UNSIGNED_BYTE, MEMORY);
        int[] result = new int[SIZE * SIZE];
        for (int i = 0; i < result.length; i++) result[i] = memGetInt(MEMORY + i * 4L);
        return result;
    }

    private static void excursion(Random random, boolean own) {
        boolean saved = random.nextBoolean();
        if (saved) GlAttribs.glPushAttrib(random.nextBoolean() ? GL11.GL_ALL_ATTRIB_BITS : GL11.GL_ENABLE_BIT | GL11.GL_LIGHTING_BIT);
        int capability = SWITCHES[random.nextInt(SWITCHES.length)];
        boolean on = GlFixed.glIsEnabled(capability);
        GlFixed.set(capability, !on);
        GlTexture bound = GlState.textures[GlState.T_2D];
        GlTextures.glBindTexture(GL11.GL_TEXTURE_2D, textures[random.nextInt(3)]);
        int filter = GlState.textures[GlState.T_2D].minFilter;
        GlTextures.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, filter == GL11.GL_NEAREST ? GL11.GL_LINEAR : GL11.GL_NEAREST);
        if (saved) for (int i = random.nextInt(4); i > 0; i--) change(random);
        if (random.nextInt(4) == 0) {
            if (own) GlState.dirty = Dirty.ALL;
            GlLists.glCallList(lists);
        }
        if (!saved) {
            GlTextures.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, filter);
            GlTextures.glBindTexture(GL11.GL_TEXTURE_2D, bound == null ? 0 : bound.name);
            GlFixed.set(capability, on);
        } else {
            GlAttribs.glPopAttrib();
        }
    }

    private static void change(Random random) {
        switch (random.nextInt(12)) {
            case 0, 1, 2 -> GlFixed.set(SWITCHES[random.nextInt(SWITCHES.length)], random.nextInt(3) != 0);
            case 3 -> GlTextures.glBindTexture(GL11.GL_TEXTURE_2D, textures[random.nextInt(3)]);
            case 4 -> GlTextures.glTexParameteri(GL11.GL_TEXTURE_2D, random.nextBoolean() ? GL11.GL_TEXTURE_MIN_FILTER : GL11.GL_TEXTURE_MAG_FILTER, FILTERS[random.nextInt(2)]);
            case 5 -> GlFixed.light(GL11.GL_LIGHT0 + random.nextInt(2), GL11.GL_POSITION, random.nextInt(2), random.nextInt(2), 1f, random.nextInt(6) == 0 ? 1f : 0f);
            case 6 -> GlFixed.light(GL11.GL_LIGHT0 + random.nextInt(2), random.nextBoolean() ? GL11.GL_DIFFUSE : GL11.GL_SPECULAR, random.nextInt(2), random.nextInt(2) * 0.5f, 0.5f, 1f);
            case 7 -> GlFixed.lightModel(GL11.GL_LIGHT_MODEL_AMBIENT, random.nextInt(2) * 0.4f, 0.2f, 0.3f, 1f);
            case 8 -> GlFixed.glColorMaterial(GL11.GL_FRONT_AND_BACK, TRACKED[random.nextInt(TRACKED.length)]);
            case 9 -> GlFixed.material(GL11.GL_FRONT_AND_BACK, random.nextBoolean() ? GL11.GL_DIFFUSE : GL11.GL_SPECULAR, random.nextInt(2), 0.5f, random.nextInt(2), 1f);
            case 10 -> {
                GlFixed.glBlendFunc(GL11.GL_SRC_ALPHA, random.nextBoolean() ? GL11.GL_ONE : GL11.GL_ONE_MINUS_SRC_ALPHA);
                GlFixed.glAlphaFunc(random.nextBoolean() ? GL11.GL_GREATER : GL11.GL_LESS, 0.1f + random.nextInt(2) * 0.4f);
            }
            default -> {
                GlCurrent.glColor4f(random.nextInt(2), random.nextFloat(), 1f, 1f);
                GlFixed.glShadeModel(random.nextBoolean() ? GL11.GL_FLAT : GL11.GL_SMOOTH);
            }
        }
    }

    private static void shape(int size) {
        GlImmediate.glBegin(GL11.GL_QUADS);
        for (int face = 0; face < 2; face++) {
            GlImmediate.attribute(Attr.NORMAL, 3, 0f, face, 1 - face, 1f);
            for (int v = 0; v < 4; v++) {
                int x = v == 1 || v == 2 ? 1 : 0, y = v >= 2 ? 1 : 0;
                GlImmediate.attribute(Attr.TEXCOORD0, 2, x, y, 0f, 1f);
                float a = x * size * 5, b = y * size * 4;
                GlImmediate.glVertex3f(a, face == 0 ? b : 0f, face == 0 ? 0f : b);
            }
        }
        GlImmediate.glEnd();
    }
}
