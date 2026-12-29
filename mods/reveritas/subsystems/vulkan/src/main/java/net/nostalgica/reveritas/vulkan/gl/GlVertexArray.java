package net.nostalgica.reveritas.vulkan.gl;

public final class GlVertexArray {
    public final int name;
    public int enabled;
    public final int[] size = new int[Attr.COUNT];
    public final int[] type = new int[Attr.COUNT];
    public final boolean[] normalized = new boolean[Attr.COUNT];
    public final boolean[] integer = new boolean[Attr.COUNT];
    public final int[] stride = new int[Attr.COUNT];
    public final long[] pointer = new long[Attr.COUNT];
    public final GlBuffer[] buffer = new GlBuffer[Attr.COUNT];
    public final int[] divisor = new int[Attr.COUNT];
    public GlBuffer elementBuffer;
    public int layoutVersion;

    public GlVertexArray(int name) {
        this.name = name;
    }
}
