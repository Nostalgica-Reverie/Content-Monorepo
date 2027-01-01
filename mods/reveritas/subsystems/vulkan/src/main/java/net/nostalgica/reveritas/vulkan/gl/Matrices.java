package net.nostalgica.reveritas.vulkan.gl;

import static org.lwjgl.system.MemoryUtil.memGetDouble;
import static org.lwjgl.system.MemoryUtil.memGetFloat;
import static org.lwjgl.system.MemoryUtil.memPutFloat;

import java.util.Arrays;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL11C;

public final class Matrices {
    static final int DEPTH = 32;
    private static final int UNITS = 8;
    private static final int GL_COLOR = 0x1800;

    public static float[] modelview;
    public static float[] projection;
    public static final float[][] texture = new float[UNITS][];

    private static final float[][] MODELVIEW = stack(DEPTH);
    private static final float[][] PROJECTION = stack(DEPTH);
    private static final float[][] COLOR = stack(2);
    private static final float[][][] TEXTURE = new float[UNITS][][];
    private static int modelviewDepth, projectionDepth, colorDepth;
    private static final int[] TEXTURE_DEPTH = new int[UNITS];

    static int mode = GL11.GL_MODELVIEW;
    private static float[] current;
    private static int dirtyBits = Dirty.MATRIX;

    private static final float[] MVP = new float[16];
    private static boolean mvpValid;
    private static final float[] OPERAND = new float[16];

    static {
        modelview = MODELVIEW[0];
        projection = PROJECTION[0];
        current = modelview;
        for (int i = 0; i < UNITS; i++) {
            TEXTURE[i] = stack(DEPTH);
            texture[i] = TEXTURE[i][0];
        }
    }

    private Matrices() {
    }

    private static float[][] stack(int depth) {
        float[][] stack = new float[depth][];
        for (int i = 0; i < depth; i++) stack[i] = identity();
        return stack;
    }

    public static float[] identity() {
        return new float[]{1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1};
    }

    private static int unit() {
        return Math.min(GlState.activeTexture, UNITS - 1);
    }

    private static float[] top() {
        float[] top = current;
        return top != null ? top : texture[unit()];
    }

    private static void changed() {
        mvpValid = false;
        GlState.dirty |= dirtyBits;
    }

    public static void glMatrixMode(int matrixMode) {
        if (GlLists.recording && GlLists.add(() -> glMatrixMode(matrixMode))) return;
        if (matrixMode == mode) return;
        switch (matrixMode) {
            case GL11.GL_MODELVIEW -> {
                current = modelview;
                dirtyBits = Dirty.MATRIX;
            }
            case GL11.GL_PROJECTION -> {
                current = projection;
                dirtyBits = Dirty.MATRIX;
            }
            case GL11C.GL_TEXTURE -> {
                current = null;
                dirtyBits = Dirty.FIXED | Dirty.PROGRAM;
            }
            case GL_COLOR -> {
                current = COLOR[colorDepth];
                dirtyBits = 0;
            }
            default -> {
                GlFixed.error(GL11C.GL_INVALID_ENUM);
                return;
            }
        }
        mode = matrixMode;
    }

    public static void glPushMatrix() {
        if (GlLists.recording && GlLists.add(Matrices::glPushMatrix)) return;
        float[] from = top();
        float[][] stack = switch (mode) {
            case GL11.GL_MODELVIEW -> MODELVIEW;
            case GL11.GL_PROJECTION -> PROJECTION;
            case GL11C.GL_TEXTURE -> TEXTURE[unit()];
            default -> COLOR;
        };
        int depth = depth(mode) + 1;
        if (depth == stack.length) {
            GlFixed.error(GL11C.GL_STACK_OVERFLOW);
            return;
        }
        setDepth(depth);
        System.arraycopy(from, 0, stack[depth], 0, 16);
        select(stack[depth]);
    }

    public static void glPopMatrix() {
        if (GlLists.recording && GlLists.add(Matrices::glPopMatrix)) return;
        int depth = depth(mode);
        if (depth == 0) {
            GlFixed.error(GL11C.GL_STACK_UNDERFLOW);
            return;
        }
        setDepth(--depth);
        select(switch (mode) {
            case GL11.GL_MODELVIEW -> MODELVIEW[depth];
            case GL11.GL_PROJECTION -> PROJECTION[depth];
            case GL11C.GL_TEXTURE -> TEXTURE[unit()][depth];
            default -> COLOR[depth];
        });
        changed();
    }

