package net.nostalgica.celeritas.vulkan.gl;

import static org.lwjgl.system.MemoryUtil.memGetByte;
import static org.lwjgl.system.MemoryUtil.memGetDouble;
import static org.lwjgl.system.MemoryUtil.memGetFloat;
import static org.lwjgl.system.MemoryUtil.memGetInt;
import static org.lwjgl.system.MemoryUtil.memGetShort;

import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.opengl.GL13C;

/** Current vertex attributes in all their typed forms. Inside glBegin they also go into the vertex being built. */
public final class GlCurrent {
    public static final float[] secondaryColor = new float[3];
    public static float fogCoord;
    static boolean edgeFlag = true;

    private GlCurrent() {
    }

    static void color(float r, float g, float b, float a) {
        if (GlImmediate.active) {
            GlImmediate.attribute(Attr.COLOR, 4, r, g, b, a);
            if (GlLists.compileOnly) return;
        } else if (GlLists.recording && GlLists.add(() -> color(r, g, b, a))) {
            return;
        }
        if (GlState.colorR == r && GlState.colorG == g && GlState.colorB == b && GlState.colorA == a) return;
        GlState.colorR = r;
        GlState.colorG = g;
        GlState.colorB = b;
        GlState.colorA = a;
        GlState.dirty |= Dirty.CONSTANTS;
        if (GlState.colorMaterial) GlFixed.trackMaterial();
    }

    static void normal(float x, float y, float z) {
        if (GlImmediate.active) {
            GlImmediate.attribute(Attr.NORMAL, 3, x, y, z, 1f);
            if (GlLists.compileOnly) return;
        } else if (GlLists.recording && GlLists.add(() -> normal(x, y, z))) {
            return;
        }
        if (GlState.normalX == x && GlState.normalY == y && GlState.normalZ == z) return;
        GlState.normalX = x;
        GlState.normalY = y;
        GlState.normalZ = z;
        GlState.dirty |= Dirty.CONSTANTS;
    }

    static void texCoord(int unit, float s, float t, float r, float q) {
        if (unit < 0 || unit > 7) {
            GlFixed.error(GL11C.GL_INVALID_ENUM);
            return;
        }
        if (GlImmediate.active) {
            GlImmediate.attribute(Attr.TEXCOORD0 + unit, r != 0f || q != 1f ? 4 : 2, s, t, r, q);
            if (GlLists.compileOnly) return;
        } else if (GlLists.recording && GlLists.add(() -> texCoord(unit, s, t, r, q))) {
            return;
        }
        float[] all = GlState.texCoord;
        int at = unit * 4;
        if (all[at] == s && all[at + 1] == t && all[at + 2] == r && all[at + 3] == q) return;
        all[at] = s;
        all[at + 1] = t;
        all[at + 2] = r;
        all[at + 3] = q;
        // Units 2 and up live in the fixed block.
        GlState.dirty |= unit < 2 ? Dirty.CONSTANTS : Dirty.CONSTANTS | Dirty.FIXED;
    }

    static void secondaryColor(float r, float g, float b) {
        if (GlImmediate.active) {
            GlImmediate.attribute(Attr.SECONDARY_COLOR, 3, r, g, b, 1f);
            if (GlLists.compileOnly) return;
        } else if (GlLists.recording && GlLists.add(() -> secondaryColor(r, g, b))) {
            return;
        }
        if (secondaryColor[0] == r && secondaryColor[1] == g && secondaryColor[2] == b) return;
        secondaryColor[0] = r;
        secondaryColor[1] = g;
        secondaryColor[2] = b;
        GlState.dirty |= Dirty.CONSTANTS | Dirty.FIXED;
    }

    static void fogCoord(float value) {
        if (GlImmediate.active) {
            GlImmediate.attribute(Attr.FOG_COORD, 1, value, 0f, 0f, 1f);
            if (GlLists.compileOnly) return;
        } else if (GlLists.recording && GlLists.add(() -> fogCoord(value))) {
            return;
        }
        if (fogCoord == value) return;
        fogCoord = value;
        GlState.dirty |= Dirty.CONSTANTS | Dirty.FIXED;
    }

    static void attrib(int index, float x, float y, float z, float w) {
        if (index == 0 && GlImmediate.active) {
            GlImmediate.vertex(x, y, z, w);
            return;
        }
        if (index < 0 || index > 15) {
            GlFixed.error(GL11C.GL_INVALID_VALUE);
            return;
        }
        if (GlImmediate.active) {
            GlImmediate.attribute(index, 4, x, y, z, w);
            if (GlLists.compileOnly) return;
        } else if (GlLists.recording && GlLists.add(() -> attrib(index, x, y, z, w))) {
            return;
        }
        float[] all = GlState.genericAttribs;
        int at = index * 4;
        if (all[at] == x && all[at + 1] == y && all[at + 2] == z && all[at + 3] == w) return;
        all[at] = x;
        all[at + 1] = y;
        all[at + 2] = z;
        all[at + 3] = w;
        GlState.dirty |= Dirty.CONSTANTS;
    }

    // shortcut: current integer attributes are exact up to 2^24, give them an int array when a shader needs more.
    private static void attribI(int index, int x, int y, int z, int w) {
        attrib(index, x, y, z, w);
    }

    /** Sets any attribute except the position. */
    static void set(int source, float x, float y, float z, float w) {
        switch (source) {
            case Attr.COLOR -> color(x, y, z, w);
            case Attr.NORMAL -> normal(x, y, z);
            case Attr.SECONDARY_COLOR -> secondaryColor(x, y, z);
            case Attr.FOG_COORD -> fogCoord(x);
            default -> {
                if (source >= Attr.TEXCOORD0) texCoord(source - Attr.TEXCOORD0, x, y, z, w);
                else attrib(source, x, y, z, w);
            }
        }
    }

