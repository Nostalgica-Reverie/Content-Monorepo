package net.nostalgica.reveritas.vulkan.gl;

import static org.lwjgl.system.MemoryUtil.memAlloc;
import static org.lwjgl.system.MemoryUtil.memAddress;
import static org.lwjgl.system.MemoryUtil.memGetByte;
import static org.lwjgl.system.MemoryUtil.memGetDouble;
import static org.lwjgl.system.MemoryUtil.memGetFloat;
import static org.lwjgl.system.MemoryUtil.memGetInt;
import static org.lwjgl.system.MemoryUtil.memPutByte;
import static org.lwjgl.system.MemoryUtil.memPutDouble;
import static org.lwjgl.system.MemoryUtil.memPutFloat;
import static org.lwjgl.system.MemoryUtil.memPutInt;
import static org.lwjgl.system.MemoryUtil.memPutShort;
import static org.lwjgl.system.MemoryUtil.memUTF8;

import com.sun.management.ThreadMXBean;
import java.lang.management.ManagementFactory;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import org.joml.Matrix3d;
import org.joml.Matrix4d;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import net.nostalgica.reveritas.vulkan.shader.FixedFunction;
import net.nostalgica.reveritas.vulkan.vk.Frames;
import net.nostalgica.reveritas.vulkan.vk.Memory;

public final class FixedTests {
    private static final long OUT = memAddress(memAlloc(1 << 16));
    private static final Random RANDOM = new Random(7);

