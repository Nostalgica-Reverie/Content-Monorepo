package net.nostalgica.reveritas.vulkan.gl;

public final class GlFramebuffer {
    public static final int MAX_COLOR = 8;

    public final int name;
    public final GlTexture[] color = new GlTexture[MAX_COLOR];
    public final int[] colorLevel = new int[MAX_COLOR];
    public final int[] colorLayer = new int[MAX_COLOR];
    public GlTexture depth;
    public int depthLevel;
    public GlTexture stencil;
    public final int[] drawBuffers = {0, -1, -1, -1, -1, -1, -1, -1};
    public int drawBufferCount = 1;
    public int readBuffer;
    public boolean dirty = true;
    public int formatId;
    public int width;
    public int height;

    public int depthLayer;
    int version;
    int storageVersion;

    public GlFramebuffer(int name) {
        this.name = name;
    }
}