    /** Component {@code i} of an attribute. */
    static float get(int source, int i) {
        return switch (source) {
            case Attr.COLOR -> i == 0 ? GlState.colorR : i == 1 ? GlState.colorG : i == 2 ? GlState.colorB : GlState.colorA;
            case Attr.NORMAL -> i == 0 ? GlState.normalX : i == 1 ? GlState.normalY : i == 2 ? GlState.normalZ : 1f;
            case Attr.SECONDARY_COLOR -> i == 3 ? 1f : secondaryColor[i];
            case Attr.FOG_COORD -> i == 0 ? fogCoord : i == 3 ? 1f : 0f;
            default -> source >= Attr.TEXCOORD0 ? GlState.texCoord[(source - Attr.TEXCOORD0) * 4 + i] : GlState.genericAttribs[source * 4 + i];
        };
    }

    static float unorm8(byte v) {
        return (v & 0xFF) / 255f;
    }

    static float unorm16(short v) {
        return (v & 0xFFFF) / 65535f;
    }

    static float unorm32(int v) {
        return (float) ((v & 0xFFFFFFFFL) / 4294967295.0);
    }

    static float snorm8(byte v) {
        return Math.max(v / 127f, -1f);
    }

    static float snorm16(short v) {
        return Math.max(v / 32767f, -1f);
    }

    static float snorm32(int v) {
        return (float) Math.max(v / 2147483647.0, -1.0);
    }

    /** Component {@code i} of a 2_10_10_10_REV value. */
    static float packed(int type, int v, int i, boolean normalized) {
        int bits = i == 3 ? 2 : 10;
        if (type == GL12C.GL_UNSIGNED_INT_2_10_10_10_REV) {
            int value = v >>> i * 10 & (1 << bits) - 1;
            return normalized ? value / (float) ((1 << bits) - 1) : value;
        }
        int value = v << 32 - bits - i * 10 >> 32 - bits;
        return normalized ? Math.max(value / (float) ((1 << bits - 1) - 1), -1f) : value;
    }

    public static void glEdgeFlag(boolean flag) {
        edgeFlag = flag;
    }

    public static void nglEdgeFlagv(long p) {
        edgeFlag = memGetByte(p) != 0;
    }

    public static void glColor3b(byte x, byte y, byte z) {
        color(snorm8(x), snorm8(y), snorm8(z), 1f);
    }

    public static void nglColor3bv(long p) {
        color(snorm8(memGetByte(p)), snorm8(memGetByte(p + 1)), snorm8(memGetByte(p + 2)), 1f);
    }

    public static void glColor3s(short x, short y, short z) {
        color(snorm16(x), snorm16(y), snorm16(z), 1f);
    }

    public static void nglColor3sv(long p) {
        color(snorm16(memGetShort(p)), snorm16(memGetShort(p + 2)), snorm16(memGetShort(p + 4)), 1f);
    }

    public static void glColor3i(int x, int y, int z) {
        color(snorm32(x), snorm32(y), snorm32(z), 1f);
    }

    public static void nglColor3iv(long p) {
        color(snorm32(memGetInt(p)), snorm32(memGetInt(p + 4)), snorm32(memGetInt(p + 8)), 1f);
    }

    public static void glColor3f(float x, float y, float z) {
        color(x, y, z, 1f);
    }

    public static void nglColor3fv(long p) {
        color(memGetFloat(p), memGetFloat(p + 4), memGetFloat(p + 8), 1f);
    }

    public static void glColor3d(double x, double y, double z) {
        color((float) x, (float) y, (float) z, 1f);
    }

    public static void nglColor3dv(long p) {
        color((float) memGetDouble(p), (float) memGetDouble(p + 8), (float) memGetDouble(p + 16), 1f);
    }

    public static void glColor3ub(byte x, byte y, byte z) {
        color(unorm8(x), unorm8(y), unorm8(z), 1f);
    }

    public static void nglColor3ubv(long p) {
        color(unorm8(memGetByte(p)), unorm8(memGetByte(p + 1)), unorm8(memGetByte(p + 2)), 1f);
    }

    public static void glColor3us(short x, short y, short z) {
        color(unorm16(x), unorm16(y), unorm16(z), 1f);
    }

    public static void nglColor3usv(long p) {
        color(unorm16(memGetShort(p)), unorm16(memGetShort(p + 2)), unorm16(memGetShort(p + 4)), 1f);
    }

    public static void glColor3ui(int x, int y, int z) {
        color(unorm32(x), unorm32(y), unorm32(z), 1f);
    }

    public static void nglColor3uiv(long p) {
        color(unorm32(memGetInt(p)), unorm32(memGetInt(p + 4)), unorm32(memGetInt(p + 8)), 1f);
    }

    public static void glColor4b(byte x, byte y, byte z, byte w) {
        color(snorm8(x), snorm8(y), snorm8(z), snorm8(w));
    }

    public static void nglColor4bv(long p) {
        color(snorm8(memGetByte(p)), snorm8(memGetByte(p + 1)), snorm8(memGetByte(p + 2)), snorm8(memGetByte(p + 3)));
    }

    public static void glColor4s(short x, short y, short z, short w) {
        color(snorm16(x), snorm16(y), snorm16(z), snorm16(w));
    }

    public static void nglColor4sv(long p) {
        color(snorm16(memGetShort(p)), snorm16(memGetShort(p + 2)), snorm16(memGetShort(p + 4)), snorm16(memGetShort(p + 6)));
    }

    public static void glColor4i(int x, int y, int z, int w) {
        color(snorm32(x), snorm32(y), snorm32(z), snorm32(w));
    }

