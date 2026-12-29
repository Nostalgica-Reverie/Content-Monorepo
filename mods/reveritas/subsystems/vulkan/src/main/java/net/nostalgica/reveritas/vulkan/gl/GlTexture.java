package net.nostalgica.reveritas.vulkan.gl;

public final class GlTexture {
    public final int name;
    public int target;
    public long image;
    public long allocation;
    public long sampleView;
    public long attachmentView;
    public int internalFormat;
    public int vkFormat;
    public int width;
    public int height;
    public int depth = 1;
    public int levels;
    int layout;
    boolean feedback;
    public long lastUsed;
    public long sampler;
    public boolean samplerDirty = true;
    public int minFilter = 0x2702;
    public int magFilter = 0x2601;
    public int wrapS = 0x2901;
    public int wrapT = 0x2901;
    public int wrapR = 0x2901;
    public int baseLevel;
    public int maxLevel = 1000;
    public float minLod = -1000f;
    public float maxLod = 1000f;
    public float lodBias;
    public float anisotropy = 1f;
    public int compareMode;
    public int compareFunc = 0x0203;
    public final float[] borderColor = new float[4];
    public boolean generateMipmap;
    public GlBuffer texelBuffer;
    public int version;

    public PixelFormats.Format format;
    public int layers = 1;
    public int definedLevels;
    public boolean immutable;
    public int swizzle = PixelFormats.IDENTITY;
    public int depthMode = 0x1909;
    public boolean viewDirty = true;
    long viewKey;
    long[] attachmentViews;
    int pass;
    int pendingClear;
    int clearLevel, clearLayer;
    final int[] clearColor = new int[4];
    float clearDepth;
    int clearStencil;
    long uploadEpoch;
    boolean attached;
    int texelFormat;
    long texelOffset, texelSize;
    long texelView;
    int texelVersion;

    public GlTexture(int name) {
        this.name = name;
    }
}