    static float[] level(int matrixMode, int depth) {
        return (matrixMode == GL11.GL_MODELVIEW ? MODELVIEW : PROJECTION)[depth];
    }

    static int depth(int matrixMode) {
        return switch (matrixMode) {
            case GL11.GL_MODELVIEW -> modelviewDepth;
            case GL11.GL_PROJECTION -> projectionDepth;
            case GL11C.GL_TEXTURE -> TEXTURE_DEPTH[unit()];
            default -> colorDepth;
        };
    }

    private static void setDepth(int depth) {
        switch (mode) {
            case GL11.GL_MODELVIEW -> modelviewDepth = depth;
            case GL11.GL_PROJECTION -> projectionDepth = depth;
            case GL11C.GL_TEXTURE -> TEXTURE_DEPTH[unit()] = depth;
            default -> colorDepth = depth;
        }
    }

    private static void select(float[] top) {
        switch (mode) {
            case GL11.GL_MODELVIEW -> current = modelview = top;
            case GL11.GL_PROJECTION -> current = projection = top;
            case GL11C.GL_TEXTURE -> texture[unit()] = top;
            default -> current = top;
        }
    }

    public static void glLoadIdentity() {
        if (GlLists.recording) Trace.fail();
        if (GlLists.recording && GlLists.add(Matrices::glLoadIdentity)) return;
        float[] m = top();
        m[1] = m[2] = m[3] = m[4] = m[6] = m[7] = m[8] = m[9] = m[11] = m[12] = m[13] = m[14] = 0f;
        m[0] = m[5] = m[10] = m[15] = 1f;
        changed();
    }

    private static float[] read(long address, boolean isDouble, boolean transposed) {
        float[] out = new float[16];
        readInto(out, address, isDouble, transposed);
        return out;
    }

    static void readInto(float[] out, long address, boolean isDouble, boolean transposed) {
        for (int i = 0; i < 16; i++) {
            int at = transposed ? (i & 3) << 2 | i >> 2 : i;
            out[at] = isDouble ? (float) memGetDouble(address + i * 8L) : memGetFloat(address + i * 4L);
        }
    }

    private static void load(float[] m) {
        System.arraycopy(m, 0, top(), 0, 16);
        changed();
    }

    private static void loadFrom(long address, boolean isDouble, boolean transposed) {
        if (GlLists.recording) {
            float[] copy = read(address, isDouble, transposed);
            Trace.fail();
            if (GlLists.add(() -> load(copy))) return;
        }
        readInto(top(), address, isDouble, transposed);
        changed();
    }

    private static void multiplyFrom(long address, boolean isDouble, boolean transposed) {
        if (GlLists.recording) {
            float[] copy = read(address, isDouble, transposed);
            for (int i = 0; i < 16; i += 4) Trace.moved(6, copy[i], copy[i + 1], copy[i + 2], copy[i + 3]);
            if (GlLists.add(() -> multiply(copy))) return;
        }
        readInto(OPERAND, address, isDouble, transposed);
        multiply(OPERAND);
    }

    private static void multiply(float[] b) {
        float[] m = top();
        multiply(m, b, m);
        changed();
    }

    static void multiply(float[] a, float[] b, float[] out) {
        for (int row = 0; row < 4; row++) {
            float a0 = a[row], a1 = a[row + 4], a2 = a[row + 8], a3 = a[row + 12];
            out[row] = a0 * b[0] + a1 * b[1] + a2 * b[2] + a3 * b[3];
            out[row + 4] = a0 * b[4] + a1 * b[5] + a2 * b[6] + a3 * b[7];
            out[row + 8] = a0 * b[8] + a1 * b[9] + a2 * b[10] + a3 * b[11];
            out[row + 12] = a0 * b[12] + a1 * b[13] + a2 * b[14] + a3 * b[15];
        }
    }

    public static void nglLoadMatrixf(long m) {
        loadFrom(m, false, false);
    }

