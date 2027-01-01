package net.nostalgica.reveritas.vulkan.gl;

import static org.lwjgl.system.MemoryUtil.memAddress;
import static org.lwjgl.system.MemoryUtil.memAlloc;
import static org.lwjgl.system.MemoryUtil.memGetByte;
import static org.lwjgl.system.MemoryUtil.memGetDouble;
import static org.lwjgl.system.MemoryUtil.memGetFloat;
import static org.lwjgl.system.MemoryUtil.memGetInt;
import static org.lwjgl.system.MemoryUtil.memPutFloat;
import static org.lwjgl.system.MemoryUtil.memPutInt;
import static org.lwjgl.system.MemoryUtil.memPutLong;
import static org.lwjgl.system.MemoryUtil.memPutShort;
import static org.lwjgl.system.MemoryUtil.memSet;
import static org.lwjgl.system.MemoryUtil.nmemFree;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.nostalgica.reveritas.vulkan.VulkanInstaller;
import net.nostalgica.reveritas.vulkan.relay.Relay;
import net.nostalgica.reveritas.vulkan.vk.Vk;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL32;

public final class RelayTests {
    private static final int SIZE = 64, SCENES = Integer.getInteger("reveritas.vulkan.scenes", 600), STEPS = 70, MAX_LISTS = 6;
    private static final long MEMORY = memAddress(memAlloc(1 << 16)), PIXELS = memAddress(memAlloc(SIZE * SIZE * 4));
    private static final int[] SWITCHES = {GL11.GL_LIGHTING, GL11.GL_BLEND, GL11.GL_ALPHA_TEST, GL11.GL_TEXTURE_2D, GL11.GL_DEPTH_TEST, GL11.GL_CULL_FACE, GL11.GL_FOG, GL11.GL_COLOR_MATERIAL,
            GL11.GL_LIGHT0, GL11.GL_NORMALIZE, GL12.GL_RESCALE_NORMAL, GL11.GL_POLYGON_OFFSET_FILL};
    private static final int[] ASKED = {GL11.GL_MODELVIEW_MATRIX, GL11.GL_PROJECTION_MATRIX, GL11.GL_VIEWPORT, GL11.GL_CURRENT_COLOR, GL11.GL_BLEND_SRC, GL11.GL_BLEND_DST, GL14.GL_BLEND_SRC_ALPHA,
            GL14.GL_BLEND_DST_ALPHA, GL11.GL_ALPHA_TEST_FUNC, GL11.GL_ALPHA_TEST_REF, GL11.GL_DEPTH_FUNC, GL11.GL_DEPTH_WRITEMASK, GL11.GL_COLOR_WRITEMASK, GL11.GL_CULL_FACE_MODE, GL11.GL_SHADE_MODEL,
            GL13.GL_ACTIVE_TEXTURE, GL11.GL_TEXTURE_BINDING_2D, GL11.GL_MATRIX_MODE, GL11.GL_MODELVIEW_STACK_DEPTH, GL11.GL_PROJECTION_STACK_DEPTH, GL11.GL_LINE_WIDTH, GL11.GL_LIST_INDEX,
            GL11.GL_ATTRIB_STACK_DEPTH, GL11.GL_FOG_COLOR, GL11.GL_TEXTURE_MATRIX, GL15.GL_ELEMENT_ARRAY_BUFFER_BINDING};
    private static final int[] GROUPS = {GL11.GL_CURRENT_BIT, GL11.GL_ENABLE_BIT, GL11.GL_TEXTURE_BIT, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_DEPTH_BUFFER_BIT, GL11.GL_TRANSFORM_BIT, GL11.GL_LIGHTING_BIT,
            GL11.GL_POLYGON_BIT, GL11.GL_VIEWPORT_BIT};
    private static final int[] FACTORS = {GL11.GL_ZERO, GL11.GL_ONE, GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_DST_COLOR, GL11.GL_SRC_COLOR};

    private static final List<String> answers = new ArrayList<>(), steps = new ArrayList<>();
    private static final List<Integer> lists = new ArrayList<>(), buffers = new ArrayList<>();
    private static final int[] textures = new int[3];
    private static Random random;
    private static int attributes, moved, shapes;
    private static boolean compiling, tracing;

    private RelayTests() {
    }