    public static void nglColor4iv(long p) {
        color(snorm32(memGetInt(p)), snorm32(memGetInt(p + 4)), snorm32(memGetInt(p + 8)), snorm32(memGetInt(p + 12)));
    }

    public static void glColor4f(float x, float y, float z, float w) {
        color(x, y, z, w);
    }

    public static void nglColor4fv(long p) {
        color(memGetFloat(p), memGetFloat(p + 4), memGetFloat(p + 8), memGetFloat(p + 12));
    }

    public static void glColor4d(double x, double y, double z, double w) {
        color((float) x, (float) y, (float) z, (float) w);
    }

    public static void nglColor4dv(long p) {
        color((float) memGetDouble(p), (float) memGetDouble(p + 8), (float) memGetDouble(p + 16), (float) memGetDouble(p + 24));
    }

    public static void glColor4ub(byte x, byte y, byte z, byte w) {
        color(unorm8(x), unorm8(y), unorm8(z), unorm8(w));
    }

    public static void nglColor4ubv(long p) {
        color(unorm8(memGetByte(p)), unorm8(memGetByte(p + 1)), unorm8(memGetByte(p + 2)), unorm8(memGetByte(p + 3)));
    }

    public static void glColor4us(short x, short y, short z, short w) {
        color(unorm16(x), unorm16(y), unorm16(z), unorm16(w));
    }

    public static void nglColor4usv(long p) {
        color(unorm16(memGetShort(p)), unorm16(memGetShort(p + 2)), unorm16(memGetShort(p + 4)), unorm16(memGetShort(p + 6)));
    }

    public static void glColor4ui(int x, int y, int z, int w) {
        color(unorm32(x), unorm32(y), unorm32(z), unorm32(w));
    }

    public static void nglColor4uiv(long p) {
        color(unorm32(memGetInt(p)), unorm32(memGetInt(p + 4)), unorm32(memGetInt(p + 8)), unorm32(memGetInt(p + 12)));
    }

    public static void glNormal3b(byte x, byte y, byte z) {
        normal(snorm8(x), snorm8(y), snorm8(z));
    }

    public static void nglNormal3bv(long p) {
        normal(snorm8(memGetByte(p)), snorm8(memGetByte(p + 1)), snorm8(memGetByte(p + 2)));
    }

    public static void glNormal3s(short x, short y, short z) {
        normal(snorm16(x), snorm16(y), snorm16(z));
    }

    public static void nglNormal3sv(long p) {
        normal(snorm16(memGetShort(p)), snorm16(memGetShort(p + 2)), snorm16(memGetShort(p + 4)));
    }

    public static void glNormal3i(int x, int y, int z) {
        normal(snorm32(x), snorm32(y), snorm32(z));
    }

    public static void nglNormal3iv(long p) {
        normal(snorm32(memGetInt(p)), snorm32(memGetInt(p + 4)), snorm32(memGetInt(p + 8)));
    }

    public static void glNormal3f(float x, float y, float z) {
        normal(x, y, z);
    }

    public static void nglNormal3fv(long p) {
        normal(memGetFloat(p), memGetFloat(p + 4), memGetFloat(p + 8));
    }

    public static void glNormal3d(double x, double y, double z) {
        normal((float) x, (float) y, (float) z);
    }

    public static void nglNormal3dv(long p) {
        normal((float) memGetDouble(p), (float) memGetDouble(p + 8), (float) memGetDouble(p + 16));
    }

    public static void glSecondaryColor3b(byte x, byte y, byte z) {
        secondaryColor(snorm8(x), snorm8(y), snorm8(z));
    }

    public static void nglSecondaryColor3bv(long p) {
        secondaryColor(snorm8(memGetByte(p)), snorm8(memGetByte(p + 1)), snorm8(memGetByte(p + 2)));
    }

    public static void glSecondaryColor3s(short x, short y, short z) {
        secondaryColor(snorm16(x), snorm16(y), snorm16(z));
    }

    public static void nglSecondaryColor3sv(long p) {
        secondaryColor(snorm16(memGetShort(p)), snorm16(memGetShort(p + 2)), snorm16(memGetShort(p + 4)));
    }

    public static void glSecondaryColor3i(int x, int y, int z) {
        secondaryColor(snorm32(x), snorm32(y), snorm32(z));
    }

    public static void nglSecondaryColor3iv(long p) {
        secondaryColor(snorm32(memGetInt(p)), snorm32(memGetInt(p + 4)), snorm32(memGetInt(p + 8)));
    }

    public static void glSecondaryColor3f(float x, float y, float z) {
        secondaryColor(x, y, z);
    }

    public static void nglSecondaryColor3fv(long p) {
        secondaryColor(memGetFloat(p), memGetFloat(p + 4), memGetFloat(p + 8));
    }

    public static void glSecondaryColor3d(double x, double y, double z) {
        secondaryColor((float) x, (float) y, (float) z);
    }

    public static void nglSecondaryColor3dv(long p) {
        secondaryColor((float) memGetDouble(p), (float) memGetDouble(p + 8), (float) memGetDouble(p + 16));
    }

    public static void glSecondaryColor3ub(byte x, byte y, byte z) {
        secondaryColor(unorm8(x), unorm8(y), unorm8(z));
    }

    public static void nglSecondaryColor3ubv(long p) {
        secondaryColor(unorm8(memGetByte(p)), unorm8(memGetByte(p + 1)), unorm8(memGetByte(p + 2)));
    }

    public static void glSecondaryColor3us(short x, short y, short z) {
        secondaryColor(unorm16(x), unorm16(y), unorm16(z));
    }

