package net.nostalgica.reveritas.vulkan.gl;

import static org.lwjgl.system.MemoryUtil.memAddress;
import static org.lwjgl.system.MemoryUtil.memAlloc;
import static org.lwjgl.system.MemoryUtil.memGetInt;
import static org.lwjgl.system.MemoryUtil.memPutByte;
import static org.lwjgl.system.MemoryUtil.memPutFloat;
import static org.lwjgl.system.MemoryUtil.memPutInt;

import java.util.Random;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

public final class JoinTests {
    private static final int SIZE = 64, SCENES = 300, STEPS = 60;
    private static final long PIXELS = memAddress(memAlloc(SIZE * SIZE * 4)), VERTICES = memAddress(memAlloc(1 << 12));

    private static boolean separate;
    private static Random random;
    private static int[] textures;

    private JoinTests() {
    }

    public static void run() {
        GlFramebuffers.resizeDefault(SIZE, SIZE);
        GlFixed.glViewport(0, 0, SIZE, SIZE);
        GlTextures.nglGenTextures(2, PIXELS);
        textures = new int[] {memGetInt(PIXELS), memGetInt(PIXELS + 4)};
        int different = 0;
        for (int seed = 0; seed < SCENES; seed++) {
            separate = false;
            int[] joined = scene(seed);
            separate = true;
            int[] single = scene(seed);
            for (int i = 0; i < joined.length; i++) {
                if (joined[i] == single[i]) continue;
                throw new AssertionError("scene " + seed + " pixel " + i + ": " + Integer.toHexString(joined[i]) + " instead of " + Integer.toHexString(single[i]));
            }
            for (int pixel : joined) if (pixel != joined[0]) {
                different++;
                break;
            }
        }
        if (different < SCENES * 9 / 10) throw new AssertionError("only " + different + " scenes show something");
        int error = GlGet.glGetError();
        if (error != 0) throw new AssertionError("raised 0x" + Integer.toHexString(error));
        System.out.println("joined draws ok");
    }

