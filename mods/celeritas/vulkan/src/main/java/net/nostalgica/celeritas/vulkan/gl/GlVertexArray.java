package net.nostalgica.celeritas.vulkan.gl;

/** Vertex array object, also used for the default one that holds client-side arrays. Indexed by {@link Attr}. */
public final class GlVertexArray {
    public final int name;
    /** Bit per {@link Attr} source. */
    public int enabled;
    public final int[] size = new int[Attr.COUNT];
    public final int[] type = new int[Attr.COUNT];
    public final boolean[] normalized = new boolean[Attr.COUNT];
    public final boolean[] integer = new boolean[Attr.COUNT];
    /** Effective stride, never 0. */
    public final int[] stride = new int[Attr.COUNT];
    /** Offset into {@link #buffer}, or a client address when the buffer is null. */
    public final long[] pointer = new long[Attr.COUNT];
    public final GlBuffer[] buffer = new GlBuffer[Attr.COUNT];
    public final int[] divisor = new int[Attr.COUNT];
    public GlBuffer elementBuffer;
    /** Bumped on every change except pure pointer moves within the same layout. */
    public int layoutVersion;

    public GlVertexArray(int name) {
        this.name = name;
    }
}