    public static void nglSecondaryColor3usv(long p) {
        secondaryColor(unorm16(memGetShort(p)), unorm16(memGetShort(p + 2)), unorm16(memGetShort(p + 4)));
    }

    public static void glSecondaryColor3ui(int x, int y, int z) {
        secondaryColor(unorm32(x), unorm32(y), unorm32(z));
    }

    public static void nglSecondaryColor3uiv(long p) {
        secondaryColor(unorm32(memGetInt(p)), unorm32(memGetInt(p + 4)), unorm32(memGetInt(p + 8)));
    }

    public static void glFogCoordf(float x) {
        fogCoord(x);
    }

    public static void glFogCoordd(double x) {
        fogCoord((float) x);
    }

    public static void nglFogCoordfv(long p) {
        fogCoord(memGetFloat(p));
    }

    public static void nglFogCoorddv(long p) {
        fogCoord((float) memGetDouble(p));
    }

    public static void glTexCoord1s(short x) {
        texCoord(0, x, 0f, 0f, 1f);
    }

    public static void nglTexCoord1sv(long p) {
        texCoord(0, memGetShort(p), 0f, 0f, 1f);
    }

    public static void glTexCoord1i(int x) {
        texCoord(0, x, 0f, 0f, 1f);
    }

    public static void nglTexCoord1iv(long p) {
        texCoord(0, memGetInt(p), 0f, 0f, 1f);
    }

    public static void glTexCoord1f(float x) {
        texCoord(0, x, 0f, 0f, 1f);
    }

    public static void nglTexCoord1fv(long p) {
        texCoord(0, memGetFloat(p), 0f, 0f, 1f);
    }

    public static void glTexCoord1d(double x) {
        texCoord(0, (float) x, 0f, 0f, 1f);
    }

    public static void nglTexCoord1dv(long p) {
        texCoord(0, (float) memGetDouble(p), 0f, 0f, 1f);
    }

    public static void glTexCoord2s(short x, short y) {
        texCoord(0, x, y, 0f, 1f);
    }

    public static void nglTexCoord2sv(long p) {
        texCoord(0, memGetShort(p), memGetShort(p + 2), 0f, 1f);
    }

    public static void glTexCoord2i(int x, int y) {
        texCoord(0, x, y, 0f, 1f);
    }

    public static void nglTexCoord2iv(long p) {
        texCoord(0, memGetInt(p), memGetInt(p + 4), 0f, 1f);
    }

    public static void glTexCoord2f(float x, float y) {
        texCoord(0, x, y, 0f, 1f);
    }

    public static void nglTexCoord2fv(long p) {
        texCoord(0, memGetFloat(p), memGetFloat(p + 4), 0f, 1f);
    }

    public static void glTexCoord2d(double x, double y) {
        texCoord(0, (float) x, (float) y, 0f, 1f);
    }

    public static void nglTexCoord2dv(long p) {
        texCoord(0, (float) memGetDouble(p), (float) memGetDouble(p + 8), 0f, 1f);
    }

    public static void glTexCoord3s(short x, short y, short z) {
        texCoord(0, x, y, z, 1f);
    }

    public static void nglTexCoord3sv(long p) {
        texCoord(0, memGetShort(p), memGetShort(p + 2), memGetShort(p + 4), 1f);
    }

    public static void glTexCoord3i(int x, int y, int z) {
        texCoord(0, x, y, z, 1f);
    }

    public static void nglTexCoord3iv(long p) {
        texCoord(0, memGetInt(p), memGetInt(p + 4), memGetInt(p + 8), 1f);
    }

    public static void glTexCoord3f(float x, float y, float z) {
        texCoord(0, x, y, z, 1f);
    }

    public static void nglTexCoord3fv(long p) {
        texCoord(0, memGetFloat(p), memGetFloat(p + 4), memGetFloat(p + 8), 1f);
    }

    public static void glTexCoord3d(double x, double y, double z) {
        texCoord(0, (float) x, (float) y, (float) z, 1f);
    }

    public static void nglTexCoord3dv(long p) {
        texCoord(0, (float) memGetDouble(p), (float) memGetDouble(p + 8), (float) memGetDouble(p + 16), 1f);
    }

    public static void glTexCoord4s(short x, short y, short z, short w) {
        texCoord(0, x, y, z, w);
    }

    public static void nglTexCoord4sv(long p) {
        texCoord(0, memGetShort(p), memGetShort(p + 2), memGetShort(p + 4), memGetShort(p + 6));
    }

    public static void glTexCoord4i(int x, int y, int z, int w) {
        texCoord(0, x, y, z, w);
    }

    public static void nglTexCoord4iv(long p) {
        texCoord(0, memGetInt(p), memGetInt(p + 4), memGetInt(p + 8), memGetInt(p + 12));
    }

    public static void glTexCoord4f(float x, float y, float z, float w) {
        texCoord(0, x, y, z, w);
    }

    public static void nglTexCoord4fv(long p) {
        texCoord(0, memGetFloat(p), memGetFloat(p + 4), memGetFloat(p + 8), memGetFloat(p + 12));
    }

    public static void glTexCoord4d(double x, double y, double z, double w) {
        texCoord(0, (float) x, (float) y, (float) z, (float) w);
    }

    public static void nglTexCoord4dv(long p) {
        texCoord(0, (float) memGetDouble(p), (float) memGetDouble(p + 8), (float) memGetDouble(p + 16), (float) memGetDouble(p + 24));
    }

    public static void glMultiTexCoord1s(int target, short x) {
        texCoord(target - GL13C.GL_TEXTURE0, x, 0f, 0f, 1f);
    }

    public static void nglMultiTexCoord1sv(int target, long p) {
        texCoord(target - GL13C.GL_TEXTURE0, memGetShort(p), 0f, 0f, 1f);
    }

