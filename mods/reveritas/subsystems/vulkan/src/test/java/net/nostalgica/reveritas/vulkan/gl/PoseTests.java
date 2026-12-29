package net.nostalgica.reveritas.vulkan.gl;

import static org.lwjgl.system.MemoryUtil.memAddress;
import static org.lwjgl.system.MemoryUtil.memAlloc;
import static org.lwjgl.system.MemoryUtil.memGetInt;
import static org.lwjgl.system.MemoryUtil.memPutFloat;
import static org.lwjgl.system.MemoryUtil.memPutInt;

import java.util.Random;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

public final class PoseTests {
    private static final int SIZE = 128, SCENES = 40, MOBS = 200, LISTS = 5;
    private static final long PIXELS = memAddress(memAlloc(SIZE * SIZE * 4)), PARTS = memAddress(memAlloc(32 * 32));

    private PoseTests() {
    }

    public static void run() {
        GlFramebuffers.resizeDefault(SIZE, SIZE);
        GlFixed.glViewport(0, 0, SIZE, SIZE);
        int lists = GlLists.glGenLists(LISTS + 1);
        for (int i = 0; i < LISTS; i++) box(lists + i, i + 1);
        GlFixed.glEnable(GL11.GL_LIGHT0);
        GlFixed.glEnable(GL11.GL_DEPTH_TEST);
        GlFixed.glEnable(GL12.GL_RESCALE_NORMAL);
        GlFixed.glDisable(GL11.GL_BLEND);
        GlFixed.glDisable(GL11.GL_TEXTURE_2D);
        for (int i = 0; i < 4; i++) memPutFloat(PIXELS + i * 4L, new float[] {0.3f, 0.5f, 0.8f, 0f}[i]);
        GlFixed.nglLightfv(GL11.GL_LIGHT0, GL11.GL_POSITION, PIXELS);
        int worst = 0;
        for (int seed = 0; seed < SCENES; seed++) {
            int[] posed = scene(seed, lists, true), placed = scene(seed, lists, false);
            int different = 0, changes = 0;
            for (int i = 0; i < posed.length; i++) {
                if (far(posed[i], placed[i])) different++;
                if (i > 0 && placed[i] != placed[i - 1]) changes++;
            }
            if (changes < 200) throw new AssertionError("scene " + seed + " shows almost nothing");
            if (different > posed.length / 200) throw new AssertionError("scene " + seed + ": " + different + " pixels differ");
            worst = Math.max(worst, different);
        }
        GlFixed.glDisable(GL11.GL_LIGHTING);
        GlFixed.glDisable(GL11.GL_DEPTH_TEST);
        GlFixed.glDisable(GL12.GL_RESCALE_NORMAL);
        GlFixed.glDisable(GL11.GL_FOG);
        GlFixed.glDepthFunc(GL11.GL_LESS);
        GlLists.glDeleteLists(lists, LISTS + 1);
        int error = GlGet.glGetError();
        if (error != 0) throw new AssertionError("raised 0x" + Integer.toHexString(error));
        System.out.println("poses ok, at most " + worst + " of " + SIZE * SIZE + " pixels differ");
    }

    private static boolean far(int a, int b) {
        for (int shift = 0; shift < 24; shift += 8) if (Math.abs((a >> shift & 255) - (b >> shift & 255)) > 3) return true;
        return false;
    }

