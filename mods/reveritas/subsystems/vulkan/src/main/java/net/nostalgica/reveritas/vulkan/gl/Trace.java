package net.nostalgica.reveritas.vulkan.gl;

import static org.lwjgl.system.MemoryUtil.memGetInt;

import org.lwjgl.opengl.GL11;

public final class Trace {
    private static final long PRIME = 0x9E3779B97F4A7C15L;

    static boolean active, keeps;
    private static boolean failed;
    private static long hash, entry;
    private static int lightsVersion;
    private static float lightX, lightY;
    private static int list;

    private Trace() {
    }

    public static long key() {
        if (GlLists.recording || GlImmediate.active || GlState.program != null || Matrices.mode != GL11.GL_MODELVIEW) return 0;
        long key = mix(GlFixed.switches(), settings());
        return key == 0 ? 1 : key;
    }

    private static long settings() {
        long key = GlState.textureEnabled[0] | (long) GlState.textureEnabled[1] << 8 | (long) GlState.activeTexture << 16 | (long) GlState.clientActiveTexture << 24
                | (GlState.depthMask ? 1L << 32 : 0) | (GlState.flatShade ? 1L << 33 : 0) | (long) GlState.colorMask << 34 | (long) (GlState.depthFunc & 7) << 38 | (long) (GlState.alphaFunc & 7) << 41;
        key = mix(key, (long) GlState.blendSrcRgb << 32 | GlState.blendDstRgb);
        key = mix(key, (long) GlState.blendSrcAlpha << 32 | GlState.blendDstAlpha);
        key = mix(key, (long) GlState.blendEquationRgb << 32 | GlState.blendEquationAlpha);
        key = mix(key, (long) GlState.cullMode << 32 | GlState.polygonMode);
        key = mix(key, (long) name(GlState.T_2D) << 32 | name(GlState.TARGETS + GlState.T_2D));
        key = mix(key, (long) GlState.texEnv[0][0] << 32 | GlState.texEnv[1][0]);
        key = mix(key, pair(GlState.colorR, GlState.colorG));
        key = mix(key, pair(GlState.colorB, GlState.colorA));
        key = mix(key, pair(GlState.alphaRef, GlState.lineWidth));
        key = mix(key, pair(GlState.polygonOffsetFactor, GlState.polygonOffsetUnits));
        return mix(key, System.identityHashCode(GlState.drawFramebuffer));
    }

    private static int name(int slot) {
        GlTexture texture = GlState.textures[slot];
        return texture == null ? 0 : texture.name;
    }

    static long pair(float a, float b) {
        return (long) Float.floatToRawIntBits(a) << 32 | Float.floatToRawIntBits(b) & 0xFFFFFFFFL;
    }

    static long mix(long key, long value) {
        long mixed = (key ^ value) * PRIME;
        return mixed ^ mixed >>> 32;
    }

    public static void start(long key, boolean keep) {
        start(key, keep, keep ? GlLists.glGenLists(1) : 0);
    }

    static void start(long key, boolean keep, int kept) {
        entry = key;
        keeps = keep;
        failed = false;
        hash = PRIME;
        lightsVersion = GlState.lightsVersion;
        lightX = GlState.texCoord[4];
        lightY = GlState.texCoord[5];
        list = kept;
        active = true;
        GlLists.startTrace(list);
    }

    public static void pause(boolean paused) {
        if (!active) return;
        if (paused && GlLists.recording) GlLists.flush();
        GlLists.recording = !paused;
    }

    public static long stop() {
        GlLists.stopTrace();
        active = false;
        if (key() != entry || GlState.lightsVersion != lightsVersion) failed = true;
        if (!failed) return hash == 0 ? 1 : hash;
        if (list != 0) GlLists.glDeleteLists(list, 1);
        list = 0;
        return 0;
    }

    public static int list() {
        return list;
    }

    public static void live(Runnable part) {
        if (!active) return;
        GlLists.addLive(part);
        hash = mix(hash, 5);
    }

    static void split(int next) {
        if (!active) return;
        GlLists.splitTrace(next);
        hash = mix(hash, 5);
    }

    static void fail() {
        failed = true;
    }

    static void moved(int kind, float a, float b, float c, float d) {
        if (active && GlLists.recording) hash = mix(mix(mix(hash, kind), pair(a, b)), pair(c, d));
    }

    private static long state() {
        if (GlState.program != null) failed = true;
        long key = mix(hash, GlFixed.switches());
        key = mix(key, settings());
        key = mix(key, pair(GlState.normalX, GlState.normalY));
        if (GlState.texCoord[4] != lightX || GlState.texCoord[5] != lightY) key = mix(key, pair(GlState.texCoord[4], GlState.texCoord[5]));
        return key;
    }

    static void called(int list, Runnable[] calls) {
        hash = mix(state(), (long) list << 32 | System.identityHashCode(calls) & 0xFFFFFFFFL);
    }

    static void drawn(VertexLayout layout, int mode, int kind, int count, long data) {
        long key = mix(state(), (long) layout.enabled << 32 | (long) layout.stride << 16 | (long) mode << 8 | kind);
        long end = data + (long) count * layout.stride;
        for (long at = data; at < end; at += 4) key = (key ^ memGetInt(at)) * PRIME ^ key >>> 29;
        hash = key;
    }
}