    public static void glMultiTexCoord1i(int target, int x) {
        texCoord(target - GL13C.GL_TEXTURE0, x, 0f, 0f, 1f);
    }

    public static void nglMultiTexCoord1iv(int target, long p) {
        texCoord(target - GL13C.GL_TEXTURE0, memGetInt(p), 0f, 0f, 1f);
    }

    public static void glMultiTexCoord1f(int target, float x) {
        texCoord(target - GL13C.GL_TEXTURE0, x, 0f, 0f, 1f);
    }

    public static void nglMultiTexCoord1fv(int target, long p) {
        texCoord(target - GL13C.GL_TEXTURE0, memGetFloat(p), 0f, 0f, 1f);
    }

    public static void glMultiTexCoord1d(int target, double x) {
        texCoord(target - GL13C.GL_TEXTURE0, (float) x, 0f, 0f, 1f);
    }

    public static void nglMultiTexCoord1dv(int target, long p) {
        texCoord(target - GL13C.GL_TEXTURE0, (float) memGetDouble(p), 0f, 0f, 1f);
    }

    public static void glMultiTexCoord2s(int target, short x, short y) {
        texCoord(target - GL13C.GL_TEXTURE0, x, y, 0f, 1f);
    }

    public static void nglMultiTexCoord2sv(int target, long p) {
        texCoord(target - GL13C.GL_TEXTURE0, memGetShort(p), memGetShort(p + 2), 0f, 1f);
    }

    public static void glMultiTexCoord2i(int target, int x, int y) {
        texCoord(target - GL13C.GL_TEXTURE0, x, y, 0f, 1f);
    }

    public static void nglMultiTexCoord2iv(int target, long p) {
        texCoord(target - GL13C.GL_TEXTURE0, memGetInt(p), memGetInt(p + 4), 0f, 1f);
    }

    public static void glMultiTexCoord2f(int target, float x, float y) {
        texCoord(target - GL13C.GL_TEXTURE0, x, y, 0f, 1f);
    }

    public static void nglMultiTexCoord2fv(int target, long p) {
        texCoord(target - GL13C.GL_TEXTURE0, memGetFloat(p), memGetFloat(p + 4), 0f, 1f);
    }

    public static void glMultiTexCoord2d(int target, double x, double y) {
        texCoord(target - GL13C.GL_TEXTURE0, (float) x, (float) y, 0f, 1f);
    }

    public static void nglMultiTexCoord2dv(int target, long p) {
        texCoord(target - GL13C.GL_TEXTURE0, (float) memGetDouble(p), (float) memGetDouble(p + 8), 0f, 1f);
    }

    public static void glMultiTexCoord3s(int target, short x, short y, short z) {
        texCoord(target - GL13C.GL_TEXTURE0, x, y, z, 1f);
    }

    public static void nglMultiTexCoord3sv(int target, long p) {
        texCoord(target - GL13C.GL_TEXTURE0, memGetShort(p), memGetShort(p + 2), memGetShort(p + 4), 1f);
    }

    public static void glMultiTexCoord3i(int target, int x, int y, int z) {
        texCoord(target - GL13C.GL_TEXTURE0, x, y, z, 1f);
    }

    public static void nglMultiTexCoord3iv(int target, long p) {
        texCoord(target - GL13C.GL_TEXTURE0, memGetInt(p), memGetInt(p + 4), memGetInt(p + 8), 1f);
    }

    public static void glMultiTexCoord3f(int target, float x, float y, float z) {
        texCoord(target - GL13C.GL_TEXTURE0, x, y, z, 1f);
    }

    public static void nglMultiTexCoord3fv(int target, long p) {
        texCoord(target - GL13C.GL_TEXTURE0, memGetFloat(p), memGetFloat(p + 4), memGetFloat(p + 8), 1f);
    }

    public static void glMultiTexCoord3d(int target, double x, double y, double z) {
        texCoord(target - GL13C.GL_TEXTURE0, (float) x, (float) y, (float) z, 1f);
    }

    public static void nglMultiTexCoord3dv(int target, long p) {
        texCoord(target - GL13C.GL_TEXTURE0, (float) memGetDouble(p), (float) memGetDouble(p + 8), (float) memGetDouble(p + 16), 1f);
    }

    public static void glMultiTexCoord4s(int target, short x, short y, short z, short w) {
        texCoord(target - GL13C.GL_TEXTURE0, x, y, z, w);
    }

    public static void nglMultiTexCoord4sv(int target, long p) {
        texCoord(target - GL13C.GL_TEXTURE0, memGetShort(p), memGetShort(p + 2), memGetShort(p + 4), memGetShort(p + 6));
    }

    public static void glMultiTexCoord4i(int target, int x, int y, int z, int w) {
        texCoord(target - GL13C.GL_TEXTURE0, x, y, z, w);
    }

    public static void nglMultiTexCoord4iv(int target, long p) {
        texCoord(target - GL13C.GL_TEXTURE0, memGetInt(p), memGetInt(p + 4), memGetInt(p + 8), memGetInt(p + 12));
    }

    public static void glMultiTexCoord4f(int target, float x, float y, float z, float w) {
        texCoord(target - GL13C.GL_TEXTURE0, x, y, z, w);
    }

    public static void nglMultiTexCoord4fv(int target, long p) {
        texCoord(target - GL13C.GL_TEXTURE0, memGetFloat(p), memGetFloat(p + 4), memGetFloat(p + 8), memGetFloat(p + 12));
    }

    public static void glMultiTexCoord4d(int target, double x, double y, double z, double w) {
        texCoord(target - GL13C.GL_TEXTURE0, (float) x, (float) y, (float) z, (float) w);
    }

