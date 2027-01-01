package net.nostalgica.reveritas.vulkan.gl;

import java.util.Arrays;

final class Settings {
    private static final int AMBIENT_AND_DIFFUSE = 0x1602, BACK = 0x0405;

    private static final float[][] lights = new float[8][24];
    private static final float[] material = new float[17], ambient = new float[4];
    private static int touchedLights, lightBits, materialBits, textureBits;
    private static int pipeline, blendRgb, blendAlpha, alphaFunc, program, colorFace, colorMode;
    private static boolean colorMaterial;
    private static GlTexture texture;
    private static int minFilter, magFilter;

    private Settings() {
    }

    static void changed() {
        GlState.dirty |= Dirty.SETTINGS;
    }

    static void lightChanged(int index, int bits) {
        touchedLights |= 1 << index;
        lightBits |= bits;
        changed();
    }

    static void materialChanged(int bits) {
        materialBits |= bits;
        changed();
    }

    static void textureChanged(int bits) {
        textureBits |= bits;
        changed();
    }

    static void settle() {
        if ((GlState.dirty & Dirty.SETTINGS) == 0) return;
        if (GlState.dirty == Dirty.ALL) touchedLights = 0xFF;
        int bits = 0;
        int flags = (GlState.blend ? 1 : 0) | (GlState.alphaTest ? 2 : 0);
        int rgb = GlState.blendSrcRgb << 16 | GlState.blendDstRgb, alpha = GlState.blendSrcAlpha << 16 | GlState.blendDstAlpha;
        if (flags != pipeline || rgb != blendRgb || alpha != blendAlpha || GlState.alphaFunc != alphaFunc) {
            pipeline = flags;
            blendRgb = rgb;
            blendAlpha = alpha;
            alphaFunc = GlState.alphaFunc;
            bits |= Dirty.PIPELINE;
        }
        flags = (GlState.lighting ? 1 : 0) | (GlState.fog ? 2 : 0) | (GlState.rescaleNormal ? 4 : 0) | (GlState.normalize ? 8 : 0) | (GlState.flatShade ? 16 : 0) | GlState.lightEnabled << 8;
        if (flags != program) {
            program = flags;
            bits |= Dirty.PROGRAM;
        }
        if (GlState.colorMaterial != colorMaterial || GlState.colorMaterialFace != colorFace || GlState.colorMaterialMode != colorMode) {
            colorMaterial = GlState.colorMaterial;
            colorFace = GlState.colorMaterialFace;
            colorMode = GlState.colorMaterialMode;
            bits |= Dirty.PROGRAM | Dirty.FIXED;
        }
        for (int left = touchedLights; left != 0; left &= left - 1) {
            int i = Integer.numberOfTrailingZeros(left);
            if (store(GlState.lights[i], lights[i], 0)) bits |= Dirty.FIXED | lightBits;
        }
        if (store(GlState.lightModelAmbient, ambient, 0)) bits |= Dirty.FIXED;
        boolean tracked = colorMaterial && colorFace != BACK && colorMode == AMBIENT_AND_DIFFUSE && GlState.program == null;
        if (store(GlState.material, material, tracked ? 8 : 0)) bits |= Dirty.FIXED | materialBits;
        GlTexture bound = GlState.textures[GlState.T_2D];
        if (bound != texture) {
            texture = bound;
            bits |= textureBits;
        }
        if (bound != null && (bound.minFilter != minFilter || bound.magFilter != magFilter)) {
            minFilter = bound.minFilter;
            magFilter = bound.magFilter;
            bits |= Dirty.DESCRIPTORS;
        }
        touchedLights = lightBits = materialBits = textureBits = 0;
        GlState.dirty = GlState.dirty & ~Dirty.SETTINGS | bits;
    }

    private static boolean store(float[] from, float[] to, int start) {
        if (Arrays.equals(from, start, to.length, to, start, to.length)) return false;
        System.arraycopy(from, start, to, start, to.length - start);
        return true;
    }
}
