package net.nostalgica.celeritas.vulkan.gl;

/**
 * The GL context. One render thread owns it, so everything is a plain static: reads and writes inline into callers.
 * Setters live in the GL* entry classes; they compare first and only then write and set {@link #dirty}.
 */
public final class GlState {
    public static final int UNITS = 32;
    public static final int FIXED_UNITS = 4;
    /** Texture target slots per unit. */
    public static final int T_2D = 0, T_1D = 1, T_3D = 2, T_CUBE = 3, T_2D_ARRAY = 4, T_BUFFER = 5, T_RECT = 6, TARGETS = 7;

    public static int dirty = Dirty.ALL;
    public static int error;

    public static GlProgram program;
    public static GlVertexArray defaultVertexArray = new GlVertexArray(0);
    public static GlVertexArray vertexArray = defaultVertexArray;
    public static GlBuffer arrayBuffer, pixelPackBuffer, pixelUnpackBuffer, copyReadBuffer, copyWriteBuffer;
    public static GlBuffer drawIndirectBuffer, uniformBuffer, storageBuffer, textureBuffer, queryBuffer;
    public static final GlBuffer[] uniformBuffers = new GlBuffer[36];
    public static final long[] uniformOffsets = new long[36];
    public static final long[] uniformSizes = new long[36];
    public static final GlBuffer[] storageBuffers = new GlBuffer[16];
    public static final long[] storageOffsets = new long[16];
    public static final long[] storageSizes = new long[16];

    public static GlFramebuffer defaultFramebuffer = new GlFramebuffer(0);
    public static GlFramebuffer drawFramebuffer = defaultFramebuffer;
    public static GlFramebuffer readFramebuffer = defaultFramebuffer;

    public static int activeTexture;
    public static int clientActiveTexture;
    /** Index {@code unit * TARGETS + slot}. */
    public static final GlTexture[] textures = new GlTexture[UNITS * TARGETS];
    public static final GlSampler[] samplers = new GlSampler[UNITS];
    /** Fixed-function texturing enables: bit per target slot, per unit. */
    public static final int[] textureEnabled = new int[UNITS];

    // pipeline state
    public static boolean blend;
    public static int blendSrcRgb = 1, blendDstRgb, blendSrcAlpha = 1, blendDstAlpha;
    public static int blendEquationRgb = 0x8006, blendEquationAlpha = 0x8006;
    /** Bits RGBA = 1, 2, 4, 8, matching VkColorComponentFlagBits. */
    public static int colorMask = 15;
    public static boolean colorLogicOp;
    public static int logicOp = 0x1503;
    public static boolean alphaTest;
    public static int alphaFunc = 0x0207;
    public static int polygonMode = 0x1B02;
    public static final float[] blendColor = new float[4];

    // raster state
    public static boolean depthTest;
    public static boolean depthMask = true;
    public static int depthFunc = 0x0201;
    public static boolean cullFace;
    public static int cullMode = 0x0405;
    public static int frontFace = 0x0901;
    public static boolean polygonOffsetFill, polygonOffsetLine;
    public static float polygonOffsetFactor, polygonOffsetUnits;
    public static float lineWidth = 1f;
    public static float pointSize = 1f;
    public static boolean stencilTest;
    public static int stencilFunc = 0x0207, stencilRef, stencilMask = -1, stencilWriteMask = -1;
    public static int stencilFail = 0x1E00, stencilDepthFail = 0x1E00, stencilPass = 0x1E00;
    public static int stencilBackFunc = 0x0207, stencilBackRef, stencilBackMask = -1, stencilBackWriteMask = -1;
    public static int stencilBackFail = 0x1E00, stencilBackDepthFail = 0x1E00, stencilBackPass = 0x1E00;
    public static int viewportX, viewportY, viewportWidth, viewportHeight;
    public static float depthNear = 0f, depthFar = 1f;
    public static boolean scissorTest;
    public static int scissorX, scissorY, scissorWidth, scissorHeight;
    public static final float[] clearColor = new float[4];
    public static float clearDepth = 1f;
    public static int clearStencil;
    public static boolean lineSmooth, pointSmooth, lineStipple;