    public static void nglMultiTexCoord4dv(int target, long p) {
        texCoord(target - GL13C.GL_TEXTURE0, (float) memGetDouble(p), (float) memGetDouble(p + 8), (float) memGetDouble(p + 16), (float) memGetDouble(p + 24));
    }

    public static void glVertexAttrib1s(int index, short x) {
        attrib(index, x, 0f, 0f, 1f);
    }

    public static void nglVertexAttrib1sv(int index, long p) {
        attrib(index, memGetShort(p), 0f, 0f, 1f);
    }

    public static void glVertexAttrib1f(int index, float x) {
        attrib(index, x, 0f, 0f, 1f);
    }

    public static void nglVertexAttrib1fv(int index, long p) {
        attrib(index, memGetFloat(p), 0f, 0f, 1f);
    }

    public static void glVertexAttrib1d(int index, double x) {
        attrib(index, (float) x, 0f, 0f, 1f);
    }

    public static void nglVertexAttrib1dv(int index, long p) {
        attrib(index, (float) memGetDouble(p), 0f, 0f, 1f);
    }

    public static void glVertexAttrib2s(int index, short x, short y) {
        attrib(index, x, y, 0f, 1f);
    }

    public static void nglVertexAttrib2sv(int index, long p) {
        attrib(index, memGetShort(p), memGetShort(p + 2), 0f, 1f);
    }

    public static void glVertexAttrib2f(int index, float x, float y) {
        attrib(index, x, y, 0f, 1f);
    }

    public static void nglVertexAttrib2fv(int index, long p) {
        attrib(index, memGetFloat(p), memGetFloat(p + 4), 0f, 1f);
    }

    public static void glVertexAttrib2d(int index, double x, double y) {
        attrib(index, (float) x, (float) y, 0f, 1f);
    }

    public static void nglVertexAttrib2dv(int index, long p) {
        attrib(index, (float) memGetDouble(p), (float) memGetDouble(p + 8), 0f, 1f);
    }

    public static void glVertexAttrib3s(int index, short x, short y, short z) {
        attrib(index, x, y, z, 1f);
    }

    public static void nglVertexAttrib3sv(int index, long p) {
        attrib(index, memGetShort(p), memGetShort(p + 2), memGetShort(p + 4), 1f);
    }

    public static void glVertexAttrib3f(int index, float x, float y, float z) {
        attrib(index, x, y, z, 1f);
    }

    public static void nglVertexAttrib3fv(int index, long p) {
        attrib(index, memGetFloat(p), memGetFloat(p + 4), memGetFloat(p + 8), 1f);
    }

    public static void glVertexAttrib3d(int index, double x, double y, double z) {
        attrib(index, (float) x, (float) y, (float) z, 1f);
    }

    public static void nglVertexAttrib3dv(int index, long p) {
        attrib(index, (float) memGetDouble(p), (float) memGetDouble(p + 8), (float) memGetDouble(p + 16), 1f);
    }

    public static void glVertexAttrib4s(int index, short x, short y, short z, short w) {
        attrib(index, x, y, z, w);
    }

    public static void nglVertexAttrib4sv(int index, long p) {
        attrib(index, memGetShort(p), memGetShort(p + 2), memGetShort(p + 4), memGetShort(p + 6));
    }

    public static void glVertexAttrib4f(int index, float x, float y, float z, float w) {
        attrib(index, x, y, z, w);
    }

    public static void nglVertexAttrib4fv(int index, long p) {
        attrib(index, memGetFloat(p), memGetFloat(p + 4), memGetFloat(p + 8), memGetFloat(p + 12));
    }

    public static void glVertexAttrib4d(int index, double x, double y, double z, double w) {
        attrib(index, (float) x, (float) y, (float) z, (float) w);
    }

    public static void nglVertexAttrib4dv(int index, long p) {
        attrib(index, (float) memGetDouble(p), (float) memGetDouble(p + 8), (float) memGetDouble(p + 16), (float) memGetDouble(p + 24));
    }

    public static void nglVertexAttrib4bv(int index, long p) {
        attrib(index, memGetByte(p), memGetByte(p + 1), memGetByte(p + 2), memGetByte(p + 3));
    }

    public static void nglVertexAttrib4iv(int index, long p) {
        attrib(index, memGetInt(p), memGetInt(p + 4), memGetInt(p + 8), memGetInt(p + 12));
    }

    public static void nglVertexAttrib4ubv(int index, long p) {
        attrib(index, memGetByte(p) & 0xFF, memGetByte(p + 1) & 0xFF, memGetByte(p + 2) & 0xFF, memGetByte(p + 3) & 0xFF);
    }

    public static void nglVertexAttrib4usv(int index, long p) {
        attrib(index, memGetShort(p) & 0xFFFF, memGetShort(p + 2) & 0xFFFF, memGetShort(p + 4) & 0xFFFF, memGetShort(p + 6) & 0xFFFF);
    }

    public static void nglVertexAttrib4uiv(int index, long p) {
        attrib(index, (float) (memGetInt(p) & 0xFFFFFFFFL), (float) (memGetInt(p + 4) & 0xFFFFFFFFL), (float) (memGetInt(p + 8) & 0xFFFFFFFFL), (float) (memGetInt(p + 12) & 0xFFFFFFFFL));
    }

    public static void nglVertexAttrib4Nbv(int index, long p) {
        attrib(index, snorm8(memGetByte(p)), snorm8(memGetByte(p + 1)), snorm8(memGetByte(p + 2)), snorm8(memGetByte(p + 3)));
    }

    public static void nglVertexAttrib4Nsv(int index, long p) {
        attrib(index, snorm16(memGetShort(p)), snorm16(memGetShort(p + 2)), snorm16(memGetShort(p + 4)), snorm16(memGetShort(p + 6)));
    }