    public static void nglLoadMatrixd(long m) {
        loadFrom(m, true, false);
    }

    public static void nglLoadTransposeMatrixf(long m) {
        loadFrom(m, false, true);
    }

    public static void nglLoadTransposeMatrixd(long m) {
        loadFrom(m, true, true);
    }

    public static void nglMultMatrixf(long m) {
        multiplyFrom(m, false, false);
    }

    public static void nglMultMatrixd(long m) {
        multiplyFrom(m, true, false);
    }

    public static void nglMultTransposeMatrixf(long m) {
        multiplyFrom(m, false, true);
    }

    public static void nglMultTransposeMatrixd(long m) {
        multiplyFrom(m, true, true);
    }

    public static void glTranslatef(float x, float y, float z) {
        Trace.moved(1, x, y, z, 0f);
        if (GlLists.recording && GlLists.add(() -> glTranslatef(x, y, z))) return;
        if (x == 0f && y == 0f && z == 0f) return;
        translate(top(), x, y, z);
        changed();
    }

    static void translate(float[] m, float x, float y, float z) {
        m[12] += m[0] * x + m[4] * y + m[8] * z;
        m[13] += m[1] * x + m[5] * y + m[9] * z;
        m[14] += m[2] * x + m[6] * y + m[10] * z;
        m[15] += m[3] * x + m[7] * y + m[11] * z;
    }

    public static void glTranslated(double x, double y, double z) {
        glTranslatef((float) x, (float) y, (float) z);
    }

    public static void glScalef(float x, float y, float z) {
        Trace.moved(2, x, y, z, 0f);
        if (GlLists.recording && GlLists.add(() -> glScalef(x, y, z))) return;
        if (x == 1f && y == 1f && z == 1f) return;
        scale(top(), x, y, z);
        changed();
    }

    static void scale(float[] m, float x, float y, float z) {
        for (int i = 0; i < 4; i++) {
            m[i] *= x;
            m[i + 4] *= y;
            m[i + 8] *= z;
        }
    }

    public static void glScaled(double x, double y, double z) {
        glScalef((float) x, (float) y, (float) z);
    }

    public static void glRotatef(float angle, float x, float y, float z) {
        Trace.moved(3, angle, x, y, z);
        if (GlLists.recording && GlLists.add(() -> glRotatef(angle, x, y, z))) return;
        rotate(angle, x, y, z);
    }

    public static void glRotated(double angle, double x, double y, double z) {
        Trace.moved(4, (float) angle, (float) x, (float) y, (float) z);
        if (GlLists.recording && GlLists.add(() -> glRotated(angle, x, y, z))) return;
        rotate(angle, (float) x, (float) y, (float) z);
    }

    private static void rotate(double angle, float x, float y, float z) {
        if (angle == 0) return;
        sinCos(angle);
        if (rotate(top(), sin, cos, x, y, z)) changed();
    }

    static boolean rotate(float[] m, float s, float c, float x, float y, float z) {
        if (x == 0f && y == 0f) {
            if (z == 0f) return false;
            rotateColumns(m, 0, 4, c, z < 0f ? -s : s);
        } else if (y == 0f && z == 0f) {
            rotateColumns(m, 4, 8, c, x < 0f ? -s : s);
        } else if (x == 0f && z == 0f) {
            rotateColumns(m, 8, 0, c, y < 0f ? -s : s);
        } else {
            float scale = (float) (1 / Math.sqrt((double) x * x + (double) y * y + (double) z * z));
            float nx = x * scale, ny = y * scale, nz = z * scale, k = 1f - c;
            float r00 = nx * nx * k + c, r01 = ny * nx * k + nz * s, r02 = nz * nx * k - ny * s;
            float r10 = nx * ny * k - nz * s, r11 = ny * ny * k + c, r12 = nz * ny * k + nx * s;
            float r20 = nx * nz * k + ny * s, r21 = ny * nz * k - nx * s, r22 = nz * nz * k + c;
            for (int i = 0; i < 4; i++) {
                float a = m[i], b = m[i + 4], d = m[i + 8];
                m[i] = a * r00 + b * r01 + d * r02;
                m[i + 4] = a * r10 + b * r11 + d * r12;
                m[i + 8] = a * r20 + b * r21 + d * r22;
            }
        }
        return true;
    }

