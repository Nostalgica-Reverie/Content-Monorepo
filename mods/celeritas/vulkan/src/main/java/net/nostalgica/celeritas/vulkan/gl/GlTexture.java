package net.nostalgica.celeritas.vulkan.gl;

/** Texture object. The default framebuffer attachments use it as well. */
public final class GlTexture {
    public final int name;
    /** GL target the texture was first bound to, 0 before that. */
    public int target;
    public long image;
    public long allocation;
    /** View of all levels with the format swizzle, for sampling. 0 while incomplete. */
    public long sampleView;
    /** View of level 0 for attachments, identity swizzle. Other levels go through GLTextures.attachmentView. */
    public long attachmentView;
    public int internalFormat;
    public int vkFormat;
    public int width;
    public int height;
    public int depth = 1;
    public int levels;
    /** VK_IMAGE_LAYOUT_* the image has after everything recorded so far: general, or depth attachment. */
    int layout;
    /** Whether shaders have sampled this while it was attached, so that it has to stay in the general layout. */
    boolean feedback;
    /** Serial of the last recorded use in the main command buffer. Uploads newer than this can go to the upload buffer. */
    public long lastUsed;
    /** Sampler matching the texture parameters, rebuilt when {@link #samplerDirty}. */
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
    /** Texel buffer source for GL_TEXTURE_BUFFER. */
    public GlBuffer texelBuffer;
    /** Bumped when sampleView or sampler changes. */
    public int version;

    /** Storage format, null without storage. {@code format.base()} is the GL base format (GL_ALPHA, GL_RGB, ...). */
    public PixelFormats.Format format;
    /** Array layers, 6 for cube maps. */
    public int layers = 1;
    /** Bit per level that has been given an image. */
    public int definedLevels;
    public boolean immutable;
    /** Four GL_TEXTURE_SWIZZLE_* values as 3-bit indices: 0..3 = RGBA, 4 = zero, 5 = one. */
    public int swizzle = PixelFormats.IDENTITY;
    public int depthMode = 0x1909;
    public boolean viewDirty = true;
    /** What {@link #sampleView} was made from. */
    long viewKey;
    /** Attachment views of the other levels and layers, index {@code level * layers + layer}. */
    long[] attachmentViews;
    /** {@link Passes#id} of the last pass this was an attachment of. */
    int pass;
    /** Clear that has been requested but not recorded: PixelFormats.COLOR, DEPTH, STENCIL bits. */
    int pendingClear;
    /** Level and layer of the pending clear; level -1 = the whole image. */
    int clearLevel, clearLayer;
    final int[] clearColor = new int[4];
    float clearDepth;
    int clearStencil;
    /** PixelTransfer upload epoch of the last write in the upload command buffer. */
    long uploadEpoch;
    /** Whether a framebuffer may cache facts about the storage. */
    boolean attached;
    int texelFormat;
    long texelOffset, texelSize;
    long texelView;
    int texelVersion;

    public GlTexture(int name) {
        this.name = name;
    }
}