    public static void nglVertexAttrib4Niv(int index, long p) {
        attrib(index, snorm32(memGetInt(p)), snorm32(memGetInt(p + 4)), snorm32(memGetInt(p + 8)), snorm32(memGetInt(p + 12)));
    }

    public static void glVertexAttrib4Nub(int index, byte x, byte y, byte z, byte w) {
        attrib(index, unorm8(x), unorm8(y), unorm8(z), unorm8(w));
    }

    public static void nglVertexAttrib4Nubv(int index, long p) {
        attrib(index, unorm8(memGetByte(p)), unorm8(memGetByte(p + 1)), unorm8(memGetByte(p + 2)), unorm8(memGetByte(p + 3)));
    }

    public static void nglVertexAttrib4Nusv(int index, long p) {
        attrib(index, unorm16(memGetShort(p)), unorm16(memGetShort(p + 2)), unorm16(memGetShort(p + 4)), unorm16(memGetShort(p + 6)));
    }

    public static void nglVertexAttrib4Nuiv(int index, long p) {
        attrib(index, unorm32(memGetInt(p)), unorm32(memGetInt(p + 4)), unorm32(memGetInt(p + 8)), unorm32(memGetInt(p + 12)));
    }

    public static void glVertexAttribI1i(int index, int x) {
        attribI(index, x, 0, 0, 1);
    }

    public static void nglVertexAttribI1iv(int index, long p) {
        attribI(index, memGetInt(p), 0, 0, 1);
    }

    public static void glVertexAttribI1ui(int index, int x) {
        attribI(index, x, 0, 0, 1);
    }

    public static void nglVertexAttribI1uiv(int index, long p) {
        attribI(index, memGetInt(p), 0, 0, 1);
    }

    public static void glVertexAttribI2i(int index, int x, int y) {
        attribI(index, x, y, 0, 1);
    }

    public static void nglVertexAttribI2iv(int index, long p) {
        attribI(index, memGetInt(p), memGetInt(p + 4), 0, 1);
    }

    public static void glVertexAttribI2ui(int index, int x, int y) {
        attribI(index, x, y, 0, 1);
    }

    public static void nglVertexAttribI2uiv(int index, long p) {
        attribI(index, memGetInt(p), memGetInt(p + 4), 0, 1);
    }

    public static void glVertexAttribI3i(int index, int x, int y, int z) {
        attribI(index, x, y, z, 1);
    }

    public static void nglVertexAttribI3iv(int index, long p) {
        attribI(index, memGetInt(p), memGetInt(p + 4), memGetInt(p + 8), 1);
    }

    public static void glVertexAttribI3ui(int index, int x, int y, int z) {
        attribI(index, x, y, z, 1);
    }

    public static void nglVertexAttribI3uiv(int index, long p) {
        attribI(index, memGetInt(p), memGetInt(p + 4), memGetInt(p + 8), 1);
    }

    public static void glVertexAttribI4i(int index, int x, int y, int z, int w) {
        attribI(index, x, y, z, w);
    }

    public static void nglVertexAttribI4iv(int index, long p) {
        attribI(index, memGetInt(p), memGetInt(p + 4), memGetInt(p + 8), memGetInt(p + 12));
    }

    public static void glVertexAttribI4ui(int index, int x, int y, int z, int w) {
        attribI(index, x, y, z, w);
    }

    public static void nglVertexAttribI4uiv(int index, long p) {
        attribI(index, memGetInt(p), memGetInt(p + 4), memGetInt(p + 8), memGetInt(p + 12));
    }

    public static void nglVertexAttribI4bv(int index, long p) {
        attribI(index, memGetByte(p), memGetByte(p + 1), memGetByte(p + 2), memGetByte(p + 3));
    }

    public static void nglVertexAttribI4sv(int index, long p) {
        attribI(index, memGetShort(p), memGetShort(p + 2), memGetShort(p + 4), memGetShort(p + 6));
    }

    public static void nglVertexAttribI4ubv(int index, long p) {
        attribI(index, memGetByte(p) & 0xFF, memGetByte(p + 1) & 0xFF, memGetByte(p + 2) & 0xFF, memGetByte(p + 3) & 0xFF);
    }

    public static void nglVertexAttribI4usv(int index, long p) {
        attribI(index, memGetShort(p) & 0xFFFF, memGetShort(p + 2) & 0xFFFF, memGetShort(p + 4) & 0xFFFF, memGetShort(p + 6) & 0xFFFF);
    }

    public static void glVertexAttribL1d(int index, double x) {
        attrib(index, (float) x, 0f, 0f, 1f);
    }

    public static void nglVertexAttribL1dv(int index, long p) {
        attrib(index, (float) memGetDouble(p), 0f, 0f, 1f);
    }

    public static void glVertexAttribL2d(int index, double x, double y) {
        attrib(index, (float) x, (float) y, 0f, 1f);
    }

    public static void nglVertexAttribL2dv(int index, long p) {
        attrib(index, (float) memGetDouble(p), (float) memGetDouble(p + 8), 0f, 1f);
    }

    public static void glVertexAttribL3d(int index, double x, double y, double z) {
        attrib(index, (float) x, (float) y, (float) z, 1f);
    }

    public static void nglVertexAttribL3dv(int index, long p) {
        attrib(index, (float) memGetDouble(p), (float) memGetDouble(p + 8), (float) memGetDouble(p + 16), 1f);
    }

    public static void glVertexAttribL4d(int index, double x, double y, double z, double w) {
        attrib(index, (float) x, (float) y, (float) z, (float) w);
    }