    // fixed function
    public static boolean lighting, colorMaterial, normalize, rescaleNormal, fog;
    public static int colorMaterialFace = 0x0408, colorMaterialMode = 0x1602;
    public static boolean flatShade;
    public static int fogMode = 0x0800, fogDistanceMode = 0x855C, fogHint;
    public static float alphaRef, fogStart = 0f, fogEnd = 1f, fogDensity = 1f;
    public static final float[] fogColor = new float[4];
    public static int lightEnabled;
    /** Per light (8): position 0..3 in eye space, ambient 4..7, diffuse 8..11, specular 12..15, attenuation 16..18, spot 19..23. */
    public static final float[][] lights = new float[8][24];
    public static final float[] lightModelAmbient = {0.2f, 0.2f, 0.2f, 1f};
    public static boolean lightModelTwoSide, lightModelLocalViewer;
    /** ambient 0..3, diffuse 4..7, specular 8..11, emission 12..15, shininess 16. */
    public static final float[] material = {0.2f, 0.2f, 0.2f, 1f, 0.8f, 0.8f, 0.8f, 1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0f};
    public static int clipPlaneEnabled;
    /** Eye-space plane equations. */
    public static final float[][] clipPlanes = new float[6][4];

    /**
     * Texture environment per fixed unit, GL enums: 0 mode, 1 combineRgb, 2 combineAlpha, 3..5 srcRgb, 6..8 srcAlpha,
     * 9..11 operandRgb, 12..14 operandAlpha, 15 rgbScale, 16 alphaScale.
     */
    public static final int[][] texEnv = new int[FIXED_UNITS][];
    public static final float[][] texEnvColor = new float[FIXED_UNITS][4];
    /** Bits 0..3 = S, T, R, Q generation enabled. */
    public static final int[] texGenEnabled = new int[FIXED_UNITS];
    /** Mode per coordinate. */
    public static final int[][] texGenMode = new int[FIXED_UNITS][4];
    /** Object planes 0..15, eye planes (already multiplied by the inverse modelview) 16..31. */
    public static final float[][] texGenPlanes = new float[FIXED_UNITS][32];

    // current vertex attributes
    public static float colorR = 1f, colorG = 1f, colorB = 1f, colorA = 1f;
    public static float normalX, normalY, normalZ = 1f;
    /** s, t, r, q per unit. */
    public static final float[] texCoord = new float[8 * 4];
    /** Generic attribute values, 4 per index. */
    public static final float[] genericAttribs = new float[16 * 4];

    static {
        for (int i = 0; i < FIXED_UNITS; i++) {
            texEnv[i] = new int[]{0x2100, 0x2100, 0x2100, 0x1702, 0x8578, 0x8576, 0x1702, 0x8578, 0x8576,
                    0x0300, 0x0300, 0x0302, 0x0302, 0x0302, 0x0302, 1, 1};
            texGenMode[i] = new int[]{0x2400, 0x2400, 0x2400, 0x2400};
            texGenPlanes[i][0] = texGenPlanes[i][16] = 1f;
            texGenPlanes[i][5] = texGenPlanes[i][21] = 1f;
        }
        for (int i = 0; i < 8; i++) {
            texCoord[i * 4 + 3] = 1f;
            lights[i][2] = 1f;
            lights[i][7] = 1f;
            lights[i][16] = 1f;
            lights[i][21] = -1f;
            lights[i][23] = 180f;
        }
        for (int i = 0; i < 3; i++) {
            lights[0][8 + i] = 1f;
            lights[0][12 + i] = 1f;
        }
        for (int i = 0; i < 16; i++) genericAttribs[i * 4 + 3] = 1f;
    }

    private GlState() {
    }

    /** Called when recording moves to a new command buffer, which starts with no bound state. */
    public static void invalidate() {
        dirty = Dirty.ALL;
    }
}