    static float sin, cos;

    static void sinCos(double degrees) {
        long computed = computeSinCos(degrees);
        sin = Float.intBitsToFloat((int) (computed >> 32));
        cos = Float.intBitsToFloat((int) computed);
    }

    static long computeSinCos(double degrees) {
        if (!(Math.abs(degrees) < 1e9)) {
            return pack((float) Math.sin(Math.toRadians(degrees)), (float) Math.cos(Math.toRadians(degrees)));
        }
        long quarter = (long) (degrees / 90 + (degrees < 0 ? -0.5 : 0.5));
        double x = (degrees - quarter * 90) * (Math.PI / 180), y = x * x;
        double s = x * (1 + y * (-1 / 6.0 + y * (1 / 120.0 + y * (-1 / 5040.0 + y * (1 / 362880.0 + y * (-1 / 39916800.0))))));
        double c = 1 + y * (-1 / 2.0 + y * (1 / 24.0 + y * (-1 / 720.0 + y * (1 / 40320.0 + y * (-1 / 3628800.0 + y * (1 / 479001600.0))))));
        boolean swap = (quarter & 1) != 0;
        double a = swap ? c : s, b = swap ? s : c;
        return pack((float) ((quarter & 2) != 0 ? -a : a), (float) ((quarter + 1 & 2) != 0 ? -b : b));
    }

    private static long pack(float a, float b) {
        return (long) Float.floatToRawIntBits(a) << 32 | Float.floatToRawIntBits(b) & 0xFFFFFFFFL;
    }

    private static void rotateColumns(float[] m, int u, int v, float c, float s) {
        for (int i = 0; i < 4; i++) {
            float a = m[u + i], b = m[v + i];
            m[u + i] = a * c + b * s;
            m[v + i] = b * c - a * s;
        }
    }

    public static void glOrtho(double left, double right, double bottom, double top, double near, double far) {
        if (GlLists.recording) Trace.fail();
        if (GlLists.recording && GlLists.add(() -> glOrtho(left, right, bottom, top, near, far))) return;
        if (left == right || bottom == top || near == far) {
            GlFixed.error(GL11C.GL_INVALID_VALUE);
            return;
        }
        ortho(OPERAND, left, right, bottom, top, near, far);
        multiply(OPERAND);
    }

    static void ortho(float[] o, double left, double right, double bottom, double top, double near, double far) {
        Arrays.fill(o, 0f);
        o[0] = (float) (2 / (right - left));
        o[5] = (float) (2 / (top - bottom));
        o[10] = (float) (-2 / (far - near));
        o[12] = (float) (-(right + left) / (right - left));
        o[13] = (float) (-(top + bottom) / (top - bottom));
        o[14] = (float) (-(far + near) / (far - near));
        o[15] = 1f;
    }

    public static void glFrustum(double left, double right, double bottom, double top, double near, double far) {
        if (GlLists.recording) Trace.fail();
        if (GlLists.recording && GlLists.add(() -> glFrustum(left, right, bottom, top, near, far))) return;
        if (left == right || bottom == top || near == far || near <= 0 || far <= 0) {
            GlFixed.error(GL11C.GL_INVALID_VALUE);
            return;
        }
        frustum(OPERAND, left, right, bottom, top, near, far);
        multiply(OPERAND);
    }

    static void frustum(float[] o, double left, double right, double bottom, double top, double near, double far) {
        Arrays.fill(o, 0f);
        o[0] = (float) (2 * near / (right - left));
        o[5] = (float) (2 * near / (top - bottom));
        o[8] = (float) ((right + left) / (right - left));
        o[9] = (float) ((top + bottom) / (top - bottom));
        o[10] = (float) (-(far + near) / (far - near));
        o[11] = -1f;
        o[14] = (float) (-2 * far * near / (far - near));
    }

