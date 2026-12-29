package net.nostalgica.celeritas.vulkan.gl;

public final class GlFramebuffer {
    public static final int MAX_COLOR = 8;

    public final int name;
    public final GlTexture[] color = new GlTexture[MAX_COLOR];
    public final int[] colorLevel = new int[MAX_COLOR];
    public final int[] colorLayer = new int[MAX_COLOR];
    public GlTexture depth;
    public int depthLevel;
    public GlTexture stencil;
    /** GL draw buffers: attachment index per fragment output, -1 for GL_NONE. */
    public final int[] drawBuffers = {0, -1, -1, -1, -1, -1, -1, -1};
    public int drawBufferCount = 1;
    public int readBuffer;
    /** Set when attachments or draw buffers change. */
    public boolean dirty = true;
    /** Interned id of the attachment formats, part of the pipeline key. */
    public int formatId;
    public int width;
    public int height;

    public int depthLayer;
    /** Bumped with {@link #dirty}; a pass is only continued while this stays the same. */
    int version;
    /** {@link GlFramebuffers#storageVersion} the cached fields were computed for. */
    int storageVersion;

    public GlFramebuffer(int name) {
        this.name = name;
    }
}