    public static void run() {
        start(0);
        setUp();
        int drawn = 0;
        for (int seed = 0; seed < SCENES; seed++) {
            int[] direct = scene(seed, true);
            if (answers.stream().anyMatch(answer -> answer.startsWith("hash"))) direct = scene(seed, true);
            List<String> expected = new ArrayList<>(answers);
            int[] queued = scene(seed, false);
            for (int i = 0; i < Math.max(expected.size(), answers.size()); i++) {
                String wanted = i < expected.size() ? expected.get(i) : "nothing", got = i < answers.size() ? answers.get(i) : "nothing";
                if (!wanted.equals(got)) throw new AssertionError("scene " + seed + " answer " + i + ": " + got + " instead of " + wanted + "\n" + steps);
            }
            int different = 0, colors = 0;
            for (int i = 0; i < direct.length; i++) {
                if (direct[i] != queued[i]) different++;
                if (i > 0 && direct[i] != direct[i - 1]) colors++;
            }
            if (different != 0) throw new AssertionError("scene " + seed + ": " + different + " pixels differ\n" + steps);
            if (colors > 50) drawn++;
        }
        if (drawn < SCENES / 2) throw new AssertionError("only " + drawn + " scenes show something");
        cleanUp();
        pass(false);
        laps();
        fails();
        System.out.println("queued calls ok, " + drawn + " of " + SCENES + " scenes show something");
    }

    static final class Start {
        static void start(long validation) {
            Vk.init(validation);
            VulkanInstaller.startThread();
        }
    }

    public static void start(long validation) {
        if (!Relay.running()) Start.start(validation);
    }

    private static void pass(boolean direct) {
        Relay.drain();
        Relay.direct = direct;
        RelayState.reset();
    }

    private static void laps() {
        int size = 3 << 20;
        long data = memAddress(memAlloc(size)), back = memAddress(memAlloc(size));
        GlBuffers.nglGenBuffers(1, MEMORY);
        int buffer = memGetInt(MEMORY);
        GlBuffers.glBindBuffer(GL15.GL_ARRAY_BUFFER, buffer);
        for (int lap = 0; lap < 40; lap++) {
            int bytes = size - lap * 1000, value = lap * 0x01010101;
            for (int at = 0; at < bytes; at += 4) memPutInt(data + at, value + at);
            GlBuffers.nglBufferData(GL15.GL_ARRAY_BUFFER, bytes, data, GL15.GL_STREAM_DRAW);
            memSet(data, 0, size);
            if (lap % 8 != 7) continue;
            GlBuffers.nglGetBufferSubData(GL15.GL_ARRAY_BUFFER, 0, bytes, back);
            for (int at = 0; at < bytes; at += 4) if (memGetInt(back + at) != value + at) throw new AssertionError("lap " + lap + " lost byte " + at);
        }
        GlBuffers.glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
        memPutInt(MEMORY, buffer);
        GlBuffers.nglDeleteBuffers(1, MEMORY);
        nmemFree(data);
        nmemFree(back);
    }

    private static void fails() {
        Relay.post(() -> {
            throw new IllegalStateException("on purpose");
        });
        try {
            GlGet.glGetError();
            throw new AssertionError("the game never heard of the failure");
        } catch (IllegalStateException e) {
            if (!"on purpose".equals(e.getMessage()) || e.getSuppressed().length != 1) throw e;
        }
        Relay.stop();
        VulkanInstaller.startThread();
        if (GlGet.glGetError() != 0) throw new AssertionError("an error after the restart");
    }

    private static void setUp() {
        GlFramebuffers.resizeDefault(SIZE, SIZE);
        GlTextures.nglGenTextures(textures.length, MEMORY);
        for (int i = 0; i < textures.length; i++) textures[i] = memGetInt(MEMORY + i * 4L);
        paint();
        GlTextures.glBindTexture(GL11.GL_TEXTURE_2D, 0);
        shapes = GlLists.glGenLists(2);
        for (int i = 0; i < 2; i++) {
            GlLists.glNewList(shapes + i, GL11.GL_COMPILE);
            GlImmediate.glBegin(GL11.GL_QUADS);
            for (int face = 0; face < 2; face++) {
                GlCurrent.glNormal3f(face, 0f, 1 - face);
                for (int v = 0; v < 4; v++) {
                    float x = v == 1 || v == 2 ? 9 + i * 5 : -6, y = v > 1 ? 8 : -7;
                    GlCurrent.glTexCoord2f(x / 16, y / 16);
                    GlImmediate.glVertex3f(face == 0 ? x : 3, y, face == 0 ? 4 : x);
                }
            }
            GlImmediate.glEnd();
            GlLists.glEndList();
        }
    }