    private static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }

    private static void same(double actual, double expected, String what) {
        if (Math.abs(actual - expected) > 1e-5 * Math.max(1, Math.abs(expected))) throw new AssertionError(what + ": " + actual + " instead of " + expected);
    }

    private static void noError(String what) {
        int error = GlGet.glGetError();
        check(error == 0, what + " raised 0x" + Integer.toHexString(error));
    }

    private static float number(float range) {
        return (RANDOM.nextFloat() * 2 - 1) * range;
    }

    public static void matrices() {
        for (int i = -200_000; i <= 200_000; i++) {
            double degrees = i * 0.0137;
            Matrices.sinCos(degrees);
            check(Math.abs(Matrices.sin - Math.sin(Math.toRadians(degrees))) < 6e-8 && Math.abs(Matrices.cos - Math.cos(Math.toRadians(degrees))) < 6e-8, "sine of " + degrees);
        }
        Matrices.sinCos(-90);
        check(Matrices.sin == -1f && Matrices.cos == 0f, "sine of a right angle");
        int[] modes = {GL11.GL_MODELVIEW, GL11.GL_PROJECTION, GL11.GL_TEXTURE};
        for (int round = 0; round < 3000; round++) {
            int mode = modes[round % 3];
            Matrices.glMatrixMode(mode);
            Matrices.glLoadIdentity();
            Matrix4d[] expected = new Matrix4d[8];
            int depth = 0;
            expected[0] = new Matrix4d();
            for (int step = 0; step < 14; step++) {
                Matrix4d m = expected[depth].assume(0);
                float a = number(3), b = number(3), c = number(3), angle = number(360);
                int op = RANDOM.nextInt(12);
                switch (op) {
                    case 0 -> {
                        Matrices.glTranslatef(a, b, c);
                        m.translate(a, b, c);
                    }
                    case 1 -> {
                        Matrices.glScaled(a, b, c);
                        m.scale(a, b, c);
                    }
                    case 2 -> {
                        Matrices.glRotatef(angle, a, b, c);
                        double length = Math.sqrt((double) a * a + (double) b * b + (double) c * c);
                        m.rotate(Math.toRadians(angle), a / length, b / length, c / length);
                    }
                    case 3 -> {
                        Matrices.glRotatef(angle, 1, 0, 0);
                        m.rotateX(Math.toRadians(angle));
                    }
                    case 4 -> {
                        Matrices.glRotatef(angle, 0, -1, 0);
                        m.rotateY(Math.toRadians(-angle));
                    }
                    case 5 -> {
                        Matrices.glRotated(angle, 0, 0, 1);
                        m.rotateZ(Math.toRadians(angle));
                    }
                    case 6 -> {
                        Matrices.glOrtho(-2, 3, 4, -1, 0.5, 9);
                        m.mul(new Matrix4d().setOrtho(-2, 3, 4, -1, 0.5, 9));
                    }
                    case 7 -> {
                        Matrices.glFrustum(-1, 2, -1, 1, 0.5, 9);
                        m.mul(new Matrix4d().setFrustum(-1, 2, -1, 1, 0.5, 9));
                    }
                    case 8 -> {
                        Matrix4d other = new Matrix4d().translate(a, b, c).rotateX(angle);
                        for (int i = 0; i < 16; i++) memPutFloat(OUT + i * 4L, (float) other.get(i >> 2, i & 3));
                        Matrices.nglMultMatrixf(OUT);
                        m.mul(other);
                    }
                    case 9 -> {
                        Matrix4d other = new Matrix4d().translate(a, b, c).rotateY(angle);
                        for (int i = 0; i < 16; i++) memPutDouble(OUT + i * 8L, other.get(i & 3, i >> 2));
                        Matrices.nglMultTransposeMatrixd(OUT);
                        m.mul(other);
                    }
                    case 10 -> {
                        if (depth < 7) {
                            Matrices.glPushMatrix();
                            expected[++depth] = new Matrix4d(m);
                        }
                    }
                    default -> {
                        if (depth > 0) {
                            Matrices.glPopMatrix();
                            depth--;
                        }
                    }
                }
                float[] actual = mode == GL11.GL_MODELVIEW ? Matrices.modelview : mode == GL11.GL_PROJECTION ? Matrices.projection : Matrices.texture[0];
                closeTo(actual, expected[depth], "round " + round + " step " + step + " operation " + op + " matrix");
                if (mode == GL11.GL_MODELVIEW && step == 13) blocks(expected[depth]);
            }
            for (; depth > 0; depth--) Matrices.glPopMatrix();
        }
        noError("matrices");
        Matrices.glPopMatrix();
        check(GlGet.glGetError() == GL11.GL_STACK_UNDERFLOW, "matrix underflow");
        for (int mode : modes) {
            Matrices.glMatrixMode(mode);
            Matrices.glLoadIdentity();
        }
        System.out.println("matrices ok");
    }

    private static void closeTo(float[] actual, Matrix4d expected, String what) {
        double[] e = expected.get(new double[16]);
        double largest = 1;
        for (double value : e) largest = Math.max(largest, Math.abs(value));
        for (int i = 0; i < 16; i++) check(Math.abs(actual[i] - e[i]) <= 2e-5 * largest, what + "[" + i + "] " + actual[i] + " instead of " + e[i]);
    }

    private static void blocks(Matrix4d modelview) {
        Matrix4d mvp = new Matrix4d().set(Matrices.projection).assume(0).mul(new Matrix4d().set(Matrices.modelview).assume(0));
        Matrices.putMvp(OUT);
        float[] actual = new float[16];
        for (int i = 0; i < 16; i++) actual[i] = memGetFloat(OUT + i * 4L);
        closeTo(actual, mvp, "mvp");
        if (Math.abs(modelview.determinant3x3()) < 0.05f) return;
        Matrices.putBlock(OUT);
        Matrix3d normal = new Matrix3d(modelview).invert().transpose();
        double largest = 1;
        for (int c = 0; c < 3; c++) for (int r = 0; r < 3; r++) largest = Math.max(largest, Math.abs(normal.get(c, r)));
        for (int c = 0; c < 3; c++)
            for (int r = 0; r < 3; r++)
                check(Math.abs(memGetFloat(OUT + 128 + c * 16L + r * 4L) - normal.get(c, r)) <= 1e-3 * largest, "normal matrix");
    }

    private static Map<String, Object> snapshot() {
        Map<String, Object> state = new TreeMap<>();
        for (Class<?> owner : new Class<?>[]{GlState.class, GlFixed.class, GlCurrent.class}) {
            for (Field field : owner.getDeclaredFields()) {
                if (!Modifier.isStatic(field.getModifiers()) || Set.of("dirty", "error", "INVERSE", "versions").contains(field.getName())) continue;
                try {
                    field.setAccessible(true);
                    flatten(state, owner.getSimpleName() + "." + field.getName(), field.get(null));
                } catch (IllegalAccessException e) {
                    throw new AssertionError(e);
                }
            }
        }
        state.put("listBase", GlLists.listBase);
        state.put("matrixMode", Matrices.mode);
        return state;
    }

    private static void flatten(Map<String, Object> state, String name, Object value) {
        if (value == null || !value.getClass().isArray()) state.put(name, String.valueOf(value));
        else for (int i = 0; i < Array.getLength(value); i++) flatten(state, name + "[" + i + "]", Array.get(value, i));
    }

    private static int pick(int... values) {
        return values[RANDOM.nextInt(values.length)];
    }

    private static final int[] CAPS = {GL11.GL_BLEND, GL11.GL_ALPHA_TEST, GL11.GL_DEPTH_TEST, GL11.GL_CULL_FACE, GL11.GL_LIGHTING, GL11.GL_LIGHT0, GL11.GL_LIGHT0 + 5,
            GL11.GL_COLOR_MATERIAL, GL11.GL_FOG, GL12.GL_RESCALE_NORMAL, GL11.GL_NORMALIZE, GL11.GL_SCISSOR_TEST, GL11.GL_STENCIL_TEST, GL11.GL_POLYGON_OFFSET_FILL,
            GL11.GL_POLYGON_OFFSET_LINE, GL11.GL_COLOR_LOGIC_OP, GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_1D, GL11.GL_TEXTURE_GEN_S, GL11.GL_TEXTURE_GEN_Q, GL11.GL_CLIP_PLANE0,
            GL11.GL_CLIP_PLANE0 + 4, GL11.GL_LINE_SMOOTH, GL11.GL_POINT_SMOOTH, GL11.GL_LINE_STIPPLE, GL20.GL_POINT_SPRITE, GL14.GL_COLOR_SUM, GL11.GL_DITHER,
            GL11.GL_POLYGON_STIPPLE, GL11.GL_POLYGON_SMOOTH, GL13.GL_MULTISAMPLE, GL13.GL_SAMPLE_ALPHA_TO_COVERAGE, GL30C.GL_FRAMEBUFFER_SRGB};

    private static void vector(float range) {
        for (int i = 0; i < 4; i++) memPutFloat(OUT + i * 4L, number(range));
    }

    private static void randomState() {
        Matrices.glMatrixMode(GL11.GL_MODELVIEW);
        Matrices.glLoadIdentity();
        Matrices.glRotatef(number(180), 1, 2, 3);
        Matrices.glTranslatef(1, number(3), 2);
        for (int unit = 0; unit < 4; unit++) {
            GlState.activeTexture = unit;
            for (int cap : CAPS) if (RANDOM.nextBoolean()) GlFixed.glEnable(cap);
            else GlFixed.glDisable(cap);
            GlFixed.glTexEnvi(GL11.GL_TEXTURE_ENV, GL11.GL_TEXTURE_ENV_MODE, pick(GL11.GL_MODULATE, GL11.GL_REPLACE, GL13.GL_COMBINE, GL11.GL_ADD));
            GlFixed.glTexEnvi(GL11.GL_TEXTURE_ENV, GL13.GL_COMBINE_RGB, pick(GL11.GL_MODULATE, GL11.GL_REPLACE, GL13.GL_INTERPOLATE));
            GlFixed.glTexEnvi(GL11.GL_TEXTURE_ENV, GL13.GL_SOURCE1_RGB, pick(GL11.GL_TEXTURE, GL13.GL_CONSTANT, GL13.GL_PRIMARY_COLOR));
            GlFixed.glTexEnvi(GL11.GL_TEXTURE_ENV, GL13.GL_RGB_SCALE, pick(1, 2, 4));
            vector(1);
            GlFixed.nglTexEnvfv(GL11.GL_TEXTURE_ENV, GL11.GL_TEXTURE_ENV_COLOR, OUT);
            GlFixed.glTexEnvf(GL14.GL_TEXTURE_FILTER_CONTROL, GL14.GL_TEXTURE_LOD_BIAS, number(2));
            GlFixed.glTexEnvi(GL20.GL_POINT_SPRITE, GL20.GL_COORD_REPLACE, pick(0, 1));
            GlFixed.glTexGeni(GL11.GL_S, GL11.GL_TEXTURE_GEN_MODE, pick(GL11.GL_EYE_LINEAR, GL11.GL_OBJECT_LINEAR, GL11.GL_SPHERE_MAP));
            vector(4);
            GlFixed.nglTexGenfv(GL11.GL_T, GL11.GL_OBJECT_PLANE, OUT);
            GlFixed.nglTexGenfv(GL11.GL_R, GL11.GL_EYE_PLANE, OUT);
        }
        GlState.activeTexture = RANDOM.nextInt(4);
        for (int i = 0; i < 3; i++) {
            int light = GL11.GL_LIGHT0 + RANDOM.nextInt(8);
            vector(5);
            GlFixed.nglLightfv(light, pick(GL11.GL_POSITION, GL11.GL_AMBIENT, GL11.GL_DIFFUSE, GL11.GL_SPECULAR, GL11.GL_SPOT_DIRECTION), OUT);
            GlFixed.glLightf(light, GL11.GL_LINEAR_ATTENUATION, RANDOM.nextFloat());
            GlFixed.glLightf(light, GL11.GL_SPOT_CUTOFF, RANDOM.nextFloat() * 90);
            for (int j = 0; j < 4; j++) memPutDouble(OUT + j * 8L, number(3));
            GlFixed.nglClipPlane(GL11.GL_CLIP_PLANE0 + RANDOM.nextInt(6), OUT);
        }
        vector(1);
        GlFixed.nglLightModelfv(GL11.GL_LIGHT_MODEL_AMBIENT, OUT);
        GlFixed.glLightModeli(GL11.GL_LIGHT_MODEL_TWO_SIDE, pick(0, 1));
        GlFixed.glLightModeli(GL12.GL_LIGHT_MODEL_COLOR_CONTROL, pick(GL12.GL_SINGLE_COLOR, GL12.GL_SEPARATE_SPECULAR_COLOR));
        GlFixed.glColorMaterial(GL11.GL_FRONT_AND_BACK, pick(GL11.GL_AMBIENT, GL11.GL_DIFFUSE, GL11.GL_AMBIENT_AND_DIFFUSE));
        vector(1);
        GlFixed.nglMaterialfv(GL11.GL_FRONT_AND_BACK, pick(GL11.GL_AMBIENT, GL11.GL_DIFFUSE, GL11.GL_SPECULAR, GL11.GL_EMISSION), OUT);
        GlFixed.glMaterialf(GL11.GL_FRONT_AND_BACK, GL11.GL_SHININESS, RANDOM.nextInt(128));
        GlFixed.glShadeModel(pick(GL11.GL_FLAT, GL11.GL_SMOOTH));
        GlCurrent.glColor4f(RANDOM.nextFloat(), RANDOM.nextFloat(), RANDOM.nextFloat(), RANDOM.nextFloat());
        GlCurrent.glNormal3f(number(1), number(1), number(1));
        GlCurrent.glSecondaryColor3f(number(1), number(1), number(1));
        GlCurrent.glFogCoordf(number(9));
        GlCurrent.glMultiTexCoord2f(GL13.GL_TEXTURE0 + RANDOM.nextInt(8), number(1), number(1));
        GlCurrent.glVertexAttrib4f(1 + RANDOM.nextInt(15), number(1), number(1), number(1), number(1));
        GlFixed.glFogi(GL11.GL_FOG_MODE, pick(GL11.GL_LINEAR, GL11.GL_EXP, GL11.GL_EXP2));
        GlFixed.glFogf(GL11.GL_FOG_DENSITY, RANDOM.nextFloat());
        GlFixed.glFogf(GL11.GL_FOG_START, number(50));
        GlFixed.glFogf(GL11.GL_FOG_END, number(90));
        vector(1);
        GlFixed.nglFogfv(GL11.GL_FOG_COLOR, OUT);
        int[] factors = {GL11.GL_ONE, GL11.GL_ZERO, GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_DST_COLOR};
        GlFixed.glBlendFuncSeparate(pick(factors), pick(factors), pick(factors), pick(factors));
        GlFixed.glBlendEquationSeparate(pick(GL14.GL_FUNC_ADD, GL14.GL_MIN), pick(GL14.GL_FUNC_SUBTRACT, GL14.GL_MAX));
        GlFixed.glBlendColor(number(1), number(1), number(1), number(1));
        GlFixed.glAlphaFunc(GL11.GL_NEVER + RANDOM.nextInt(8), RANDOM.nextFloat());
        GlFixed.glLogicOp(pick(GL11.GL_XOR, GL11.GL_COPY, GL11.GL_INVERT));
        GlFixed.glColorMask(RANDOM.nextBoolean(), RANDOM.nextBoolean(), RANDOM.nextBoolean(), RANDOM.nextBoolean());
        GlFixed.glClearColor(number(1), number(1), number(1), number(1));
        GlFixed.glClearDepth(RANDOM.nextFloat());
        GlFixed.glClearStencil(RANDOM.nextInt(255));
        GlFixed.glClearAccum(number(1), number(1), number(1), number(1));
        GlFixed.glDepthFunc(GL11.GL_NEVER + RANDOM.nextInt(8));
        GlFixed.glDepthMask(RANDOM.nextBoolean());
        GlFixed.glDepthRange(RANDOM.nextFloat(), RANDOM.nextFloat());
        GlFixed.glViewport(RANDOM.nextInt(9), RANDOM.nextInt(9), 1 + RANDOM.nextInt(99), 1 + RANDOM.nextInt(99));
        GlFixed.glScissor(RANDOM.nextInt(9), RANDOM.nextInt(9), RANDOM.nextInt(99), RANDOM.nextInt(99));
        GlFixed.glCullFace(pick(GL11.GL_FRONT, GL11.GL_BACK));
        GlFixed.glFrontFace(pick(GL11.GL_CW, GL11.GL_CCW));
        GlFixed.glPolygonMode(pick(GL11.GL_FRONT, GL11.GL_BACK), pick(GL11.GL_LINE, GL11.GL_FILL, GL11.GL_POINT));
        GlFixed.glPolygonOffset(number(3), number(3));
        for (int i = 0; i < 128; i++) memPutByte(OUT + i, (byte) RANDOM.nextInt());
        GlFixed.nglPolygonStipple(OUT);
        for (int face : new int[]{GL11.GL_FRONT, GL11.GL_BACK}) {
            GlFixed.glStencilFuncSeparate(face, GL11.GL_NEVER + RANDOM.nextInt(8), RANDOM.nextInt(255), RANDOM.nextInt());
            GlFixed.glStencilOpSeparate(face, pick(GL11.GL_KEEP, GL11.GL_INCR), pick(GL11.GL_ZERO, GL11.GL_DECR), pick(GL11.GL_REPLACE, GL11.GL_INVERT));
            GlFixed.glStencilMaskSeparate(face, RANDOM.nextInt());
        }
        GlFixed.glLineWidth(1 + RANDOM.nextInt(9));
        GlFixed.glLineStipple(1 + RANDOM.nextInt(9), (short) RANDOM.nextInt());
        GlFixed.glPointSize(1 + RANDOM.nextInt(9));
        GlFixed.glPointParameterf(GL14.GL_POINT_SIZE_MAX, 1 + RANDOM.nextInt(99));
        GlFixed.glHint(GL11.GL_FOG_HINT, pick(GL11.GL_NICEST, GL11.GL_FASTEST));
        GlFixed.glHint(GL11.GL_LINE_SMOOTH_HINT, pick(GL11.GL_NICEST, GL11.GL_FASTEST));
        GlFixed.glSampleCoverage(RANDOM.nextFloat(), RANDOM.nextBoolean());
        GlLists.glListBase(RANDOM.nextInt(100));
        Matrices.glMatrixMode(pick(GL11.GL_MODELVIEW, GL11.GL_PROJECTION, GL11.GL_TEXTURE));
        noError("random state");
    }

    public static void attributeStack() {
        for (int i = 0; i < GlAttribs.CAPS.length; i += 2) {
            int cap = GlAttribs.CAPS[i];
            if (cap == 0) continue;
            boolean before = GlFixed.glIsEnabled(cap);
            long switches = GlFixed.switches();
            check((switches >> (i >> 1) & 1) != 0 == before, "switch 0x" + Integer.toHexString(cap));
            GlFixed.set(cap, !before);
            check((switches ^ GlFixed.switches()) == 1L << (i >> 1), "switched 0x" + Integer.toHexString(cap));
            GlAttribs.glPushAttrib(GlAttribs.CAPS[i + 1]);
            GlFixed.set(cap, before);
            GlAttribs.glPopAttrib();
            check(GlFixed.glIsEnabled(cap) != before, "restored 0x" + Integer.toHexString(cap));
            GlFixed.set(cap, before);
        }
        Map<String, Object> initial = snapshot();
        GlAttribs.glPushAttrib(-1);
        for (int round = 0; round < 200; round++) {
            randomState();
            Map<String, Object> outer = snapshot();
            GlAttribs.glPushAttrib(-1);
            randomState();
            Map<String, Object> inner = snapshot();
            GlAttribs.glPushAttrib(-1);
            randomState();
            GlAttribs.glPopAttrib();
            equal(inner, snapshot());
            GlAttribs.glPopAttrib();
            equal(outer, snapshot());
        }
        GlAttribs.glPopAttrib();
        equal(initial, snapshot());

        GlFixed.glLineWidth(2);
        GlAttribs.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_LIGHTING_BIT);
        GlFixed.glLineWidth(3);
        GlFixed.glEnable(GL11.GL_BLEND);
        GlFixed.glShadeModel(GL11.GL_FLAT);
        GlFixed.glBlendFunc(GL11.GL_ZERO, GL11.GL_ONE);
        GlAttribs.glPopAttrib();
        check(GlState.lineWidth == 3 && !GlState.blend && !GlState.flatShade && GlState.blendDstRgb == GL11.GL_ONE, "partial pop");
        GlFixed.glLineWidth(1);
        GlFixed.glBlendFunc(GL11.GL_ONE, GL11.GL_ZERO);

        for (int i = 0; i < 16; i++) GlAttribs.glPushAttrib(0);
        noError("16 pushes");
        GlAttribs.glPushAttrib(0);
        check(GlGet.glGetError() == GL11.GL_STACK_OVERFLOW, "overflow");
        for (int i = 0; i < 16; i++) GlAttribs.glPopAttrib();
        GlAttribs.glPopAttrib();
        check(GlGet.glGetError() == GL11.GL_STACK_UNDERFLOW, "underflow");

        GlArrays.nglVertexPointer(3, GL11.GL_FLOAT, 24, OUT);
        GlArrays.glEnableClientState(GL11.GL_VERTEX_ARRAY);
        GlAttribs.glPushClientAttrib(GL11.GL_CLIENT_ALL_ATTRIB_BITS);
        GlArrays.nglVertexPointer(2, GL11.GL_SHORT, 8, OUT + 4);
        GlArrays.glDisableClientState(GL11.GL_VERTEX_ARRAY);
        GlArrays.glEnableClientState(GL11.GL_COLOR_ARRAY);
        PixelTransfer.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 1);
        GlAttribs.glPopClientAttrib();
        GlVertexArray array = GlState.vertexArray;
        check(array.enabled == 1 << Attr.VERTEX && array.size[Attr.VERTEX] == 3 && array.stride[Attr.VERTEX] == 24 && array.pointer[Attr.VERTEX] == OUT, "client arrays");
        check(integer(GL11.GL_UNPACK_ALIGNMENT) == 4, "pixel store");
        GlArrays.glDisableClientState(GL11.GL_VERTEX_ARRAY);

        GlState.dirty = 0;
        GlAttribs.glPushAttrib(-1);
        GlAttribs.glPopAttrib();
        check(GlState.dirty == 0, "idle push and pop set dirty bits " + Integer.toBinaryString(GlState.dirty));
        GlState.dirty = Dirty.ALL;
        System.out.println("attribute stack ok");
    }

    private static void equal(Map<String, Object> expected, Map<String, Object> actual) {
        StringBuilder text = new StringBuilder();
        expected.forEach((name, value) -> {
            if (!value.equals(actual.get(name))) text.append('\n').append(name).append(": ").append(actual.get(name)).append(" instead of ").append(value);
        });
        check(text.isEmpty(), "attribute stack" + text);
    }

    public static void textures() {
        GlTextures.nglGenTextures(3, OUT);
        int a = memGetInt(OUT), b = memGetInt(OUT + 4), deleted = memGetInt(OUT + 8);
        GlTextures.glActiveTexture(GL13.GL_TEXTURE1);
        GlTextures.glBindTexture(GL11.GL_TEXTURE_2D, deleted);
        GlTextures.glActiveTexture(GL13.GL_TEXTURE0);
        GlTextures.glBindTexture(GL11.GL_TEXTURE_2D, a);
        GlTextures.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GlTextures.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GlAttribs.glPushAttrib(GL11.GL_TEXTURE_BIT);
        GlTextures.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GlTextures.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_REPEAT);
        GlTextures.glBindTexture(GL11.GL_TEXTURE_2D, b);
        GlTextures.glActiveTexture(GL13.GL_TEXTURE0 + 5);
        memPutInt(OUT, deleted);
        GlTextures.nglDeleteTextures(1, OUT);
        GlAttribs.glPopAttrib();
        check(integer(GL13.GL_ACTIVE_TEXTURE) == GL13.GL_TEXTURE0 && integer(GL11.GL_TEXTURE_BINDING_2D) == a, "texture binding after pop");
        GlTexture texture = GlTextures.get(a);
        check(texture.minFilter == GL11.GL_NEAREST && texture.wrapS == GL12.GL_CLAMP_TO_EDGE, "texture parameters after pop");
        GlTextures.glActiveTexture(GL13.GL_TEXTURE1);
        check(integer(GL11.GL_TEXTURE_BINDING_2D) == 0, "deleted texture came back");
        GlTextures.glActiveTexture(GL13.GL_TEXTURE0);
        memPutInt(OUT, a);
        memPutInt(OUT + 4, b);
        GlTextures.nglDeleteTextures(2, OUT);
        noError("textures");
        System.out.println("textures ok");
    }

    private static int integer(int name) {
        memPutInt(OUT, 0x55555555);
        GlGet.nglGetIntegerv(name, OUT);
        return memGetInt(OUT);
    }

    private static float queried(int name) {
        GlGet.nglGetFloatv(name, OUT);
        return memGetFloat(OUT);
    }

    public static void rasterKeys() {
        Runnable[] changes = {() -> {}, () -> GlState.depthMask = false, () -> GlState.depthFunc = GL11.GL_GREATER,
                () -> GlState.stencilFail = GL11.GL_ZERO, () -> GlState.stencilPass = GL11.GL_ZERO, () -> GlState.stencilDepthFail = GL11.GL_ZERO, () -> GlState.stencilFunc = GL11.GL_LESS,
                () -> GlState.stencilBackFail = GL11.GL_ZERO, () -> GlState.stencilBackPass = GL11.GL_ZERO, () -> GlState.stencilBackDepthFail = GL11.GL_ZERO, () -> GlState.stencilBackFunc = GL11.GL_LESS};
        Set<Long> keys = new HashSet<>();
        int count = 0;
        for (int topology = 0; topology < 5; topology++) for (int cull = 0; cull < 4; cull++) for (int front = 0; front < 2; front++) for (int tests = 0; tests < 4; tests++) {
            keys.add(Pipelines.intern(Pipelines.packRaster(topology, cull, front, (tests & 1) != 0, (tests & 2) != 0)));
            count++;
        }
        for (Runnable change : changes) {
            boolean mask = GlState.depthMask;
            int[] old = {GlState.depthFunc, GlState.stencilFail, GlState.stencilPass, GlState.stencilDepthFail, GlState.stencilFunc,
                    GlState.stencilBackFail, GlState.stencilBackPass, GlState.stencilBackDepthFail, GlState.stencilBackFunc};
            change.run();
            long raster = Pipelines.packRaster(6, 0, 0, true, true), key = Pipelines.intern(raster);
            check(key == Pipelines.intern(raster), "raster key is stable");
            check((key & (255L << 41 | (1L << 41) - 1)) == 0, "raster key overlaps the blend state or point size");
            keys.add(key);
            count++;
            GlState.depthMask = mask;
            GlState.depthFunc = old[0];
            GlState.stencilFail = old[1];
            GlState.stencilPass = old[2];
            GlState.stencilDepthFail = old[3];
            GlState.stencilFunc = old[4];
            GlState.stencilBackFail = old[5];
            GlState.stencilBackPass = old[6];
            GlState.stencilBackDepthFail = old[7];
            GlState.stencilBackFunc = old[8];
        }
        check(keys.size() == count, "raster keys: " + keys.size() + " of " + count);
    }

    public static void shippedPipelines() {
        List<String> recipes = PipelineWarmup.shipped();
        check(!recipes.isEmpty(), "no shipped pipelines");
        for (String recipe : recipes) {
            String identity = recipe.substring(0, recipe.indexOf(' '));
            int key = identity.indexOf(':');
            if (key < 0) continue;
            GlProgram program = PipelineWarmup.join(FixedFunction.prepare(identity.substring(key + 1)));
            check(program != null && program.identity.equals(identity), "outdated shipped pipelines, record them again: " + recipe);
        }
    }

    public static void getters() {
        GlFixed.glBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
        check(integer(GL14.GL_BLEND_SRC_RGB) == GL11.GL_SRC_ALPHA && integer(GL14.GL_BLEND_DST_RGB) == GL11.GL_ONE_MINUS_SRC_ALPHA
                && integer(GL14.GL_BLEND_SRC_ALPHA) == GL11.GL_ONE && integer(GL14.GL_BLEND_DST_ALPHA) == GL11.GL_ZERO, "blend func");
        GlFixed.glViewport(1, 2, 300, 400);
        integer(GL11.GL_VIEWPORT);
        check(memGetInt(OUT) == 1 && memGetInt(OUT + 4) == 2 && memGetInt(OUT + 8) == 300 && memGetInt(OUT + 12) == 400, "viewport");
        GlGet.nglGetFloatv(GL11.GL_VIEWPORT, OUT);
        same(memGetFloat(OUT + 8), 300, "float viewport");
        GlCurrent.glColor4ub((byte) 255, (byte) 128, (byte) 0, (byte) 255);
        GlGet.nglGetFloatv(GL11.GL_CURRENT_COLOR, OUT);
        same(memGetFloat(OUT + 4), 128 / 255f, "color");
        check(integer(GL11.GL_CURRENT_COLOR) == Integer.MAX_VALUE, "integer color " + memGetInt(OUT));
        GlFixed.glFogf(GL11.GL_FOG_END, 42.5f);
        same(queried(GL11.GL_FOG_END), 42.5, "fog end");
        GlFixed.glFogi(GL11.GL_FOG_MODE, GL11.GL_EXP2);
        check(integer(GL11.GL_FOG_MODE) == GL11.GL_EXP2, "fog mode");
        GlFixed.glAlphaFunc(GL11.GL_GREATER, 0.25f);
        same(queried(GL11.GL_ALPHA_TEST_REF), 0.25, "alpha ref");
        check(integer(GL11.GL_ALPHA_TEST_FUNC) == GL11.GL_GREATER, "alpha func");
        GlFixed.glColorMask(true, false, true, false);
        GlGet.nglGetBooleanv(GL11.GL_COLOR_WRITEMASK, OUT);
        check(memGetInt(OUT) == 0x00010001, "color mask");
        GlFixed.glColorMask(true, true, true, true);
        GlFixed.glEnable(GL11.GL_CULL_FACE);
        check(integer(GL11.GL_CULL_FACE) == 1, "enable through glGetInteger");
        GlFixed.glDisable(GL11.GL_CULL_FACE);
        check(integer(GL11.GL_CULL_FACE) == 0, "disable through glGetInteger");
        Matrices.glMatrixMode(GL11.GL_MODELVIEW);
        Matrices.glLoadIdentity();
        Matrices.glTranslatef(1, 2, 3);
        GlGet.nglGetFloatv(GL11.GL_MODELVIEW_MATRIX, OUT);
        check(memGetFloat(OUT) == 1 && memGetFloat(OUT + 48) == 1 && memGetFloat(OUT + 56) == 3, "modelview");
        GlGet.nglGetDoublev(GL13.GL_TRANSPOSE_MODELVIEW_MATRIX, OUT);
        check(memGetDouble(OUT + 24) == 1 && memGetDouble(OUT + 88) == 3, "transposed modelview");
        check(integer(GL11.GL_MODELVIEW_STACK_DEPTH) == 1, "stack depth");
        memPutFloat(OUT, 0);
        memPutFloat(OUT + 4, 0);
        memPutFloat(OUT + 8, 0);
        memPutFloat(OUT + 12, 1);
        GlFixed.nglLightfv(GL11.GL_LIGHT0 + 1, GL11.GL_POSITION, OUT);
        GlGet.nglGetLightfv(GL11.GL_LIGHT0 + 1, GL11.GL_POSITION, OUT);
        check(memGetFloat(OUT) == 1 && memGetFloat(OUT + 4) == 2 && memGetFloat(OUT + 8) == 3 && memGetFloat(OUT + 12) == 1, "light position");
        for (int i = 0; i < 4; i++) memPutDouble(OUT + i * 8L, i == 0 ? 1 : 0);
        GlFixed.nglClipPlane(GL11.GL_CLIP_PLANE0, OUT);
        GlGet.nglGetClipPlane(GL11.GL_CLIP_PLANE0, OUT);
        check(memGetDouble(OUT) == 1 && memGetDouble(OUT + 24) == -1, "clip plane in eye space");
        GlFixed.glTexEnvi(GL11.GL_TEXTURE_ENV, GL11.GL_TEXTURE_ENV_MODE, GL13.GL_COMBINE);
        GlGet.nglGetTexEnviv(GL11.GL_TEXTURE_ENV, GL11.GL_TEXTURE_ENV_MODE, OUT);
        check(memGetInt(OUT) == GL13.GL_COMBINE, "tex env");
        GlFixed.glTexEnvi(GL11.GL_TEXTURE_ENV, GL11.GL_TEXTURE_ENV_MODE, GL11.GL_MODULATE);
        check(memUTF8(GlGet.nglGetString(GL11.GL_VERSION)).startsWith("3.3.0 "), "version");
        check(memUTF8(GlGet.nglGetString(GL20C.GL_SHADING_LANGUAGE_VERSION)).equals("3.30"), "GLSL version");
        check(integer(GL30C.GL_NUM_EXTENSIONS) == GlGet.EXTENSIONS.length, "extension count");
        for (int i = 0; i < GlGet.EXTENSIONS.length; i++) check(memUTF8(GlGet.nglGetStringi(GL11.GL_EXTENSIONS, i)).equals(GlGet.EXTENSIONS[i]), "extension");
        int[] used = {0xb00, 0xb21, 0xb22, 0xb44, 0xb50, 0xb54, 0xb60, 0xb62, 0xb63, 0xb64, 0xb65, 0xb66, 0xb71, 0xb72, 0xb74, 0xb90, 0xba0, 0xba2, 0xba6, 0xba7, 0xbc0,
                0xbc1, 0xbc2, 0xbe2, 0xbf0, 0xbf1, 0xbf2, 0xc10, 0xc11, 0xc22, 0xc23, 0xc60, 0xd05, 0xd33, 0xd35, 0xd56, 0xd57, 0xde1, 0x2a00, 0x8009, 0x8037, 0x8038, 0x8069,
                0x809e, 0x809f, 0x80c8, 0x80c9, 0x80ca, 0x80cb, 0x821e, 0x82e8, 0x8450, 0x84e0, 0x84e2, 0x84f6, 0x85b5, 0x8824, 0x8825, 0x883d, 0x8869, 0x8872, 0x8894, 0x88ed,
                0x88ef, 0x88ff, 0x8b49, 0x8b4c, 0x8b8d, 0x8ca6, 0x8caa, 0x8db9, 0x8e72};
        for (int name : used) {
            integer(name);
            noError("glGetInteger(0x" + Integer.toHexString(name) + ")");
            check(memGetInt(OUT) != 0x55555555, "nothing written for 0x" + Integer.toHexString(name));
        }
        check(integer(0x9049) == 0x55555555 && GlGet.glGetError() == GL11.GL_INVALID_ENUM, "unknown enum");
        Matrices.glLoadIdentity();
        GlCurrent.glColor4f(1, 1, 1, 1);
        GlFixed.glAlphaFunc(GL11.GL_ALWAYS, 0);
        GlFixed.glBlendFunc(GL11.GL_ONE, GL11.GL_ZERO);
        System.out.println("getters ok");
    }

    private static Runnable[] calls(int list) {
        try {
            Field table = GlLists.class.getDeclaredField("table");
            table.setAccessible(true);
            return ((Runnable[][]) table.get(null))[list];
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static VertexLayout.Draw draw(int list, int index) {
        return (VertexLayout.Draw) calls(list)[index];
    }

    private static float component(VertexLayout.Draw draw, int vertex, int source, int c) {
        GlVertexArray array = draw.array;
        long at = VertexLayout.data(array, source) + (long) (draw.first + vertex) * array.stride[source];
        return VertexLayout.component(at, array.size[source], array.type[source], array.normalized[source], c);
    }

    public static void lists() {
        int first = GlLists.glGenLists(3);
        check(first > 0 && GlLists.glIsList(first + 2) && !GlLists.glIsList(first + 3), "glGenLists");

        GlLists.glNewList(first, GL11.GL_COMPILE);
        GlArrays.glEnableClientState(GL11.GL_VERTEX_ARRAY);
        GlArrays.glEnableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
        GlArrays.glEnableClientState(GL11.GL_NORMAL_ARRAY);
        for (int quad = 0; quad < 6; quad++) {
            for (int v = 0; v < 4; v++) {
                long at = OUT + v * 24L;
                for (int c = 0; c < 5; c++) memPutFloat(at + c * 4L, quad * 100 + v * 10 + c);
                memPutInt(at + 20, 0x00_00_7F_81);
            }
            GlArrays.nglVertexPointer(3, GL11.GL_FLOAT, 24, OUT);
            GlArrays.nglTexCoordPointer(2, GL11.GL_FLOAT, 24, OUT + 12);
            GlArrays.nglNormalPointer(GL11.GL_BYTE, 24, OUT + 20);
            check(GlLists.recordArrays(GlState.vertexArray, GL11.GL_QUADS, 0, 4), "GL_COMPILE consumes draws");
        }
        GlLists.glEndList();
        check(calls(first).length == 1, "six quads became " + calls(first).length + " calls");
        VertexLayout.Draw model = draw(first, 0);
        check(model.count == 24 && model.mode == GL11.GL_QUADS && model.array.stride[Attr.VERTEX] == 24, "merged draw");
        for (int i = 0; i < 24; i++) {
            float base = i / 4 * 100 + i % 4 * 10;
            for (int c = 0; c < 3; c++) same(component(model, i, Attr.VERTEX, c), base + c, "list position");
            for (int c = 0; c < 2; c++) same(component(model, i, Attr.TEXCOORD0, c), base + 3 + c, "list texture coordinate");
            same(component(model, i, Attr.NORMAL, 0), -1, "list normal x");
            same(component(model, i, Attr.NORMAL, 1), 1, "list normal y");
        }
        GlArrays.glDisableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
        GlArrays.glDisableClientState(GL11.GL_NORMAL_ARRAY);

        memPutInt(OUT, 0);
        GlBuffers.nglGenBuffers(1, OUT);
        int buffer = memGetInt(OUT);
        GlBuffers.glBindBuffer(GL15C.GL_ARRAY_BUFFER, buffer);
        for (int v = 0; v < 4; v++) {
            for (int c = 0; c < 3; c++) memPutDouble(OUT + v * 27L + c * 8L, v * 10 + c);
            for (int c = 0; c < 3; c++) memPutByte(OUT + v * 27L + 24 + c, (byte) (v * 3 + c));
        }
        GlBuffers.nglBufferData(GL15C.GL_ARRAY_BUFFER, 108, OUT, GL15C.GL_STATIC_DRAW);
        GlArrays.nglVertexPointer(3, GL11.GL_DOUBLE, 27, 0);
        GlArrays.nglColorPointer(3, GL11.GL_UNSIGNED_BYTE, 27, 24);
        GlArrays.glEnableClientState(GL11.GL_COLOR_ARRAY);
        int[] indices = {2, 1, 0, 3, 3, 1, 9};
        for (int i = 0; i < indices.length; i++) memPutShort(OUT + i * 2L, (short) indices[i]);
        GlLists.glNewList(first + 1, GL11.GL_COMPILE_AND_EXECUTE);
        check(!GlLists.recordElements(GlState.vertexArray, GL11.GL_TRIANGLES, 7, GL11.GL_UNSIGNED_SHORT, OUT), "COMPILE_AND_EXECUTE leaves the draw to the caller");
        GlLists.glEndList();
        VertexLayout.Draw indexed = draw(first + 1, 0);
        check(indexed.count == 6 && indexed.array.type[Attr.VERTEX] == GL11.GL_FLOAT && indexed.array.stride[Attr.VERTEX] == 16, "indexed copy");
        for (int i = 0; i < 6; i++) {
            for (int c = 0; c < 3; c++) same(component(indexed, i, Attr.VERTEX, c), indices[i] * 10 + c, "indexed position");
            for (int c = 0; c < 3; c++) same(component(indexed, i, Attr.COLOR, c), (indices[i] * 3 + c) / 255f, "indexed color");
            same(component(indexed, i, Attr.COLOR, 3), 1, "indexed alpha");
        }
        GlBuffers.glBindBuffer(GL15C.GL_ARRAY_BUFFER, 0);
        memPutInt(OUT, buffer);
        GlBuffers.nglDeleteBuffers(1, OUT);
        GlArrays.glDisableClientState(GL11.GL_COLOR_ARRAY);
        GlArrays.glDisableClientState(GL11.GL_VERTEX_ARRAY);

        GlCurrent.glColor4f(1, 1, 1, 1);
        GlLists.glNewList(first + 2, GL11.GL_COMPILE);
        GlCurrent.glColor3f(0.25f, 0.5f, 0.75f);
        GlFixed.glEnable(GL11.GL_BLEND);
        Matrices.glTranslatef(5, 0, 0);
        Matrices.glScalef(2, 2, 2);
        GlLists.glEndList();
        check(GlState.colorR == 1 && !GlState.blend && Matrices.modelview[12] == 0, "GL_COMPILE changed state");
        GlLists.glCallList(first + 2);
        check(GlState.colorR == 0.25f && GlState.colorB == 0.75f && GlState.blend && Matrices.modelview[12] == 5 && Matrices.modelview[0] == 2, "list playback");
        Matrices.glLoadIdentity();
        GlFixed.glDisable(GL11.GL_BLEND);

        int outer = GlLists.glGenLists(1);
        GlLists.glNewList(outer, GL11.GL_COMPILE);
        GlLists.glListBase(first);
        memPutByte(OUT, (byte) 2);
        memPutByte(OUT + 1, (byte) 2);
        GlLists.nglCallLists(2, GL11.GL_UNSIGNED_BYTE, OUT);
        GlLists.glListBase(0);
        GlLists.glEndList();
        memPutByte(OUT, (byte) 0);
        GlLists.glCallList(outer);
        check(Matrices.modelview[12] == 15 && Matrices.modelview[0] == 4, "nested lists");
        Matrices.glLoadIdentity();
        GlFixed.glDisable(GL11.GL_BLEND);
        GlCurrent.glColor4f(1, 1, 1, 1);

        GlLists.glNewList(outer, GL11.GL_COMPILE_AND_EXECUTE);
        Matrices.glTranslatef(1, 0, 0);
        GlLists.glEndList();
        check(Matrices.modelview[12] == 1, "COMPILE_AND_EXECUTE runs once, got " + Matrices.modelview[12]);
        Matrices.glLoadIdentity();

        long page = model.page.block();
        for (int round = 0; round < 40; round++) {
            for (int i = 0; i < 100; i++) {
                GlLists.glNewList(outer, GL11.GL_COMPILE);
                GlImmediate.glBegin(GL11.GL_QUADS);
                for (int v = 0; v < 400; v++) GlImmediate.glVertex3f(v, i, round);
                GlImmediate.glEnd();
                GlLists.glEndList();
            }
            Frames.present();
        }
        check(draw(outer, 0).count == 400 && component(draw(outer, 0), 399, Attr.VERTEX, 0) == 399 && component(draw(outer, 0), 0, Attr.VERTEX, 2) == 39, "rebuilt list");
        check(pages(VertexLayout.POSITION) <= 5, "pages leak: " + pages(VertexLayout.POSITION));
        check(page == draw(first, 0).page.block(), "other layouts keep their page");
        GlLists.glDeleteLists(first, 3);
        GlLists.glDeleteLists(outer, 1);
        check(!GlLists.glIsList(first) && GlLists.glGenLists(1) == first, "names are reused");
        GlLists.glDeleteLists(first, 1);
        noError("lists");
        System.out.println("lists ok");
    }

    @SuppressWarnings("unchecked")
    private static <T> T hidden(Class<?> owner, String field, Object instance) {
        try {
            Field found = owner.getDeclaredField(field);
            found.setAccessible(true);
            return (T) found.get(instance);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static int pages(VertexLayout layout) {
        return FixedTests.<List<VertexLayout.Page>>hidden(VertexLayout.class, "pages", layout).size();
    }

    public static void cleanUp() {
        for (VertexLayout layout : FixedTests.<List<VertexLayout>>hidden(VertexLayout.class, "ALL", null)) {
            for (VertexLayout.Page page : FixedTests.<List<VertexLayout.Page>>hidden(VertexLayout.class, "pages", layout)) GlBuffers.destroy(page.buffer());
        }
        GlFramebuffer framebuffer = GlState.defaultFramebuffer;
        if (framebuffer.color[0] != null) {
            GlTextures.release(framebuffer.color[0]);
            GlTextures.release(framebuffer.depth);
        }
        for (int i = 0; i < 4; i++) Frames.present();
        for (ArrayDeque<Object> pool : FixedTests.<ArrayDeque<Object>[]>hidden(GlBuffers.class, "POOL", null)) {
            if (pool == null) continue;
            for (Object storage : pool) {
                Memory.destroyBuffer(hidden(storage.getClass(), "buffer", storage), hidden(storage.getClass(), "allocation", storage));
            }
        }
        for (int i = 0; i < 4; i++) Frames.present();
    }

    public static void immediate() {
        GlCurrent.glColor4f(0.5f, 0.5f, 0.5f, 1);
        int list = GlLists.glGenLists(1);
        GlLists.glNewList(list, GL11.GL_COMPILE);
        GlImmediate.glBegin(GL11.GL_QUADS);
        GlCurrent.glTexCoord2f(1, 2);
        GlImmediate.glVertex3f(1, 2, 3);
        GlCurrent.glColor4ub((byte) 255, (byte) 0, (byte) 51, (byte) 255);
        GlImmediate.glVertex2d(4, 5);
        GlCurrent.glTexCoord2d(3, 4);
        GlCurrent.glNormal3b((byte) 0, (byte) 127, (byte) 0);
        GlImmediate.glVertex2i(6, 7);
        GlImmediate.glVertex4f(8, 9, 10, 2);
        GlImmediate.glVertex3f(99, 99, 99);
        GlImmediate.glEnd();
        GlLists.glEndList();
        check(GlState.colorR == 0.5f && GlState.texCoord[0] == 0, "GL_COMPILE changed the current color");
        VertexLayout.Draw draw = draw(list, 0);
        check(draw.count == 4, "unfinished quad kept: " + draw.count);
        float[][] position = {{1, 2, 3, 1}, {4, 5, 0, 1}, {6, 7, 0, 1}, {8, 9, 10, 2}};
        float[][] color = {{0.5f, 0.5f, 0.5f, 1}, {1, 0, 0.2f, 1}, {1, 0, 0.2f, 1}, {1, 0, 0.2f, 1}};
        float[][] texture = {{1, 2}, {1, 2}, {3, 4}, {3, 4}};
        float[] normalY = {GlState.normalY, GlState.normalY, 1, 1};
        for (int v = 0; v < 4; v++) {
            for (int c = 0; c < 4; c++) {
                same(component(draw, v, Attr.VERTEX, c), position[v][c], "position " + v + "." + c);
                same(component(draw, v, Attr.COLOR, c), color[v][c], "color " + v + "." + c);
            }
            for (int c = 0; c < 2; c++) same(component(draw, v, Attr.TEXCOORD0, c), texture[v][c], "texture coordinate " + v);
            same(component(draw, v, Attr.NORMAL, 1), normalY[v], "normal " + v);
        }
        for (Runnable call : calls(list)) if (!(call instanceof VertexLayout.Draw)) call.run();
        check(GlState.colorR == 1 && GlState.colorG == 0 && GlState.texCoord[0] == 3 && GlState.normalY == 1, "last values stay current after the list");

        GlLists.glNewList(list, GL11.GL_COMPILE);
        GlImmediate.glBegin(GL11.GL_TRIANGLES);
        for (int i = 0; i < 30000; i++) {
            if (i == 20000) GlCurrent.glColor3f(0, 1, 0);
            GlImmediate.glVertex3f(i, -i, 0.5f);
        }
        GlImmediate.glEnd();
        GlLists.glEndList();
        draw = draw(list, 0);
        check(draw.count == 30000, "large primitive");
        for (int i = 0; i < 30000; i += 77) {
            same(component(draw, i, Attr.VERTEX, 1), -i, "large position");
            same(component(draw, i, Attr.COLOR, 0), i < 20000 ? 1 : 0, "large color");
        }
        GlImmediate.glEnd();
        check(GlGet.glGetError() == GL11.GL_INVALID_OPERATION, "glEnd without glBegin");
        GlLists.glDeleteLists(list, 1);

        memPutFloat(OUT, 0.25f);
        memPutFloat(OUT + 4, 0.75f);
        memPutInt(OUT + 8, 0xFF00FF00);
        for (int i = 0; i < 3; i++) memPutFloat(OUT + 12 + i * 4L, i + 1);
        GlImmediate.nglInterleavedArrays(GL11.GL_T2F_C4UB_V3F, 0, OUT);
        GlVertexArray array = GlState.vertexArray;
        check(array.enabled == (1 << Attr.VERTEX | 1 << Attr.COLOR | 1 << Attr.TEXCOORD0) && array.stride[Attr.VERTEX] == 24 && array.pointer[Attr.VERTEX] == OUT + 12, "glInterleavedArrays");
        GlLists.glNewList(list, GL11.GL_COMPILE);
        GlImmediate.glBegin(GL11.GL_POINTS);
        GlImmediate.glArrayElement(0);
        GlImmediate.glEnd();
        GlLists.glEndList();
        draw = draw(list, 0);
        same(component(draw, 0, Attr.VERTEX, 2), 3, "array element position");
        same(component(draw, 0, Attr.COLOR, 1), 1, "array element color");
        same(component(draw, 0, Attr.TEXCOORD0, 1), 0.75, "array element texture coordinate");
        GlLists.glDeleteLists(list, 1);
        for (int cap : new int[]{GL11.GL_VERTEX_ARRAY, GL11.GL_COLOR_ARRAY, GL11.GL_TEXTURE_COORD_ARRAY}) GlArrays.glDisableClientState(cap);
        GlCurrent.glColor4f(1, 1, 1, 1);
        noError("immediate");
        System.out.println("immediate ok");
    }

    private static int pixel(int x, int y) {
        GlFramebuffers.nglReadPixels(x, y, 1, 1, GL12C.GL_BGRA, GL11.GL_UNSIGNED_BYTE, OUT);
        return memGetInt(OUT);
    }

    private static void expect(int x, int y, int argb, String what) {
        int actual = pixel(x, y);
        check(actual == argb, what + " at " + x + ", " + y + ": " + Integer.toHexString(actual) + " instead of " + Integer.toHexString(argb));
    }

    private static void quad(float x, float y, float size) {
        GlImmediate.glBegin(GL11.GL_QUADS);
        GlImmediate.glVertex2f(x, y);
        GlImmediate.glVertex2f(x + size, y);
        GlImmediate.glVertex2f(x + size, y + size);
        GlImmediate.glVertex2f(x, y + size);
        GlImmediate.glEnd();
    }

    private static void lineColors() {
        int red = 0xFFFF0000, green = 0xFF00FF00, blue = 0xFF0000FF;
        int[] modes = {GL11.GL_LINES, GL11.GL_LINE_STRIP, GL11.GL_LINE_LOOP};
        int[][] wanted = {{green, 0xFF000000, 0xFF000000}, {green, blue, 0xFF000000}, {green, blue, red}};
        for (float width : new float[]{1, 3}) {
            for (int kind = 0; kind < 3; kind++) {
                for (int indexed = 0; indexed < 2; indexed++) {
                    GlFramebuffers.glClear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
                    GlFixed.glShadeModel(GL11.GL_FLAT);
                    GlFixed.glLineWidth(width);
                    float[] corners = {8.5f, 8.5f, 40.5f, 8.5f, 40.5f, 40.5f};
                    int[] colors = {0xFF0000FF, 0xFF00FF00, 0xFFFF0000};
                    for (int i = 0; i < 3; i++) {
                        memPutFloat(OUT + i * 12L, corners[i * 2]);
                        memPutFloat(OUT + i * 12L + 4, corners[i * 2 + 1]);
                        memPutInt(OUT + i * 12L + 8, colors[i]);
                        memPutShort(OUT + 64 + i * 2L, (short) i);
                    }
                    GlArrays.nglVertexPointer(2, GL11.GL_FLOAT, 12, OUT);
                    GlArrays.nglColorPointer(4, GL11.GL_UNSIGNED_BYTE, 12, OUT + 8);
                    GlArrays.glEnableClientState(GL11.GL_VERTEX_ARRAY);
                    GlArrays.glEnableClientState(GL11.GL_COLOR_ARRAY);
                    if (indexed == 0) GlDraw.glDrawArrays(modes[kind], 0, 3);
                    else GlDraw.nglDrawElements(modes[kind], 3, GL11.GL_UNSIGNED_SHORT, OUT + 64);
                    GlArrays.glDisableClientState(GL11.GL_VERTEX_ARRAY);
                    GlArrays.glDisableClientState(GL11.GL_COLOR_ARRAY);
                    String what = "flat line, mode " + modes[kind] + ", width " + width + ", indexed " + indexed;
                    expect(24, 8, wanted[kind][0], what);
                    expect(40, 24, wanted[kind][1], what);
                    expect(24, 24, wanted[kind][2], what);
                }
            }
        }
        GlFixed.glShadeModel(GL11.GL_SMOOTH);
        GlFixed.glLineWidth(1);
        GlCurrent.glColor4f(1, 1, 1, 1);
        noError("line colors");
        System.out.println("line colors ok");
    }

    public static void draws() {
        GlFramebuffers.resizeDefault(64, 64);
        GlFixed.glViewport(0, 0, 64, 64);
        GlFixed.glClearColor(0, 0, 0, 1);
        GlFramebuffers.glClear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
        Matrices.glMatrixMode(GL11.GL_PROJECTION);
        Matrices.glLoadIdentity();
        Matrices.glOrtho(0, 64, 0, 64, -1, 1);
        Matrices.glMatrixMode(GL11.GL_MODELVIEW);
        Matrices.glLoadIdentity();

        lineColors();
        GlFramebuffers.glClear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
        GlCurrent.glColor4f(1, 0, 0, 1);
        quad(0, 0, 16);
        GlCurrent.glColor4f(0, 1, 0, 1);
        quad(16, 0, 16);
        int list = GlLists.glGenLists(2);
        GlLists.glNewList(list, GL11.GL_COMPILE);
        quad(0, 0, 8);
        quad(8, 8, 8);
        GlLists.glEndList();
        check(calls(list).length == 1, "single draw list");
        GlCurrent.glColor4f(0, 0, 1, 1);
        Matrices.glTranslatef(32, 0, 0);
        GlLists.glCallList(list);
        Matrices.glTranslatef(0, 32, 0);
        GlCurrent.glColor4f(1, 1, 0, 1);
        GlLists.glCallList(list);
        GlLists.glNewList(list + 1, GL11.GL_COMPILE_AND_EXECUTE);
        Matrices.glPushMatrix();
        Matrices.glTranslatef(-32, 0, 0);
        GlCurrent.glColor4f(1, 0, 1, 1);
        GlLists.glCallList(list);
        Matrices.glPopMatrix();
        GlLists.glEndList();
        Matrices.glLoadIdentity();
        expect(4, 4, 0xFFFF0000, "immediate red");
        expect(20, 4, 0xFF00FF00, "immediate green");
        expect(36, 4, 0xFF0000FF, "list");
        expect(44, 12, 0xFF0000FF, "merged second quad");
        expect(44, 4, 0xFF000000, "gap");
        expect(36, 36, 0xFFFFFF00, "list with another matrix and color");
        expect(4, 36, 0xFFFF00FF, "compile and execute");

        ThreadMXBean threads = (ThreadMXBean) ManagementFactory.getThreadMXBean();
        long allocated = 0, time = 0;
        for (int round = 0; round < 30; round++) {
            Frames.present();
            long before = threads.getCurrentThreadAllocatedBytes(), start = System.nanoTime();
            for (int i = 0; i < 2000; i++) {
                Matrices.glPushMatrix();
                Matrices.glTranslatef(i & 31, 0, 0);
                GlLists.glCallList(list);
                Matrices.glPopMatrix();
            }
            time = System.nanoTime() - start;
            allocated = threads.getCurrentThreadAllocatedBytes() - before;
        }
        System.out.println("glCallList: " + time / 2000 + " ns, " + allocated / 2000 + " bytes each");
        for (int round = 0; round < 30; round++) {
            Frames.present();
            long before = threads.getCurrentThreadAllocatedBytes(), start = System.nanoTime();
            for (int i = 0; i < 2000; i++) quad(i & 31, 0, 8);
            time = System.nanoTime() - start;
            allocated = threads.getCurrentThreadAllocatedBytes() - before;
        }
        System.out.println("glBegin quad: " + time / 2000 + " ns, " + allocated / 2000 + " bytes each");
        GlLists.glDeleteLists(list, 2);
        noError("draws");
        Frames.present();
        System.out.println("draws ok");
    }
}