    static boolean invert(float[] m, float[] out) {
        double a = (double) m[0] * m[5] - (double) m[1] * m[4], b = (double) m[0] * m[6] - (double) m[2] * m[4];
        double c = (double) m[0] * m[7] - (double) m[3] * m[4], d = (double) m[1] * m[6] - (double) m[2] * m[5];
        double e = (double) m[1] * m[7] - (double) m[3] * m[5], f = (double) m[2] * m[7] - (double) m[3] * m[6];
        double g = (double) m[8] * m[13] - (double) m[9] * m[12], h = (double) m[8] * m[14] - (double) m[10] * m[12];
        double i = (double) m[8] * m[15] - (double) m[11] * m[12], j = (double) m[9] * m[14] - (double) m[10] * m[13];
        double k = (double) m[9] * m[15] - (double) m[11] * m[13], l = (double) m[10] * m[15] - (double) m[11] * m[14];
        double det = a * l - b * k + c * j + d * i - e * h + f * g;
        if (det == 0) return false;
        det = 1 / det;
        out[0] = (float) ((m[5] * l - m[6] * k + m[7] * j) * det);
        out[1] = (float) ((-m[1] * l + m[2] * k - m[3] * j) * det);
        out[2] = (float) ((m[13] * f - m[14] * e + m[15] * d) * det);
        out[3] = (float) ((-m[9] * f + m[10] * e - m[11] * d) * det);
        out[4] = (float) ((-m[4] * l + m[6] * i - m[7] * h) * det);
        out[5] = (float) ((m[0] * l - m[2] * i + m[3] * h) * det);
        out[6] = (float) ((-m[12] * f + m[14] * c - m[15] * b) * det);
        out[7] = (float) ((m[8] * f - m[10] * c + m[11] * b) * det);
        out[8] = (float) ((m[4] * k - m[5] * i + m[7] * g) * det);
        out[9] = (float) ((-m[0] * k + m[1] * i - m[3] * g) * det);
        out[10] = (float) ((m[12] * e - m[13] * c + m[15] * a) * det);
        out[11] = (float) ((-m[8] * e + m[9] * c - m[11] * a) * det);
        out[12] = (float) ((-m[4] * j + m[5] * h - m[6] * g) * det);
        out[13] = (float) ((m[0] * j - m[1] * h + m[2] * g) * det);
        out[14] = (float) ((-m[12] * d + m[13] * b - m[14] * a) * det);
        out[15] = (float) ((m[8] * d - m[9] * b + m[10] * a) * det);
        return true;
    }

    public static final int BLOCK_SIZE = 176;

    private static void put(long address, float[] m) {
        for (int i = 0; i < 16; i++) memPutFloat(address + i * 4L, m[i]);
    }

    public static final int SLOTS = 16384 / BLOCK_SIZE;

    static void putSlot(long address) {
        putMvp(address + 64);
        putModelview(address);
    }

    public static void putBlock(long address) {
        put(address + 64, projection);
        putModelview(address);
    }

    private static void putModelview(long address) {
        float[] m = modelview;
        put(address, m);
        float c0 = m[5] * m[10] - m[6] * m[9], c1 = m[6] * m[8] - m[4] * m[10], c2 = m[4] * m[9] - m[5] * m[8];
        float det = m[0] * c0 + m[1] * c1 + m[2] * c2;
        float scale = det == 0f ? 1f : 1f / det;
        long n = address + 128;
        memPutFloat(n, c0 * scale);
        memPutFloat(n + 4, c1 * scale);
        memPutFloat(n + 8, c2 * scale);
        memPutFloat(n + 12, 0f);
        memPutFloat(n + 16, (m[2] * m[9] - m[1] * m[10]) * scale);
        memPutFloat(n + 20, (m[0] * m[10] - m[2] * m[8]) * scale);
        memPutFloat(n + 24, (m[1] * m[8] - m[0] * m[9]) * scale);
        memPutFloat(n + 28, 0f);
        memPutFloat(n + 32, (m[1] * m[6] - m[2] * m[5]) * scale);
        memPutFloat(n + 36, (m[2] * m[4] - m[0] * m[6]) * scale);
        memPutFloat(n + 40, (m[0] * m[5] - m[1] * m[4]) * scale);
        memPutFloat(n + 44, 0f);
    }

    public static void putMvp(long address) {
        if (!mvpValid) {
            multiply(projection, modelview, MVP);
            mvpValid = true;
        }
        put(address, MVP);
    }
}