    private static void fill(int name, int seed) {
        Random colors = new Random(seed);
        for (int i = 0; i < 64; i++) memPutInt(PIXELS + i * 4L, colors.nextInt());
        GlTextures.glBindTexture(GL11.GL_TEXTURE_2D, name);
        GlTextures.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GlTextures.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        GlTextures.nglTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, 8, 8, 0, GL12.GL_BGRA, GL11.GL_UNSIGNED_BYTE, PIXELS);
    }

    private static int[] scene(int seed) {
        random = new Random(seed);
        GlFixed.glClearColor(0.2f, 0.3f, 0.4f, 1f);
        GlFramebuffers.glClear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
        Matrices.glMatrixMode(GL11.GL_PROJECTION);
        Matrices.glLoadIdentity();
        Matrices.glOrtho(0, SIZE, 0, SIZE, -1, 1);
        Matrices.glMatrixMode(GL11.GL_MODELVIEW);
        Matrices.glLoadIdentity();
        GlFixed.glEnable(GL11.GL_BLEND);
        GlFixed.glEnable(GL11.GL_TEXTURE_2D);
        GlFixed.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GlFixed.glShadeModel(GL11.GL_SMOOTH);
        GlCurrent.glColor4f(1f, 1f, 1f, 1f);
        GlCurrent.glTexCoord2f(0f, 0f);
        for (int i = 0; i < textures.length; i++) fill(textures[i], i);
        for (int step = 0; step < STEPS; step++) step();
        GlFixed.glDisable(GL11.GL_SCISSOR_TEST);
        GlFramebuffers.nglReadPixels(0, 0, SIZE, SIZE, GL12.GL_BGRA, GL11.GL_UNSIGNED_BYTE, PIXELS);
        int[] result = new int[SIZE * SIZE];
        for (int i = 0; i < result.length; i++) result[i] = memGetInt(PIXELS + i * 4L);
        return result;
    }

    private static void step() {
        switch (random.nextInt(18)) {
            case 0 -> GlCurrent.glColor4f(random.nextFloat(), random.nextFloat(), random.nextFloat(), random.nextFloat());
            case 1 -> Matrices.glTranslatef(random.nextInt(9) - 4, random.nextInt(9) - 4, 0f);
            case 2 -> GlTextures.glBindTexture(GL11.GL_TEXTURE_2D, textures[random.nextInt(2)]);
            case 3 -> toggle(GL11.GL_TEXTURE_2D);
            case 4 -> toggle(GL11.GL_BLEND);
            case 5 -> {
                toggle(GL11.GL_SCISSOR_TEST);
                GlFixed.glScissor(random.nextInt(32), random.nextInt(32), 32, 32);
            }
            case 6 -> GlFixed.glShadeModel(random.nextBoolean() ? GL11.GL_FLAT : GL11.GL_SMOOTH);
            case 7 -> {
                if (random.nextInt(4) == 0) GlFramebuffers.glClear(GL11.GL_COLOR_BUFFER_BIT);
            }
            case 8 -> GlCurrent.glTexCoord2f(random.nextFloat(), random.nextFloat());
            case 9 -> upload();
            case 10, 11 -> box();
            case 12, 13 -> line(1 + random.nextInt(12));
            default -> letters(1 + random.nextInt(8));
        }
    }

    private static void toggle(int capability) {
        if (random.nextBoolean()) GlFixed.glEnable(capability);
        else GlFixed.glDisable(capability);
    }

    private static void upload() {
        for (int i = 0; i < 16; i++) memPutInt(PIXELS + i * 4L, random.nextInt());
        GlTextures.nglTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 2, 2, 4, 4, GL12.GL_BGRA, GL11.GL_UNSIGNED_BYTE, PIXELS);
    }

    private static void letters(int count) {
        int mode = random.nextInt(8) == 0 ? GL11.GL_TRIANGLES : random.nextBoolean() ? GL11.GL_QUADS : GL11.GL_TRIANGLE_STRIP;
        boolean colors = random.nextInt(4) == 0, coordinates = random.nextInt(4) != 0;
        float x = random.nextInt(SIZE), y = random.nextInt(SIZE), slant = random.nextInt(3);
        for (int i = 0; i < count; i++) {
            int vertices = mode == GL11.GL_TRIANGLES ? 3 : mode == GL11.GL_TRIANGLE_STRIP && random.nextInt(6) == 0 ? 6 : 4;
            if (!separate) GlImmediate.glBegin(mode);
            VertexLayout layout = VertexLayout.POSITION;
            if (coordinates) layout = layout.with(Attr.TEXCOORD0, 2);
            if (colors) layout = layout.with(Attr.COLOR, 4);
            for (int v = 0; v < vertices; v++) {
                boolean right = mode == GL11.GL_QUADS ? v == 1 || v == 2 : (v & 1) != 0;
                int row = v >> 1;
                if (colors) GlCurrent.glColor4f(random.nextFloat(), random.nextFloat(), random.nextFloat(), random.nextFloat());
                if (coordinates) GlCurrent.glTexCoord2f(random.nextFloat(), random.nextFloat());
                float left = x + (right ? 7.3f : 0f) + slant * row, bottom = y + row * 8.6f;
                if (separate) store(layout, v, left, bottom);
                else GlImmediate.glVertex3f(left, bottom, 0f);
            }
            if (separate) GlDraw.arrays(layout.client(VERTICES), mode, 0, vertices, 1, 0);
            else GlImmediate.glEnd();
            x += 6f;
        }
    }

    private static void line(int count) {
        float x = random.nextInt(SIZE), y = random.nextInt(SIZE);
        VertexLayout layout = VertexLayout.POSITION.with(Attr.TEXCOORD0, 2);
        float[] color = new float[4];
        for (int i = 0; i < count; i++, x += 6f) {
            if (i == 0 || random.nextInt(3) == 0) for (int c = 0; c < 4; c++) color[c] = random.nextFloat();
            if (separate) GlCurrent.glColor4f(color[0], color[1], color[2], color[3]);
            for (int v = 0; v < 4; v++) {
                float left = x + (v & 1) * 7.3f, bottom = y + (v >> 1) * 8.6f, s = random.nextFloat(), t = random.nextFloat();
                if (separate) {
                    GlCurrent.glTexCoord2f(s, t);
                    store(layout, v, left, bottom);
                    continue;
                }
                float[] vertex = {left, bottom, 0f, color[0], color[1], color[2], color[3], s, t};
                for (int c = 0; c < vertex.length; c++) memPutFloat(VERTICES + (i * 4L + v) * 36 + c * 4L, vertex[c]);
            }
            if (separate) GlDraw.arrays(layout.client(VERTICES), GL11.GL_TRIANGLE_STRIP, 0, 4, 1, 0);
        }
        if (separate) return;
        GlImmediate.line(VERTICES, count);
        GlCurrent.glColor4f(color[0], color[1], color[2], color[3]);
    }

    private static void box() {
        boolean textured = random.nextInt(8) == 0, colors = random.nextBoolean(), mixed = random.nextInt(8) == 0;
        float x = random.nextInt(SIZE), y = random.nextInt(SIZE), width = 4 + random.nextInt(30);
        int quads = 1 + random.nextInt(3);
        boolean on = GlFixed.glIsEnabled(GL11.GL_TEXTURE_2D);
        if (!textured) GlFixed.glDisable(GL11.GL_TEXTURE_2D);
        VertexLayout layout = VertexLayout.POSITION;
        if (colors) layout = layout.with(Attr.COLOR, 4);
        int[] color = new int[4];
        for (int v = 0; v < quads * 4; v++) {
            if (v % 4 == 0 || mixed) for (int c = 0; c < 4; c++) color[c] = random.nextInt(256);
            int corner = v % 4;
            float left = x + (corner == 1 || corner == 2 ? width : 0f), bottom = y + v / 4 * 5 + (corner > 1 ? 9.4f : 0f);
            long at = VERTICES + (long) v * (separate ? layout.stride : 16);
            memPutFloat(at, left);
            memPutFloat(at + 4, bottom);
            memPutFloat(at + 8, 0f);
            for (int c = 0; colors && c < 4; c++) {
                if (separate) memPutFloat(at + layout.offsets[Attr.COLOR] + c * 4L, color[c] / 255f);
                else memPutByte(at + 12 + c, (byte) color[c]);
            }
        }
        if (separate) {
            GlDraw.arrays(layout.client(VERTICES), GL11.GL_QUADS, 0, quads * 4, 1, 0);
        } else {
            GlArrays.glEnableClientState(GL11.GL_VERTEX_ARRAY);
            GlArrays.nglVertexPointer(3, GL11.GL_FLOAT, 16, VERTICES);
            if (colors) {
                GlArrays.glEnableClientState(GL11.GL_COLOR_ARRAY);
                GlArrays.nglColorPointer(4, GL11.GL_UNSIGNED_BYTE, 16, VERTICES + 12);
            }
            GlDraw.glDrawArrays(GL11.GL_QUADS, 0, quads * 4);
            GlArrays.glDisableClientState(GL11.GL_VERTEX_ARRAY);
            GlArrays.glDisableClientState(GL11.GL_COLOR_ARRAY);
        }
        if (on) GlFixed.glEnable(GL11.GL_TEXTURE_2D);
    }

    private static void store(VertexLayout layout, int vertex, float x, float y) {
        long at = VERTICES + (long) vertex * layout.stride;
        for (int source = 0; source < Attr.COUNT; source++) {
            for (int c = 0; c < layout.size(source); c++) {
                float value = source != Attr.VERTEX ? GlCurrent.get(source, c) : c == 0 ? x : c == 1 ? y : 0f;
                memPutFloat(at + layout.offsets[source] + c * 4L, value);
            }
        }
    }
}
