package net.nostalgica.reveritas.vulkan.shader;

import net.nostalgica.reveritas.vulkan.gl.Attr;
import net.nostalgica.reveritas.vulkan.gl.GlState;
import net.nostalgica.reveritas.vulkan.gl.GlTexture;
import net.nostalgica.reveritas.vulkan.gl.Matrices;

/** Everything in the GL state that changes the text of a fixed-function shader, packed into five longs. */
final class FixedKey {
    static final int MODULATE = 0, REPLACE = 1, DECAL = 2, BLEND = 3, ADD = 4, COMBINE = 5;

    long global;
    final long[] units = new long[GlState.FIXED_UNITS];
    private int shift;

    /** The key as text, which {@link #parse} reads back. */
    String text() {
        StringBuilder out = new StringBuilder(Long.toHexString(global));
        for (long unit : units) out.append(':').append(Long.toHexString(unit));
        return out.toString();
    }

    static FixedKey parse(String text) {
        String[] parts = text.split(":");
        FixedKey key = new FixedKey();
        key.global = Long.parseUnsignedLong(parts[0], 16);
        for (int i = 0; i < key.units.length; i++) key.units[i] = Long.parseUnsignedLong(parts[i + 1], 16);
        return key;
    }

    void build(int arrays, boolean wideLines, boolean points, boolean instanced) {
        boolean lighting = GlState.lighting;
        boolean fog = GlState.fog;
        boolean needsNormal = lighting;
        for (int unit = 0; unit < GlState.FIXED_UNITS; unit++) {
            long key = GlState.textureEnabled[unit] == 0 ? 0 : unit(arrays, unit);
            units[unit] = key;
            if (key != 0 && GlState.texGenEnabled[unit] != 0) needsNormal = true;
        }
        long key = 0;
        shift = 0;
        boolean colorArray = FixedFunction.hasArray(arrays, Attr.COLOR);
        key |= bits(colorArray ? 1 : 0, 1);
        key |= bits(needsNormal && FixedFunction.hasArray(arrays, Attr.NORMAL) ? 1 : 0, 1);
        key |= bits(lighting ? 1 : 0, 1);
        int enabled = lighting ? GlState.lightEnabled & 0xFF : 0;
        int positional = 0, spot = 0;
        boolean specular = false;
        for (int rest = enabled; rest != 0; rest &= rest - 1) {
            int i = Integer.numberOfTrailingZeros(rest);
            float[] light = GlState.lights[i];
            if (light[3] != 0f) positional |= 1 << i;
            if (light[23] != 180f) spot |= 1 << i;
            specular |= light[12] != 0f || light[13] != 0f || light[14] != 0f;
        }
        float[] material = GlState.material;
        boolean colorMaterial = lighting && GlState.colorMaterial && GlState.colorMaterialFace != 0x0405;
        int materialMode = !colorMaterial ? 0 : switch (GlState.colorMaterialMode) {
            case 0x1600 -> 1;
            case 0x1200 -> 2;
            case 0x1201 -> 3;
            case 0x1202 -> 4;
            default -> 5;
        };
        specular &= materialMode == 4 || material[8] != 0f || material[9] != 0f || material[10] != 0f;
        key |= bits(enabled, 8) | bits(positional, 8) | bits(spot, 8) | bits(specular ? 1 : 0, 1) | bits(materialMode, 3);
        key |= bits(needsNormal && (GlState.normalize || GlState.rescaleNormal) ? 1 : 0, 1);
        key |= bits(GlState.flatShade && (colorArray || lighting) ? 1 : 0, 1);
        key |= bits(lighting && GlState.lightModelTwoSide ? 1 : 0, 1);
        key |= bits(specular && GlState.lightModelLocalViewer ? 1 : 0, 1);
        key |= bits(!fog ? 0 : GlState.fogMode == 0x2601 ? 1 : GlState.fogMode == 0x0801 ? 3 : 2, 2);
        key |= bits(!fog ? 0 : GlState.fogDistanceMode == 0x855B ? 1 : GlState.fogDistanceMode == 0x2502 ? 2 : 0, 2);
        key |= bits(GlState.clipPlaneEnabled & 63, 6);
        key |= bits(points ? 1 : 0, 1) | bits(points && GlState.pointSmooth ? 1 : 0, 1) | bits(wideLines ? 1 : 0, 1) | bits(instanced ? 1 : 0, 1);
        global = key;
    }