    public static void nglVertexAttribL4dv(int index, long p) {
        attrib(index, (float) memGetDouble(p), (float) memGetDouble(p + 8), (float) memGetDouble(p + 16), (float) memGetDouble(p + 24));
    }

    public static void glColorP3ui(int type, int v) {
        color(packed(type, v, 0, true), packed(type, v, 1, true), packed(type, v, 2, true), 1f);
    }

    public static void nglColorP3uiv(int type, long p) {
        glColorP3ui(type, memGetInt(p));
    }

    public static void glColorP4ui(int type, int v) {
        color(packed(type, v, 0, true), packed(type, v, 1, true), packed(type, v, 2, true), packed(type, v, 3, true));
    }

    public static void nglColorP4uiv(int type, long p) {
        glColorP4ui(type, memGetInt(p));
    }

    public static void glSecondaryColorP3ui(int type, int v) {
        secondaryColor(packed(type, v, 0, true), packed(type, v, 1, true), packed(type, v, 2, true));
    }

    public static void nglSecondaryColorP3uiv(int type, long p) {
        glSecondaryColorP3ui(type, memGetInt(p));
    }

    public static void glNormalP3ui(int type, int v) {
        normal(packed(type, v, 0, true), packed(type, v, 1, true), packed(type, v, 2, true));
    }

    public static void nglNormalP3uiv(int type, long p) {
        glNormalP3ui(type, memGetInt(p));
    }

    public static void glTexCoordP1ui(int type, int v) {
        texCoord(0, packed(type, v, 0, false), 0f, 0f, 1f);
    }

    public static void nglTexCoordP1uiv(int type, long p) {
        glTexCoordP1ui(type, memGetInt(p));
    }

    public static void glTexCoordP2ui(int type, int v) {
        texCoord(0, packed(type, v, 0, false), packed(type, v, 1, false), 0f, 1f);
    }

    public static void nglTexCoordP2uiv(int type, long p) {
        glTexCoordP2ui(type, memGetInt(p));
    }

    public static void glTexCoordP3ui(int type, int v) {
        texCoord(0, packed(type, v, 0, false), packed(type, v, 1, false), packed(type, v, 2, false), 1f);
    }

    public static void nglTexCoordP3uiv(int type, long p) {
        glTexCoordP3ui(type, memGetInt(p));
    }

    public static void glTexCoordP4ui(int type, int v) {
        texCoord(0, packed(type, v, 0, false), packed(type, v, 1, false), packed(type, v, 2, false), packed(type, v, 3, false));
    }

    public static void nglTexCoordP4uiv(int type, long p) {
        glTexCoordP4ui(type, memGetInt(p));
    }

    public static void glMultiTexCoordP1ui(int target, int type, int v) {
        texCoord(target - GL13C.GL_TEXTURE0, packed(type, v, 0, false), 0f, 0f, 1f);
    }

    public static void nglMultiTexCoordP1uiv(int target, int type, long p) {
        glMultiTexCoordP1ui(target, type, memGetInt(p));
    }

    public static void glMultiTexCoordP2ui(int target, int type, int v) {
        texCoord(target - GL13C.GL_TEXTURE0, packed(type, v, 0, false), packed(type, v, 1, false), 0f, 1f);
    }

    public static void nglMultiTexCoordP2uiv(int target, int type, long p) {
        glMultiTexCoordP2ui(target, type, memGetInt(p));
    }

    public static void glMultiTexCoordP3ui(int target, int type, int v) {
        texCoord(target - GL13C.GL_TEXTURE0, packed(type, v, 0, false), packed(type, v, 1, false), packed(type, v, 2, false), 1f);
    }

    public static void nglMultiTexCoordP3uiv(int target, int type, long p) {
        glMultiTexCoordP3ui(target, type, memGetInt(p));
    }

    public static void glMultiTexCoordP4ui(int target, int type, int v) {
        texCoord(target - GL13C.GL_TEXTURE0, packed(type, v, 0, false), packed(type, v, 1, false), packed(type, v, 2, false), packed(type, v, 3, false));
    }

    public static void nglMultiTexCoordP4uiv(int target, int type, long p) {
        glMultiTexCoordP4ui(target, type, memGetInt(p));
    }

    public static void glVertexAttribP1ui(int index, int type, boolean normalized, int v) {
        attrib(index, packed(type, v, 0, normalized), 0f, 0f, 1f);
    }

    public static void nglVertexAttribP1uiv(int index, int type, boolean normalized, long p) {
        glVertexAttribP1ui(index, type, normalized, memGetInt(p));
    }

    public static void glVertexAttribP2ui(int index, int type, boolean normalized, int v) {
        attrib(index, packed(type, v, 0, normalized), packed(type, v, 1, normalized), 0f, 1f);
    }

    public static void nglVertexAttribP2uiv(int index, int type, boolean normalized, long p) {
        glVertexAttribP2ui(index, type, normalized, memGetInt(p));
    }

    public static void glVertexAttribP3ui(int index, int type, boolean normalized, int v) {
        attrib(index, packed(type, v, 0, normalized), packed(type, v, 1, normalized), packed(type, v, 2, normalized), 1f);
    }

    public static void nglVertexAttribP3uiv(int index, int type, boolean normalized, long p) {
        glVertexAttribP3ui(index, type, normalized, memGetInt(p));
    }

    public static void glVertexAttribP4ui(int index, int type, boolean normalized, int v) {
        attrib(index, packed(type, v, 0, normalized), packed(type, v, 1, normalized), packed(type, v, 2, normalized), packed(type, v, 3, normalized));
    }

    public static void nglVertexAttribP4uiv(int index, int type, boolean normalized, long p) {
        glVertexAttribP4ui(index, type, normalized, memGetInt(p));
    }
}