    private static int[] scene(int seed, int lists, boolean posed) {
        Random random = new Random(seed);
        GlFramebuffers.glClear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
        GlFixed.glDisable(GL11.GL_LIGHTING);
        GlFixed.glDisable(GL11.GL_FOG);
        GlCurrent.glColor4f(1f, 1f, 1f, 1f);
        Matrices.glMatrixMode(GL11.GL_PROJECTION);
        Matrices.glLoadIdentity();
        Matrices.glOrtho(0, SIZE, 0, SIZE, -60, 60);
        Matrices.glMatrixMode(GL11.GL_MODELVIEW);
        Matrices.glLoadIdentity();
        for (int i = 0; i < MOBS; i++) {
            int kind = random.nextInt(4);
            if (kind == 0) toggle(GL11.GL_LIGHTING, random);
            if (kind == 1) toggle(GL11.GL_FOG, random);
            if (kind == 2) GlCurrent.glColor4f(random.nextFloat(), random.nextFloat(), random.nextFloat(), 1f);
            Matrices.glPushMatrix();
            Matrices.glTranslatef(random.nextInt(SIZE), random.nextInt(SIZE), random.nextInt(60) - 30);
            Matrices.glRotatef(random.nextInt(360), random.nextFloat(), random.nextFloat(), random.nextFloat());
            float scale = 0.5f + random.nextFloat();
            Matrices.glScalef(scale, scale, scale);
            int count = 1 + random.nextInt(9);
            for (int part = 0; part < count; part++) {
                long at = PARTS + part * 32L;
                memPutInt(at, lists + random.nextInt(LISTS + 1));
                memPutInt(at + 4, part == 0 || random.nextInt(3) == 0 ? -1 : random.nextInt(part));
                for (int c = 0; c < 3; c++) memPutFloat(at + 8 + c * 4L, random.nextInt(9) - 4);
                for (int c = 0; c < 3; c++) memPutFloat(at + 20 + c * 4L, random.nextInt(3) == 0 ? 0f : random.nextFloat() * 7f - 3.5f);
            }
            for (int times = 1 + random.nextInt(4); times > 0; times--) mob(count, posed);
            if (random.nextInt(4) == 0) {
                boolean lighting = GlFixed.glIsEnabled(GL11.GL_LIGHTING);
                GlFixed.glDisable(GL11.GL_LIGHTING);
                GlFixed.glDepthFunc(GL11.GL_EQUAL);
                GlCurrent.glColor4f(random.nextFloat(), random.nextFloat(), random.nextFloat(), 1f);
                mob(count, posed);
                GlFixed.glDepthFunc(GL11.GL_LESS);
                if (lighting) GlFixed.glEnable(GL11.GL_LIGHTING);
            }
            if (random.nextInt(8) == 0) GlLists.glCallList(lists);
            Matrices.glPopMatrix();
        }
        GlFramebuffers.nglReadPixels(0, 0, SIZE, SIZE, GL12.GL_BGRA, GL11.GL_UNSIGNED_BYTE, PIXELS);
        int[] result = new int[SIZE * SIZE];
        for (int i = 0; i < result.length; i++) result[i] = memGetInt(PIXELS + i * 4L);
        return result;
    }

    private static void mob(int count, boolean posed) {
        if (posed) {
            if (!ModelParts.draw(PARTS, count)) throw new AssertionError("the parts were not drawn");
            return;
        }
        for (int part = 0; part < count; part++) {
            Matrices.glPushMatrix();
            place(part);
            GlLists.glCallList(memGetInt(PARTS + part * 32L));
            Matrices.glPopMatrix();
        }
    }

    private static void place(int part) {
        long at = PARTS + part * 32L;
        int parent = memGetInt(at + 4);
        if (parent >= 0) place(parent);
        Matrices.glTranslatef(get(at + 8), get(at + 12), get(at + 16));
        Matrices.glRotatef((float) Math.toDegrees(get(at + 28)), 0f, 0f, 1f);
        Matrices.glRotatef((float) Math.toDegrees(get(at + 24)), 0f, 1f, 0f);
        Matrices.glRotatef((float) Math.toDegrees(get(at + 20)), 1f, 0f, 0f);
    }

    private static float get(long at) {
        return Float.intBitsToFloat(memGetInt(at));
    }

    private static void toggle(int capability, Random random) {
        if (random.nextBoolean()) GlFixed.glEnable(capability);
        else GlFixed.glDisable(capability);
    }

    private static void box(int list, int size) {
        long to = PIXELS;
        for (int side = 0; side < 6; side++) {
            int axis = side / 2;
            float sign = side % 2 == 0 ? 1f : -1f;
            for (int corner = 0; corner < 4; corner++, to += 24) {
                memPutFloat(to + axis * 4L, sign * size);
                memPutFloat(to + (axis + 1) % 3 * 4L, (corner == 1 || corner == 2 ? size : -size) * 1.5f);
                memPutFloat(to + (axis + 2) % 3 * 4L, corner > 1 ? size : -size);
                for (int c = 0; c < 3; c++) memPutFloat(to + 12 + c * 4L, c == axis ? sign : 0f);
            }
        }
        GlLists.glNewList(list, GL11.GL_COMPILE);
        GlArrays.glEnableClientState(GL11.GL_VERTEX_ARRAY);
        GlArrays.glEnableClientState(GL11.GL_NORMAL_ARRAY);
        GlArrays.nglVertexPointer(3, GL11.GL_FLOAT, 24, PIXELS);
        GlArrays.nglNormalPointer(GL11.GL_FLOAT, 24, PIXELS + 12);
        GlDraw.glDrawArrays(GL11.GL_QUADS, 0, 24);
        GlArrays.glDisableClientState(GL11.GL_VERTEX_ARRAY);
        GlArrays.glDisableClientState(GL11.GL_NORMAL_ARRAY);
        GlLists.glEndList();
    }
}