    private static void paint() {
        Random pixels = new Random(5);
        for (int texture : textures) {
            GlTextures.glBindTexture(GL11.GL_TEXTURE_2D, texture);
            for (int p = 0; p < 64; p++) memPutInt(MEMORY + p * 4L, pixels.nextInt() | 0x40000000);
            GlTextures.nglTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, 8, 8, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, MEMORY);
            GlTextures.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
            GlTextures.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        }
    }

    private static void cleanUp() {
        GlLists.glDeleteLists(shapes, 2);
        for (int i = 0; i < textures.length; i++) memPutInt(MEMORY + i * 4L, textures[i]);
        GlTextures.nglDeleteTextures(textures.length, MEMORY);
    }

    private static int[] scene(int seed, boolean direct) {
        pass(direct);
        random = new Random(seed);
        answers.clear();
        steps.clear();
        attributes = moved = 0;
        compiling = tracing = false;
        GlAttribs.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        paint();
        GlTextures.glBindTexture(GL11.GL_TEXTURE_2D, 0);
        GlFixed.glViewport(0, 0, SIZE, SIZE);
        GlFixed.glClearColor(0.2f, 0.3f, 0.4f, 1f);
        GlFramebuffers.glClear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
        GlCurrent.glColor4f(1f, 1f, 1f, 1f);
        Matrices.glMatrixMode(GL11.GL_PROJECTION);
        Matrices.glPushMatrix();
        Matrices.glLoadIdentity();
        Matrices.glOrtho(0, SIZE, 0, SIZE, -60, 60);
        Matrices.glMatrixMode(GL11.GL_MODELVIEW);
        Matrices.glPushMatrix();
        Matrices.glLoadIdentity();
        for (int i = 0; i < STEPS; i++) step();
        while (attributes-- > 0) GlAttribs.glPopAttrib();
        Matrices.glMatrixMode(GL11.GL_MODELVIEW);
        while (moved-- > 0) Matrices.glPopMatrix();
        Matrices.glPopMatrix();
        Matrices.glMatrixMode(GL11.GL_PROJECTION);
        Matrices.glPopMatrix();
        Matrices.glMatrixMode(GL11.GL_MODELVIEW);
        GlAttribs.glPopAttrib();
        for (int list : lists) GlLists.glDeleteLists(list, 1);
        lists.clear();
        for (int buffer : buffers) {
            memPutInt(MEMORY, buffer);
            GlBuffers.nglDeleteBuffers(1, MEMORY);
        }
        buffers.clear();
        GlFramebuffers.nglReadPixels(0, 0, SIZE, SIZE, GL12.GL_BGRA, GL11.GL_UNSIGNED_BYTE, PIXELS);
        int[] result = new int[SIZE * SIZE];
        for (int i = 0; i < result.length; i++) result[i] = memGetInt(PIXELS + i * 4L);
        answers.add("error " + GlGet.glGetError());
        return result;
    }

    private static int pick(int... values) {
        return values[random.nextInt(values.length)];
    }

    private static float near() {
        return random.nextInt(41) - 20;
    }

    private static void step() {
        int kind = random.nextInt(34);
        steps.add(Integer.toString(kind));
        switch (kind) {
            case 0, 1 -> toggle();
            case 2 -> blend();
            case 3 -> GlFixed.glAlphaFunc(pick(GL11.GL_GREATER, GL11.GL_ALWAYS, GL11.GL_LEQUAL, 5), random.nextFloat() * 1.4f - 0.2f);
            case 4 -> {
                GlFixed.glDepthFunc(pick(GL11.GL_LEQUAL, GL11.GL_LESS, GL11.GL_ALWAYS));
                GlFixed.glDepthMask(random.nextInt(3) > 0);
            }
            case 5 -> {
                GlFixed.glShadeModel(pick(GL11.GL_FLAT, GL11.GL_SMOOTH));
                GlFixed.glCullFace(pick(GL11.GL_BACK, GL11.GL_FRONT));
                GlFixed.glPolygonOffset(random.nextInt(3) - 1, random.nextInt(3) - 1);
            }
            case 6 -> GlFixed.glColorMask(random.nextInt(4) > 0, random.nextInt(4) > 0, random.nextInt(4) > 0, true);
            case 7, 8 -> color();
            case 9, 10 -> move();
            case 11 -> stacks();
            case 12 -> texture();
            case 13 -> texturePart();
            case 14, 15 -> shape(pick(GL11.GL_QUADS, GL11.GL_TRIANGLE_STRIP));
            case 16, 17 -> clientArrays();
            case 18 -> bufferArrays();
            case 19 -> compile();
            case 20, 21 -> call();
            case 22, 23 -> trace();
            case 24 -> letters();
            case 25 -> model();
            case 26 -> VulkanInstaller.drawItem(pickList(), random.nextInt());
            case 27, 28, 29 -> ask();
            case 30 -> fence();
            case 31 -> lights();
            case 32 -> GlFixed.glViewport(random.nextInt(8), random.nextInt(8), SIZE - random.nextInt(8), SIZE - random.nextInt(8));
            default -> clientState();
        }
        if (random.nextInt(4) == 0) ask();
    }

    private static void toggle() {
        int cap = pick(SWITCHES);
        if (random.nextBoolean()) GlFixed.glEnable(cap);
        else GlFixed.glDisable(cap);
    }

    private static void blend() {
        if (random.nextBoolean()) GlFixed.glBlendFunc(pick(FACTORS), pick(FACTORS));
        else GlFixed.glBlendFuncSeparate(pick(FACTORS), pick(FACTORS), pick(FACTORS), pick(FACTORS));
    }

    private static void color() {
        switch (random.nextInt(4)) {
            case 0 -> GlCurrent.glColor3f(random.nextFloat(), random.nextFloat(), random.nextFloat());
            case 1 -> GlCurrent.glColor4ub((byte) random.nextInt(), (byte) random.nextInt(), (byte) random.nextInt(), (byte) -1);
            case 2 -> {
                for (int i = 0; i < 4; i++) memPutFloat(MEMORY + i * 4L, random.nextFloat());
                GlCurrent.nglColor4fv(MEMORY);
                memSet(MEMORY, 0, 16);
            }
            default -> GlCurrent.glColor4f(random.nextFloat(), random.nextFloat(), random.nextFloat(), random.nextFloat());
        }
    }

    private static void move() {
        switch (random.nextInt(6)) {
            case 0 -> Matrices.glLoadIdentity();
            case 1 -> Matrices.glRotatef(random.nextInt(360), random.nextFloat(), random.nextFloat(), random.nextFloat());
            case 2 -> Matrices.glScalef(0.5f + random.nextFloat(), 0.5f + random.nextFloat(), 1f);
            case 3 -> {
                for (int i = 0; i < 16; i++) memPutFloat(MEMORY + i * 4L, i % 5 == 0 ? 1f : i > 11 ? near() / 4 : random.nextFloat() / 8);
                if (random.nextBoolean()) Matrices.nglMultMatrixf(MEMORY);
                else Matrices.nglLoadMatrixf(MEMORY);
                memSet(MEMORY, 0, 64);
            }
            default -> Matrices.glTranslatef(random.nextInt(SIZE) / 2f, random.nextInt(SIZE) / 2f, near() / 2);
        }
    }

    private static void stacks() {
        if (compiling) {
            Matrices.glPushMatrix();
            move();
            shape(GL11.GL_QUADS);
            Matrices.glPopMatrix();
            return;
        }
        switch (random.nextInt(4)) {
            case 0 -> {
                if (moved < 12) {
                    Matrices.glPushMatrix();
                    moved++;
                }
            }
            case 1 -> {
                if (moved > 0) {
                    Matrices.glPopMatrix();
                    moved--;
                }
            }
            case 2 -> {
                if (attributes < 8) {
                    GlAttribs.glPushAttrib(random.nextInt(4) == 0 ? GL11.GL_ALL_ATTRIB_BITS : pick(GROUPS) | pick(GROUPS) | pick(GROUPS));
                    attributes++;
                }
            }
            default -> {
                if (attributes > 0) {
                    GlAttribs.glPopAttrib();
                    attributes--;
                }
            }
        }
    }

    private static void texture() {
        if (random.nextInt(5) == 0) {
            GlTextures.glActiveTexture(GL13.GL_TEXTURE0 + random.nextInt(2));
        } else if (random.nextInt(4) == 0) {
            GlFixed.glTexEnvi(GL11.GL_TEXTURE_ENV, GL11.GL_TEXTURE_ENV_MODE, pick(GL11.GL_MODULATE, GL11.GL_REPLACE));
        } else {
            GlTextures.glBindTexture(GL11.GL_TEXTURE_2D, random.nextInt(6) == 0 ? 0 : pick(textures));
        }
    }

    private static void texturePart() {
        if (compiling) return;
        GlTextures.glBindTexture(GL11.GL_TEXTURE_2D, pick(textures));
        for (int i = 0; i < 64; i++) memPutInt(MEMORY + i * 4L, new Random(random.nextInt()).nextInt() | 0x40000000);
        PixelTransfer.glPixelStorei(GL12.GL_UNPACK_ROW_LENGTH, 8);
        PixelTransfer.glPixelStorei(GL12.GL_UNPACK_SKIP_PIXELS, random.nextInt(4));
        PixelTransfer.glPixelStorei(GL12.GL_UNPACK_SKIP_ROWS, random.nextInt(4));
        GlTextures.nglTexSubImage2D(GL11.GL_TEXTURE_2D, 0, random.nextInt(4), random.nextInt(4), 4, 4, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, MEMORY);
        PixelTransfer.glPixelStorei(GL12.GL_UNPACK_ROW_LENGTH, 0);
        PixelTransfer.glPixelStorei(GL12.GL_UNPACK_SKIP_PIXELS, 0);
        PixelTransfer.glPixelStorei(GL12.GL_UNPACK_SKIP_ROWS, 0);
        memSet(MEMORY, 0, 256);
    }

    private static void shape(int mode) {
        float x = random.nextInt(SIZE), y = random.nextInt(SIZE), size = 4 + random.nextInt(24);
        GlImmediate.glBegin(mode);
        for (int i = 0; i < 4; i++) {
            int corner = mode == GL11.GL_QUADS ? i ^ i >> 1 : i;
            if (random.nextInt(3) == 0) color();
            GlCurrent.glTexCoord2f(corner & 1, corner >> 1);
            GlCurrent.glNormal3f(0f, 0f, 1f);
            GlImmediate.glVertex3f(x + (corner & 1) * size, y + (corner >> 1) * size, near());
        }
        GlImmediate.glEnd();
    }

    private static void vertices(int count) {
        float x = random.nextInt(SIZE), y = random.nextInt(SIZE);
        for (int i = 0; i < count; i++) {
            long at = MEMORY + i * 32L;
            int corner = i & 3 ^ (i & 3) >> 1;
            memPutFloat(at, x + (corner & 1) * 20 + (i >> 2) * 5);
            memPutFloat(at + 4, y + (corner >> 1) * 20);
            memPutFloat(at + 8, near());
            memPutFloat(at + 12, corner & 1);
            memPutFloat(at + 16, corner >> 1);
            memPutInt(at + 20, random.nextInt());
            memPutInt(at + 24, 0x7F000000);
            memPutInt(at + 28, 0);
        }
    }

    private static void point(long base, boolean colored) {
        GlArrays.nglVertexPointer(3, GL11.GL_FLOAT, 32, base);
        GlArrays.nglTexCoordPointer(2, GL11.GL_FLOAT, 32, base + 12);
        GlArrays.glEnableClientState(GL11.GL_VERTEX_ARRAY);
        GlArrays.glEnableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
        if (!colored) return;
        GlArrays.nglColorPointer(4, GL11.GL_UNSIGNED_BYTE, 32, base + 20);
        GlArrays.glEnableClientState(GL11.GL_COLOR_ARRAY);
    }

    private static void unpoint(boolean colored) {
        GlArrays.glDisableClientState(GL11.GL_VERTEX_ARRAY);
        GlArrays.glDisableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
        if (colored) GlArrays.glDisableClientState(GL11.GL_COLOR_ARRAY);
    }

    private static void indices(long at, int count) {
        for (int i = 0; i < count; i++) memPutShort(at + i * 2L, (short) (i < 8 ? i : random.nextInt(8)));
    }

    private static void clientArrays() {
        boolean colored = random.nextBoolean();
        vertices(12);
        point(MEMORY, colored);
        int first = random.nextInt(2) * 4;
        long indices = MEMORY + 4096;
        switch (random.nextInt(3)) {
            case 0 -> {
                indices(indices, 8);
                GlDraw.nglDrawElements(GL11.GL_QUADS, 8, GL11.GL_UNSIGNED_SHORT, indices);
            }
            case 1 -> {
                GlDraw.glDrawArrays(GL11.GL_QUADS, first, 4);
                memSet(MEMORY, 0, first * 32L + 128);
                vertices(12);
                GlDraw.glDrawArrays(GL11.GL_QUADS, first, 8);
            }
            default -> GlDraw.glDrawArrays(GL11.GL_TRIANGLES, first, 6);
        }
        memSet(MEMORY, 0, 8192);
        unpoint(colored);
        if (colored) GlCurrent.glColor4f(1f, 0.5f, 0.75f, 1f);
    }

    private static void bufferArrays() {
        if (compiling) return;
        boolean colored = random.nextBoolean();
        GlBuffers.nglGenBuffers(2, MEMORY);
        int vertexBuffer = memGetInt(MEMORY), indexBuffer = memGetInt(MEMORY + 4);
        buffers.add(vertexBuffer);
        buffers.add(indexBuffer);
        vertices(12);
        GlBuffers.glBindBuffer(GL15.GL_ARRAY_BUFFER, vertexBuffer);
        GlBuffers.nglBufferData(GL15.GL_ARRAY_BUFFER, 12 * 32L, MEMORY, GL15.GL_STATIC_DRAW);
        point(0, colored);
        indices(MEMORY, 12);
        GlBuffers.glBindBuffer(GL15.GL_ELEMENT_ARRAY_BUFFER, indexBuffer);
        GlBuffers.nglBufferData(GL15.GL_ELEMENT_ARRAY_BUFFER, 24, MEMORY, GL15.GL_STATIC_DRAW);
        memSet(MEMORY, 0, 4096);
        ask(GL15.GL_ELEMENT_ARRAY_BUFFER_BINDING, 4);
        if (random.nextBoolean()) {
            GlDraw.nglDrawElements(GL11.GL_QUADS, 8, GL11.GL_UNSIGNED_SHORT, 0);
        } else {
            for (int i = 0; i < 2; i++) {
                memPutInt(MEMORY + i * 4L, 4);
                memPutLong(MEMORY + 16 + i * 8L, i * 8L);
                memPutInt(MEMORY + 32 + i * 4L, i * 4);
            }
            GlDraw.nglMultiDrawElementsBaseVertex(GL11.GL_QUADS, MEMORY, GL11.GL_UNSIGNED_SHORT, MEMORY + 16, 2, MEMORY + 32);
            memSet(MEMORY, 0, 64);
        }
        GlBuffers.glBindBuffer(GL15.GL_ELEMENT_ARRAY_BUFFER, 0);
        GlBuffers.glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
        unpoint(colored);
        if (colored) GlCurrent.glColor4f(0.5f, 1f, 0.75f, 1f);
    }

    private static int pickList() {
        return lists.isEmpty() || random.nextInt(3) == 0 ? shapes + random.nextInt(2) : lists.get(random.nextInt(lists.size()));
    }

    private static int newList() {
        int list = GlLists.glGenLists(1);
        answers.add("list " + list);
        lists.add(list);
        return list;
    }

    private static void compile() {
        if (compiling || tracing || lists.size() >= MAX_LISTS) return;
        int list = GlLists.glGenLists(1);
        answers.add("list " + list);
        compiling = true;
        GlLists.glNewList(list, pick(GL11.GL_COMPILE, GL11.GL_COMPILE_AND_EXECUTE));
        for (int left = 1 + random.nextInt(7); left > 0; left--) step();
        GlLists.glEndList();
        compiling = false;
        lists.add(list);
        if (random.nextInt(3) == 0) GlLists.glCallList(list);
    }

    private static void call() {
        if (random.nextInt(5) == 0 && !compiling && !tracing && !lists.isEmpty()) {
            GlLists.glDeleteLists(lists.remove(random.nextInt(lists.size())), 1);
            return;
        }
        GlLists.glCallList(pickList());
    }

    private static void trace() {
        if (compiling || tracing || lists.size() >= MAX_LISTS) return;
        long key = VulkanInstaller.traceKey();
        answers.add("traces " + (key != 0));
        if (key == 0) return;
        boolean live = random.nextInt(3) == 0;
        int seed = random.nextInt();
        tracing = true;
        VulkanInstaller.traceStart(key, true);
        int list = VulkanInstaller.traceList();
        int depth = moved;
        recorded(random.nextInt(4) == 0);
        if (live) {
            Runnable part = () -> part(seed);
            VulkanInstaller.traceLive(part);
            VulkanInstaller.tracePause(true);
            part.run();
            VulkanInstaller.tracePause(false);
            recorded(false);
        }
        long hash = VulkanInstaller.traceStop();
        tracing = false;
        if (moved != depth) throw new AssertionError("unbalanced");
        long trace = VulkanInstaller.tracePending();
        if (trace >= 0) {
            for (long start = System.nanoTime(); !VulkanInstaller.isTraced(trace); ) {
                GlFixed.glHint(GL11.GL_FOG_HINT, GL11.GL_NICEST);
                if (System.nanoTime() - start > 5_000_000_000L) throw new AssertionError("the recording never finished");
            }
            hash = VulkanInstaller.traceHash(trace);
        }
        answers.add("hash " + (live ? hash != 0 ? 1 : 0 : hash));
        if (hash == 0) {
            if (trace >= 0) GlLists.glDeleteLists(list, 1);
            return;
        }
        ask();
        move();
        GlLists.glCallList(list);
        ask();
        GlLists.glDeleteLists(list, 1);
    }

    private static void part(int seed) {
        Random outer = random;
        random = new Random(seed);
        boolean blended = GlFixed.glIsEnabled(GL11.GL_BLEND);
        answers.add("blend " + blended);
        shape(GL11.GL_QUADS);
        if (blended) GlFixed.glDisable(GL11.GL_BLEND);
        ask(GL11.GL_MODELVIEW_MATRIX, 16);
        letters();
        if (blended) GlFixed.glEnable(GL11.GL_BLEND);
        GlCurrent.glColor4f(0.25f, 0.5f, 1f, 1f);
        random = outer;
    }

    private static void recorded(boolean leaves) {
        boolean blended = GlFixed.glIsEnabled(GL11.GL_BLEND);
        float[] color = new float[4];
        GlGet.nglGetFloatv(GL11.GL_CURRENT_COLOR, MEMORY);
        for (int i = 0; i < 4; i++) color[i] = memGetFloat(MEMORY + i * 4L);
        Matrices.glPushMatrix();
        Matrices.glTranslatef(near(), near(), 0f);
        for (int i = 0; i < 4; i++) {
            switch (random.nextInt(7)) {
                case 0 -> letters();
                case 1 -> GlLists.glCallList(shapes + random.nextInt(2));
                case 2 -> clientArrays();
                case 3 -> model();
                case 4 -> {
                    if (blended) GlFixed.glDisable(GL11.GL_BLEND);
                    else GlFixed.glEnable(GL11.GL_BLEND);
                    shape(GL11.GL_QUADS);
                    if (blended) GlFixed.glEnable(GL11.GL_BLEND);
                    else GlFixed.glDisable(GL11.GL_BLEND);
                }
                case 5 -> ask();
                default -> shape(GL11.GL_QUADS);
            }
        }
        Matrices.glPopMatrix();
        if (!leaves) GlCurrent.glColor4f(color[0], color[1], color[2], color[3]);
        else GlCurrent.glColor4f(0.1f, 0.2f, 0.3f, 0.4f);
    }

    private static void letters() {
        if (random.nextBoolean()) {
            float x = random.nextInt(SIZE), y = random.nextInt(SIZE);
            for (int i = 0; i < 4; i++) {
                long at = MEMORY + i * 20L;
                memPutFloat(at, x + (i >> 1) * 8);
                memPutFloat(at + 4, y + (i & 1) * 8);
                memPutFloat(at + 8, 5f);
                memPutFloat(at + 12, i >> 1);
                memPutFloat(at + 16, i & 1);
            }
            VulkanInstaller.drawLetter(MEMORY);
        } else {
            int count = 1 + random.nextInt(random.nextInt(4) == 0 ? 90 : 6), stride = GlDraw.LETTERS.stride;
            float x = random.nextInt(SIZE), y = random.nextInt(SIZE);
            for (int i = 0; i < count * 4; i++) {
                long at = MEMORY + (long) i * stride;
                memPutFloat(at, x + (i >> 1 & 1) * 6 + (i >> 2) * 3 % 40);
                memPutFloat(at + 4, y + (i & 1) * 8);
                memPutFloat(at + 8, 6f);
                for (int c = 0; c < 4; c++) memPutFloat(at + 12 + c * 4L, (i >> 2) * (c + 3) % 7 / 6f);
                memPutFloat(at + 28, i >> 1 & 1);
                memPutFloat(at + 32, i & 1);
            }
            VulkanInstaller.drawLine(MEMORY, count);
            memSet(MEMORY, 0, (long) count * 4 * stride);
        }
    }

    private static void model() {
        int count = 1 + random.nextInt(5);
        for (int part = 0; part < count; part++) {
            long at = MEMORY + part * 32L;
            memPutInt(at, shapes + random.nextInt(2));
            memPutInt(at + 4, part == 0 || random.nextInt(3) == 0 ? -1 : random.nextInt(part));
            for (int c = 0; c < 3; c++) memPutFloat(at + 8 + c * 4L, random.nextInt(9) - 4);
            for (int c = 0; c < 3; c++) memPutFloat(at + 20 + c * 4L, random.nextInt(3) == 0 ? 0f : random.nextFloat() * 7f - 3.5f);
        }
        if (Relay.direct) {
            if (!ModelParts.draw(MEMORY, count) && !GlLists.recording && Matrices.mode == GL11.GL_MODELVIEW) ModelParts.drawSeparately(MEMORY, count);
        } else {
            VulkanInstaller.drawModel(MEMORY, count);
        }
        memSet(MEMORY, 0, count * 32L);
    }

    private static void ask() {
        if (random.nextInt(3) == 0) {
            int cap = pick(SWITCHES);
            answers.add("switch " + cap + " " + GlFixed.glIsEnabled(cap));
            return;
        }
        int name = pick(ASKED);
        ask(name, name == GL11.GL_MODELVIEW_MATRIX || name == GL11.GL_PROJECTION_MATRIX || name == GL11.GL_TEXTURE_MATRIX ? 16
                : name == GL11.GL_VIEWPORT || name == GL11.GL_CURRENT_COLOR || name == GL11.GL_COLOR_WRITEMASK || name == GL11.GL_FOG_COLOR ? 4 : 1);
    }

    private static void ask(int name, int count) {
        StringBuilder answer = new StringBuilder("get ").append(Integer.toHexString(name));
        long at = MEMORY + 32768;
        memSet(at, 0, 256);
        int kind = random.nextInt(4);
        if (name == GL15.GL_ELEMENT_ARRAY_BUFFER_BINDING) kind = 3;
        switch (kind) {
            case 0 -> {
                GlGet.nglGetFloatv(name, at);
                for (int i = 0; i < count; i++) answer.append(' ').append(Float.floatToRawIntBits(memGetFloat(at + i * 4L)));
            }
            case 1 -> {
                GlGet.nglGetIntegerv(name, at);
                for (int i = 0; i < count; i++) answer.append(' ').append(memGetInt(at + i * 4L));
            }
            case 2 -> {
                GlGet.nglGetDoublev(name, at);
                for (int i = 0; i < count; i++) answer.append(' ').append(memGetDouble(at + i * 8L));
            }
            default -> {
                GlGet.nglGetBooleanv(name, at);
                for (int i = 0; i < count; i++) answer.append(' ').append(memGetByte(at + i));
            }
        }
        answers.add(answer.toString());
    }

    private static void fence() {
        if (random.nextInt(6) != 0) return;
        long fence = GlSync.glFenceSync(GL32.GL_SYNC_GPU_COMMANDS_COMPLETE, 0);
        if (!GlSync.nglIsSync(fence)) throw new AssertionError("no fence");
        long start = System.nanoTime();
        while (GlSync.nglClientWaitSync(fence, 0, 0) == GL32.GL_TIMEOUT_EXPIRED) {
            if (System.nanoTime() - start > 5_000_000_000L) throw new AssertionError("the fence never came");
        }
        GlSync.glDeleteSync(fence);
    }

    private static void lights() {
        if (compiling) return;
        for (int i = 0; i < 4; i++) memPutFloat(MEMORY + i * 4L, random.nextFloat());
        switch (random.nextInt(3)) {
            case 0 -> GlFixed.nglLightfv(GL11.GL_LIGHT0, GL11.GL_DIFFUSE, MEMORY);
            case 1 -> GlFixed.nglFogfv(GL11.GL_FOG_COLOR, MEMORY);
            default -> GlFixed.nglLightModelfv(GL11.GL_LIGHT_MODEL_AMBIENT, MEMORY);
        }
        memSet(MEMORY, 0, 16);
    }

    private static void clientState() {
        if (compiling) return;
        GlAttribs.glPushClientAttrib(-1);
        vertices(4);
        point(MEMORY, false);
        GlDraw.glDrawArrays(GL11.GL_QUADS, 0, 4);
        GlAttribs.glPopClientAttrib();
        memSet(MEMORY, 0, 128);
    }
}