    private long bits(int value, int width) {
        long out = (long) value << shift;
        shift += width;
        return out;
    }

    private long unit(int arrays, int unit) {
        int enabled = GlState.textureEnabled[unit];
        int slot = (enabled & 1 << GlState.T_CUBE) != 0 ? GlState.T_CUBE : (enabled & 1 << GlState.T_3D) != 0 ? GlState.T_3D
                : (enabled & 1 << GlState.T_RECT) != 0 ? GlState.T_RECT : (enabled & 1 << GlState.T_2D) != 0 ? GlState.T_2D : GlState.T_1D;
        // An incomplete texture turns texturing off for its unit.
        GlTexture texture = GlState.textures[unit * GlState.TARGETS + slot];
        if (texture == null || texture.width == 0) return 0;
        int[] env = GlState.texEnv[unit];
        int mode = switch (env[0]) {
            case 0x1E01 -> REPLACE;
            case 0x2101 -> DECAL;
            case 0x0BE2 -> BLEND;
            case 0x0104 -> ADD;
            case 0x8570 -> COMBINE;
            default -> MODULATE;
        };
        int format = mode == COMBINE ? 0 : FixedFunction.textureClass(texture.internalFormat);
        // Without alpha the texture reads as 1, which only GL_REPLACE must not use.
        if (format == 1 && mode != REPLACE) format = 0;
        boolean array = FixedFunction.hasArray(arrays, Attr.TEXCOORD0 + unit);
        int generated = GlState.texGenEnabled[unit];
        int matrix = FixedFunction.matrixClass(Matrices.texture[unit]);
        // shortcut: q of four-component coordinate arrays is ignored, pass array sizes in when a mod uses one.
        if ((generated & 8) != 0) matrix = FixedFunction.PROJECTIVE;
        shift = 0;
        long key = bits(slot + 1, 3) | bits(mode, 3) | bits(format, 2) | bits(array ? 1 : 0, 1) | bits(matrix, 2);
        for (int i = 0; i < 4; i++) {
            key |= bits((generated >> i & 1) == 0 ? 0 : switch (GlState.texGenMode[unit][i]) {
                case 0x2401 -> 1;
                case 0x2402 -> 3;
                case 0x8512 -> 4;
                case 0x8511 -> 5;
                default -> 2;
            }, 3);
        }
        if (mode != COMBINE) return key;
        key |= bits(combine(env[1]), 3) | bits(combine(env[2]), 3);
        for (int i = 0; i < 6; i++) {
            int argument = i < 3 ? argumentCount(combine(env[1])) : argumentCount(combine(env[2]));
            int source = env[3 + i];
            key |= bits(i % 3 >= argument ? 0 : source == 0x1702 ? 0 : source == 0x8576 ? 1 : source == 0x8577 ? 2 : source == 0x8578 ? 3
                    : source >= 0x84C0 && source < 0x84C4 ? 4 + source - 0x84C0 : 0, 3);
            int operand = env[9 + i];
            // 0 color, 1 one minus color, 2 alpha, 3 one minus alpha.
            key |= bits(i % 3 >= argument ? 0 : operand == 0x0300 ? 0 : operand == 0x0301 ? 1 : operand == 0x0303 ? 3 : 2, 2);
        }
        return key | bits(env[15] >> 1, 2) | bits(env[16] >> 1, 2);
    }

    /** 0 replace, 1 modulate, 2 add, 3 add signed, 4 interpolate, 5 subtract, 6 dot3 rgb, 7 dot3 rgba. */
    private static int combine(int mode) {
        return switch (mode) {
            case 0x1E01 -> 0;
            case 0x0104 -> 2;
            case 0x8574 -> 3;
            case 0x8575 -> 4;
            case 0x84E7 -> 5;
            case 0x86AE -> 6;
            case 0x86AF -> 7;
            default -> 1;
        };
    }

    static int argumentCount(int combine) {
        return combine == 0 ? 1 : combine == 4 ? 3 : 2;
    }

    int hash() {
        long mixed = global * 0x9E3779B97F4A7C15L;
        for (long unit : units) mixed = (mixed ^ unit) * 0x9E3779B97F4A7C15L ^ mixed >>> 29;
        return (int) (mixed >>> 40);
    }
}
