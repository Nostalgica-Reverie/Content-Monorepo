package net.nostalgica.reveritas.vulkan.gl;

/** Bits of {@link GlState#dirty}: what the next draw has to re-send to Vulkan. */
public final class Dirty {
    /** Selected program or anything in the fixed-function shader key changed. */
    public static final int PROGRAM = 1;
    /** State baked into the VkPipeline: blend, color mask, logic op, alpha func, polygon mode. */
    public static final int PIPELINE = 1 << 1;
    /** Enabled arrays, pointers, bound vertex array or index buffer. */
    public static final int VERTEX = 1 << 2;
    /** Bound textures, samplers, uniform or texel buffers. */
    public static final int DESCRIPTORS = 1 << 3;
    /** Modelview or projection matrix. */
    public static final int MATRIX = 1 << 4;
    /** Current color, normal, texture coordinates, alpha ref, fog range, point size. */
    public static final int CONSTANTS = 1 << 5;
    /** Lights, material, fog color, texture matrices, texgen planes, environment colors, clip planes. */
    public static final int FIXED = 1 << 6;
    public static final int VIEWPORT = 1 << 7;
    public static final int SCISSOR = 1 << 8;
    /** Depth test, depth write, compare op, cull mode, front face, depth bias, stencil. */
    public static final int RASTER = 1 << 9;
    public static final int BLEND_COLOR = 1 << 10;
    public static final int FRAMEBUFFER = 1 << 11;
    public static final int ALL = -1;

    private Dirty() {
    }
}
