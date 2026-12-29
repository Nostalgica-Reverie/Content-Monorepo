package net.nostalgica.reveritas.vulkan.gl;

import static org.lwjgl.system.MemoryUtil.memGetDouble;
import static org.lwjgl.system.MemoryUtil.memGetFloat;
import static org.lwjgl.system.MemoryUtil.memGetInt;
import static org.lwjgl.system.MemoryUtil.memGetByte;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL14C;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL31C;
import org.lwjgl.opengl.GL32C;
import org.lwjgl.opengl.GL43C;
import org.lwjgl.opengl.NVFogDistance;

/** Render state setters: enables, blending, depth, stencil, raster, fog, lighting, texture environment and generation. */
public final class GlFixed {
    // State with no slot in GlState.
    public static boolean primitiveRestart, primitiveRestartFixedIndex;
    public static int primitiveRestartIndex;
    public static boolean pointSprite, programPointSize, colorSum;
    /** GL_FRAGMENT_DEPTH (default) or GL_FOG_COORDINATE. */
    public static int fogCoordSource = GL14.GL_FRAGMENT_DEPTH;
    public static boolean separateSpecular;
    /** Bit per unit: gl_TexCoord is replaced by the point coordinate. */
    public static int coordReplace;
    /** Size min, max, fade threshold, distance attenuation a, b, c. */
    public static final float[] pointParameters = {0f, 8192f, 1f, 1f, 0f, 0f};
    public static int pointSpriteOrigin = GL20C.GL_UPPER_LEFT;
    public static int stippleFactor = 1, stipplePattern = 0xFFFF;
    public static int provokingVertex = GL32C.GL_LAST_VERTEX_CONVENTION;
    static int polygonModeBack = GL11C.GL_FILL;
    static final byte[] polygonStipple = new byte[128];
    static final float[] texLodBias = new float[GlState.UNITS];
    static final float[] clearAccum = new float[4];
    static float sampleCoverage = 1f;
    static boolean sampleCoverageInvert;
    static final int[] hints = {GL11C.GL_DONT_CARE, GL11C.GL_DONT_CARE, GL11C.GL_DONT_CARE, GL11C.GL_DONT_CARE, GL11C.GL_DONT_CARE, GL11C.GL_DONT_CARE};

    /** Enables that only glIsEnabled and the attribute stack see, bit per {@link #otherBit}. */
    static int others = 1 | 2;

    private static final float[] INVERSE = new float[16];
    private static final int GL_FOG_DISTANCE_MODE = NVFogDistance.GL_FOG_DISTANCE_MODE_NV;

    private GlFixed() {
    }

    /** GL keeps the first error until it is read. */
    static void error(int code) {
        if (GlState.error == 0) GlState.error = code;
    }

    public static void glEnable(int cap) {
        if (GlLists.recording && GlLists.add(() -> glEnable(cap))) return;
        set(cap, true);
    }

    public static void glDisable(int cap) {
        if (GlLists.recording && GlLists.add(() -> glDisable(cap))) return;
        set(cap, false);
    }

    public static void glEnablei(int cap, int index) {
        if (index == 0) glEnable(cap);
    }

    public static void glDisablei(int cap, int index) {
        if (index == 0) glDisable(cap);
    }

    public static boolean glIsEnabledi(int cap, int index) {
        return glIsEnabled(cap);
    }

    public static void glEnableIndexedEXT(int cap, int index) {
        glEnablei(cap, index);
    }

    public static void glDisableIndexedEXT(int cap, int index) {
        glDisablei(cap, index);
    }

    public static boolean glIsEnabledIndexedEXT(int cap, int index) {
        return glIsEnabled(cap);
    }

    static void set(int cap, boolean on) {
        switch (cap) {
            case GL11C.GL_TEXTURE_2D -> texture(GlState.T_2D, on);
            case GL11C.GL_BLEND -> {
                if (GlState.blend != on) {
                    GlState.blend = on;
                    GlState.dirty |= Dirty.PIPELINE;
                }
            }
            case GL11.GL_MAP1_VERTEX_3, GL11.GL_MAP1_VERTEX_4 -> GlEvaluators.enable(cap, on);
            case GL11.GL_ALPHA_TEST -> {
                if (GlState.alphaTest != on) {
                    GlState.alphaTest = on;
                    GlState.dirty |= Dirty.PIPELINE;
                }
            }
            case GL11C.GL_DEPTH_TEST -> {
                if (GlState.depthTest != on) {
                    GlState.depthTest = on;
                    GlState.dirty |= Dirty.RASTER;
                }
            }
            case GL11C.GL_CULL_FACE -> {
                if (GlState.cullFace != on) {
                    GlState.cullFace = on;
                    GlState.dirty |= Dirty.RASTER;
                }
            }
            case GL11.GL_LIGHTING -> {
                if (GlState.lighting != on) {
                    GlState.lighting = on;
                    GlState.dirty |= Dirty.PROGRAM;
                }
            }
            case GL11.GL_LIGHT0, GL11.GL_LIGHT1, GL11.GL_LIGHT2, GL11.GL_LIGHT3, GL11.GL_LIGHT4, GL11.GL_LIGHT5, GL11.GL_LIGHT6, GL11.GL_LIGHT7 -> {
                int mask = with(GlState.lightEnabled, 1 << cap - GL11.GL_LIGHT0, on);
                if (GlState.lightEnabled != mask) {
                    GlState.lightEnabled = mask;
                    GlState.dirty |= Dirty.PROGRAM;
                }
            }
            case GL11.GL_COLOR_MATERIAL -> {
                if (GlState.colorMaterial != on) {
                    GlState.colorMaterial = on;
                    trackMaterial();
                    GlState.dirty |= Dirty.PROGRAM | Dirty.FIXED;
                }
            }
            case GL11.GL_FOG -> {
                if (GlState.fog != on) {
                    GlState.fog = on;
                    GlState.dirty |= Dirty.PROGRAM;
                }
            }
            case GL12.GL_RESCALE_NORMAL -> {
                if (GlState.rescaleNormal != on) {
                    GlState.rescaleNormal = on;
                    GlState.dirty |= Dirty.PROGRAM;
                }
            }
            case GL11.GL_NORMALIZE -> {
                if (GlState.normalize != on) {
                    GlState.normalize = on;
                    GlState.dirty |= Dirty.PROGRAM;
                }
            }
            case GL11C.GL_SCISSOR_TEST -> {
                if (GlState.scissorTest != on) {
                    GlState.scissorTest = on;
                    GlState.dirty |= Dirty.SCISSOR;
                }
            }
            case GL11C.GL_STENCIL_TEST -> {
                if (GlState.stencilTest != on) {
                    GlState.stencilTest = on;
                    GlState.dirty |= Dirty.RASTER;
                }
            }
            case GL11C.GL_POLYGON_OFFSET_FILL -> {
                if (GlState.polygonOffsetFill != on) {
                    GlState.polygonOffsetFill = on;
                    GlState.dirty |= Dirty.RASTER;
                }
            }
            case GL11C.GL_POLYGON_OFFSET_LINE -> {
                if (GlState.polygonOffsetLine != on) {
                    GlState.polygonOffsetLine = on;
                    GlState.dirty |= Dirty.RASTER;
                }
            }
            case GL11C.GL_COLOR_LOGIC_OP -> {
                if (GlState.colorLogicOp != on) {
                    GlState.colorLogicOp = on;
                    GlState.dirty |= Dirty.PIPELINE;
                }
            }
            case GL11C.GL_TEXTURE_1D -> texture(GlState.T_1D, on);
            case GL12C.GL_TEXTURE_3D -> texture(GlState.T_3D, on);
            case GL13C.GL_TEXTURE_CUBE_MAP -> texture(GlState.T_CUBE, on);
            case GL31C.GL_TEXTURE_RECTANGLE -> texture(GlState.T_RECT, on);
            case GL11.GL_TEXTURE_GEN_S, GL11.GL_TEXTURE_GEN_T, GL11.GL_TEXTURE_GEN_R, GL11.GL_TEXTURE_GEN_Q -> {
                int unit = GlState.activeTexture;
                if (unit >= GlState.FIXED_UNITS) return;
                int mask = with(GlState.texGenEnabled[unit], 1 << cap - GL11.GL_TEXTURE_GEN_S, on);
                if (GlState.texGenEnabled[unit] != mask) {
                    GlState.texGenEnabled[unit] = mask;
                    GlState.dirty |= Dirty.PROGRAM;
                }
            }
            case GL11.GL_CLIP_PLANE0, GL11.GL_CLIP_PLANE1, GL11.GL_CLIP_PLANE2, GL11.GL_CLIP_PLANE3, GL11.GL_CLIP_PLANE4, GL11.GL_CLIP_PLANE5 -> {
                int mask = with(GlState.clipPlaneEnabled, 1 << cap - GL11.GL_CLIP_PLANE0, on);
                if (GlState.clipPlaneEnabled != mask) {
                    GlState.clipPlaneEnabled = mask;
                    GlState.dirty |= Dirty.PROGRAM;
                }
            }
            case GL11C.GL_LINE_SMOOTH -> {
                if (GlState.lineSmooth != on) {
                    GlState.lineSmooth = on;
                    GlState.dirty |= Dirty.PROGRAM;
                }
            }
            case GL11.GL_POINT_SMOOTH -> {
                if (GlState.pointSmooth != on) {
                    GlState.pointSmooth = on;
                    GlState.dirty |= Dirty.PROGRAM;
                }
            }
            case GL11.GL_LINE_STIPPLE -> {
                if (GlState.lineStipple != on) {
                    GlState.lineStipple = on;
                    GlState.dirty |= Dirty.PROGRAM;
                }
            }
            case GL20.GL_POINT_SPRITE -> {
                if (pointSprite != on) {
                    pointSprite = on;
                    GlState.dirty |= Dirty.PROGRAM;
                }
            }
            case GL20C.GL_VERTEX_PROGRAM_POINT_SIZE -> {
                if (programPointSize != on) {
                    programPointSize = on;
                    GlState.dirty |= Dirty.PROGRAM;
                }
            }
            case GL14.GL_COLOR_SUM -> {
                if (colorSum != on) {
                    colorSum = on;
                    GlState.dirty |= Dirty.PROGRAM;
                }
            }
            case GL31C.GL_PRIMITIVE_RESTART -> primitiveRestart = on;
            case GL43C.GL_PRIMITIVE_RESTART_FIXED_INDEX -> primitiveRestartFixedIndex = on;
            default -> {
                int bit = otherBit(cap);
                if (bit != 0) others = with(others, bit, on);
                else error(GL11C.GL_INVALID_ENUM);
            }
        }
    }

    private static int with(int mask, int bit, boolean on) {
        return on ? mask | bit : mask & ~bit;
    }

    private static void texture(int slot, boolean on) {
        int unit = GlState.activeTexture;
        int mask = with(GlState.textureEnabled[unit], 1 << slot, on);
        if (GlState.textureEnabled[unit] == mask) return;
        GlState.textureEnabled[unit] = mask;
        GlState.dirty |= Dirty.PROGRAM | Dirty.DESCRIPTORS;
    }

    private static int otherBit(int cap) {
        return switch (cap) {
            case GL11C.GL_DITHER -> 1;
            case GL13C.GL_MULTISAMPLE -> 2;
            case GL11C.GL_POLYGON_SMOOTH -> 4;
            case GL11.GL_POLYGON_STIPPLE -> 8;
            case GL11C.GL_POLYGON_OFFSET_POINT -> 16;
            case GL13C.GL_SAMPLE_ALPHA_TO_COVERAGE -> 32;
            case GL13C.GL_SAMPLE_ALPHA_TO_ONE -> 64;
            case GL13C.GL_SAMPLE_COVERAGE -> 128;
            case GL32C.GL_DEPTH_CLAMP -> 256;
            case GL30C.GL_FRAMEBUFFER_SRGB -> 512;
            case GL32C.GL_TEXTURE_CUBE_MAP_SEAMLESS -> 1024;
            case GL43C.GL_DEBUG_OUTPUT -> 2048;
            case GL43C.GL_DEBUG_OUTPUT_SYNCHRONOUS -> 4096;
            case GL30C.GL_RASTERIZER_DISCARD -> 8192;
            case GL20.GL_VERTEX_PROGRAM_TWO_SIDE -> 16384;
            case GL11.GL_AUTO_NORMAL -> 32768;
            case GL11.GL_INDEX_LOGIC_OP -> 65536;
            case GL32C.GL_SAMPLE_MASK -> 131072;
            default -> cap >= GL11.GL_MAP1_COLOR_4 && cap <= GL11.GL_MAP1_VERTEX_4 || cap >= GL11.GL_MAP2_COLOR_4 && cap <= GL11.GL_MAP2_VERTEX_4 ? 1 << 30 : 0;
        };
    }

    public static boolean glIsEnabled(int cap) {
        return switch (cap) {
            case GL11C.GL_TEXTURE_2D -> (GlState.textureEnabled[GlState.activeTexture] & 1 << GlState.T_2D) != 0;
            case GL11C.GL_BLEND -> GlState.blend;
            case GL11.GL_ALPHA_TEST -> GlState.alphaTest;
            case GL11.GL_MAP1_VERTEX_3, GL11.GL_MAP1_VERTEX_4 -> GlEvaluators.isEnabled(cap);
            case GL11C.GL_DEPTH_TEST -> GlState.depthTest;
            case GL11C.GL_CULL_FACE -> GlState.cullFace;
            case GL11.GL_LIGHTING -> GlState.lighting;
            case GL11.GL_LIGHT0, GL11.GL_LIGHT1, GL11.GL_LIGHT2, GL11.GL_LIGHT3, GL11.GL_LIGHT4, GL11.GL_LIGHT5, GL11.GL_LIGHT6, GL11.GL_LIGHT7 ->
                (GlState.lightEnabled & 1 << cap - GL11.GL_LIGHT0) != 0;
            case GL11.GL_COLOR_MATERIAL -> GlState.colorMaterial;
            case GL11.GL_FOG -> GlState.fog;
            case GL12.GL_RESCALE_NORMAL -> GlState.rescaleNormal;
            case GL11.GL_NORMALIZE -> GlState.normalize;
            case GL11C.GL_SCISSOR_TEST -> GlState.scissorTest;
            case GL11C.GL_STENCIL_TEST -> GlState.stencilTest;
            case GL11C.GL_POLYGON_OFFSET_FILL -> GlState.polygonOffsetFill;
            case GL11C.GL_POLYGON_OFFSET_LINE -> GlState.polygonOffsetLine;
            case GL11C.GL_COLOR_LOGIC_OP -> GlState.colorLogicOp;
            case GL11C.GL_TEXTURE_1D -> (GlState.textureEnabled[GlState.activeTexture] & 1 << GlState.T_1D) != 0;
            case GL12C.GL_TEXTURE_3D -> (GlState.textureEnabled[GlState.activeTexture] & 1 << GlState.T_3D) != 0;
            case GL13C.GL_TEXTURE_CUBE_MAP -> (GlState.textureEnabled[GlState.activeTexture] & 1 << GlState.T_CUBE) != 0;
            case GL31C.GL_TEXTURE_RECTANGLE -> (GlState.textureEnabled[GlState.activeTexture] & 1 << GlState.T_RECT) != 0;
            case GL11.GL_TEXTURE_GEN_S, GL11.GL_TEXTURE_GEN_T, GL11.GL_TEXTURE_GEN_R, GL11.GL_TEXTURE_GEN_Q ->
                GlState.activeTexture < GlState.FIXED_UNITS && (GlState.texGenEnabled[GlState.activeTexture] & 1 << cap - GL11.GL_TEXTURE_GEN_S) != 0;
            case GL11.GL_CLIP_PLANE0, GL11.GL_CLIP_PLANE1, GL11.GL_CLIP_PLANE2, GL11.GL_CLIP_PLANE3, GL11.GL_CLIP_PLANE4, GL11.GL_CLIP_PLANE5 ->
                (GlState.clipPlaneEnabled & 1 << cap - GL11.GL_CLIP_PLANE0) != 0;
            case GL11C.GL_LINE_SMOOTH -> GlState.lineSmooth;
            case GL11.GL_POINT_SMOOTH -> GlState.pointSmooth;
            case GL11.GL_LINE_STIPPLE -> GlState.lineStipple;
            case GL20.GL_POINT_SPRITE -> pointSprite;
            case GL20C.GL_VERTEX_PROGRAM_POINT_SIZE -> programPointSize;
            case GL14.GL_COLOR_SUM -> colorSum;
            case GL31C.GL_PRIMITIVE_RESTART -> primitiveRestart;
            case GL43C.GL_PRIMITIVE_RESTART_FIXED_INDEX -> primitiveRestartFixedIndex;
            case GL11.GL_VERTEX_ARRAY, GL11.GL_NORMAL_ARRAY, GL11.GL_COLOR_ARRAY, GL11.GL_TEXTURE_COORD_ARRAY,
                    GL14.GL_FOG_COORDINATE_ARRAY, GL14.GL_SECONDARY_COLOR_ARRAY ->
                GlArrays.isClientStateEnabled(cap);
            case GL11.GL_INDEX_ARRAY, GL11.GL_EDGE_FLAG_ARRAY -> false;
            default -> {
                int bit = otherBit(cap);
                if (bit == 0) error(GL11C.GL_INVALID_ENUM);
                yield (others & bit) != 0;
            }
        };
    }

    public static void glBlendFunc(int source, int destination) {
        glBlendFuncSeparate(source, destination, source, destination);
    }

    public static void glBlendFuncSeparate(int srcRgb, int dstRgb, int srcAlpha, int dstAlpha) {
        if (GlLists.recording && GlLists.add(() -> glBlendFuncSeparate(srcRgb, dstRgb, srcAlpha, dstAlpha))) return;
        if (GlState.blendSrcRgb == srcRgb && GlState.blendDstRgb == dstRgb && GlState.blendSrcAlpha == srcAlpha && GlState.blendDstAlpha == dstAlpha) return;
        GlState.blendSrcRgb = srcRgb;
        GlState.blendDstRgb = dstRgb;
        GlState.blendSrcAlpha = srcAlpha;
        GlState.blendDstAlpha = dstAlpha;
        GlState.dirty |= Dirty.PIPELINE;
    }

    public static void glBlendFunci(int buffer, int source, int destination) {
        if (buffer == 0) glBlendFuncSeparate(source, destination, source, destination);
    }

    public static void glBlendFuncSeparatei(int buffer, int srcRgb, int dstRgb, int srcAlpha, int dstAlpha) {
        if (buffer == 0) glBlendFuncSeparate(srcRgb, dstRgb, srcAlpha, dstAlpha);
    }

    public static void glBlendEquation(int mode) {
        glBlendEquationSeparate(mode, mode);
    }

    public static void glBlendEquationSeparate(int rgb, int alpha) {
        if (GlLists.recording && GlLists.add(() -> glBlendEquationSeparate(rgb, alpha))) return;
        if (GlState.blendEquationRgb == rgb && GlState.blendEquationAlpha == alpha) return;
        if (!validEquation(rgb) || !validEquation(alpha)) {
            error(GL11C.GL_INVALID_ENUM);
            return;
        }
        GlState.blendEquationRgb = rgb;
        GlState.blendEquationAlpha = alpha;
        GlState.dirty |= Dirty.PIPELINE;
    }

    private static boolean validEquation(int mode) {
        return mode >= GL14C.GL_FUNC_ADD && mode <= GL14C.GL_MAX || mode == GL14C.GL_FUNC_SUBTRACT || mode == GL14C.GL_FUNC_REVERSE_SUBTRACT;
    }

    public static void glBlendEquationi(int buffer, int mode) {
        if (buffer == 0) glBlendEquationSeparate(mode, mode);
    }

    public static void glBlendEquationSeparatei(int buffer, int rgb, int alpha) {
        if (buffer == 0) glBlendEquationSeparate(rgb, alpha);
    }

    public static void glBlendColor(float r, float g, float b, float a) {
        if (GlLists.recording && GlLists.add(() -> glBlendColor(r, g, b, a))) return;
        if (put(GlState.blendColor, 0, r, g, b, a)) GlState.dirty |= Dirty.BLEND_COLOR;
    }

    /** Stores four values, true when any changed. */
    private static boolean put(float[] target, int at, float a, float b, float c, float d) {
        if (target[at] == a && target[at + 1] == b && target[at + 2] == c && target[at + 3] == d) return false;
        target[at] = a;
        target[at + 1] = b;
        target[at + 2] = c;
        target[at + 3] = d;
        return true;
    }

    public static void glAlphaFunc(int func, float reference) {
        if (GlLists.recording && GlLists.add(() -> glAlphaFunc(func, reference))) return;
        if (!validCompare(func)) return;
        if (GlState.alphaFunc != func) {
            GlState.alphaFunc = func;
            GlState.dirty |= Dirty.PIPELINE;
        }
        float clamped = clamp(reference);
        if (GlState.alphaRef != clamped) {
            GlState.alphaRef = clamped;
            GlState.dirty |= Dirty.CONSTANTS;
        }
    }

    private static boolean validCompare(int func) {
        if (func >= GL11C.GL_NEVER && func <= GL11C.GL_ALWAYS) return true;
        error(GL11C.GL_INVALID_ENUM);
        return false;
    }

    private static float clamp(double value) {
        return (float) Math.clamp(value, 0.0, 1.0);
    }

    public static void glDepthFunc(int func) {
        if (GlLists.recording && GlLists.add(() -> glDepthFunc(func))) return;
        if (GlState.depthFunc == func || !validCompare(func)) return;
        GlState.depthFunc = func;
        GlState.dirty |= Dirty.RASTER;
    }

    public static void glDepthMask(boolean on) {
        if (GlLists.recording && GlLists.add(() -> glDepthMask(on))) return;
        if (GlState.depthMask == on) return;
        GlState.depthMask = on;
        GlState.dirty |= Dirty.RASTER;
    }

    public static void glDepthRange(double near, double far) {
        if (GlLists.recording && GlLists.add(() -> glDepthRange(near, far))) return;
        float n = clamp(near), f = clamp(far);
        if (GlState.depthNear == n && GlState.depthFar == f) return;
        GlState.depthNear = n;
        GlState.depthFar = f;
        GlState.dirty |= Dirty.VIEWPORT;
    }

    public static void glDepthRangef(float near, float far) {
        glDepthRange(near, far);
    }

    public static void glCullFace(int mode) {
        if (GlLists.recording && GlLists.add(() -> glCullFace(mode))) return;
        if (GlState.cullMode == mode) return;
        if (mode != GL11C.GL_FRONT && mode != GL11C.GL_BACK && mode != GL11C.GL_FRONT_AND_BACK) {
            error(GL11C.GL_INVALID_ENUM);
            return;
        }
        GlState.cullMode = mode;
        GlState.dirty |= Dirty.RASTER;
    }

    public static void glFrontFace(int mode) {
        if (GlLists.recording && GlLists.add(() -> glFrontFace(mode))) return;
        if (GlState.frontFace == mode) return;
        if (mode != GL11C.GL_CW && mode != GL11C.GL_CCW) {
            error(GL11C.GL_INVALID_ENUM);
            return;
        }
        GlState.frontFace = mode;
        GlState.dirty |= Dirty.RASTER;
    }

    public static void glPolygonMode(int face, int mode) {
        if (GlLists.recording && GlLists.add(() -> glPolygonMode(face, mode))) return;
        if (mode < GL11C.GL_POINT || mode > GL11C.GL_FILL) {
            error(GL11C.GL_INVALID_ENUM);
            return;
        }
        if (face != GL11C.GL_FRONT) polygonModeBack = mode;
        // shortcut: Vulkan has one mode for both faces and the front one wins, upgrade when a mod needs two.
        if (face == GL11C.GL_BACK || GlState.polygonMode == mode) return;
        GlState.polygonMode = mode;
        GlState.dirty |= Dirty.PIPELINE | Dirty.RASTER;
    }

    public static void glPolygonOffset(float factor, float units) {
        if (GlLists.recording && GlLists.add(() -> glPolygonOffset(factor, units))) return;
        if (GlState.polygonOffsetFactor == factor && GlState.polygonOffsetUnits == units) return;
        GlState.polygonOffsetFactor = factor;
        GlState.polygonOffsetUnits = units;
        GlState.dirty |= Dirty.RASTER;
    }

    public static void glPolygonOffsetClamp(float factor, float units, float clamp) {
        glPolygonOffset(factor, units);
    }

    public static void glStencilFunc(int func, int reference, int mask) {
        glStencilFuncSeparate(GL11C.GL_FRONT_AND_BACK, func, reference, mask);
    }

    public static void glStencilFuncSeparate(int face, int func, int reference, int mask) {
        if (GlLists.recording && GlLists.add(() -> glStencilFuncSeparate(face, func, reference, mask))) return;
        if (!validCompare(func)) return;
        if (face != GL11C.GL_BACK && (GlState.stencilFunc != func || GlState.stencilRef != reference || GlState.stencilMask != mask)) {
            GlState.stencilFunc = func;
            GlState.stencilRef = reference;
            GlState.stencilMask = mask;
            GlState.dirty |= Dirty.RASTER;
        }
        if (face != GL11C.GL_FRONT && (GlState.stencilBackFunc != func || GlState.stencilBackRef != reference || GlState.stencilBackMask != mask)) {
            GlState.stencilBackFunc = func;
            GlState.stencilBackRef = reference;
            GlState.stencilBackMask = mask;
            GlState.dirty |= Dirty.RASTER;
        }
    }

    public static void glStencilOp(int fail, int depthFail, int pass) {
        glStencilOpSeparate(GL11C.GL_FRONT_AND_BACK, fail, depthFail, pass);
    }

    public static void glStencilOpSeparate(int face, int fail, int depthFail, int pass) {
        if (GlLists.recording && GlLists.add(() -> glStencilOpSeparate(face, fail, depthFail, pass))) return;
        if (face != GL11C.GL_BACK && (GlState.stencilFail != fail || GlState.stencilDepthFail != depthFail || GlState.stencilPass != pass)) {
            GlState.stencilFail = fail;
            GlState.stencilDepthFail = depthFail;
            GlState.stencilPass = pass;
            GlState.dirty |= Dirty.RASTER;
        }
        if (face != GL11C.GL_FRONT && (GlState.stencilBackFail != fail || GlState.stencilBackDepthFail != depthFail || GlState.stencilBackPass != pass)) {
            GlState.stencilBackFail = fail;
            GlState.stencilBackDepthFail = depthFail;
            GlState.stencilBackPass = pass;
            GlState.dirty |= Dirty.RASTER;
        }
    }

    public static void glStencilMask(int mask) {
        glStencilMaskSeparate(GL11C.GL_FRONT_AND_BACK, mask);
    }

    public static void glStencilMaskSeparate(int face, int mask) {
        if (GlLists.recording && GlLists.add(() -> glStencilMaskSeparate(face, mask))) return;
        if (face != GL11C.GL_BACK && GlState.stencilWriteMask != mask) {
            GlState.stencilWriteMask = mask;
            GlState.dirty |= Dirty.RASTER;
        }
        if (face != GL11C.GL_FRONT && GlState.stencilBackWriteMask != mask) {
            GlState.stencilBackWriteMask = mask;
            GlState.dirty |= Dirty.RASTER;
        }
    }

    public static void glColorMask(boolean r, boolean g, boolean b, boolean a) {
        colorMask((r ? 1 : 0) | (g ? 2 : 0) | (b ? 4 : 0) | (a ? 8 : 0));
    }

    static void colorMask(int mask) {
        if (GlLists.recording && GlLists.add(() -> colorMask(mask))) return;
        if (GlState.colorMask == mask) return;
        GlState.colorMask = mask;
        GlState.dirty |= Dirty.PIPELINE;
    }

    public static void glColorMaski(int buffer, boolean r, boolean g, boolean b, boolean a) {
        if (buffer == 0) glColorMask(r, g, b, a);
    }

    public static void glColorMaskIndexedEXT(int buffer, boolean r, boolean g, boolean b, boolean a) {
        glColorMaski(buffer, r, g, b, a);
    }

    public static void glLogicOp(int op) {
        if (GlLists.recording && GlLists.add(() -> glLogicOp(op))) return;
        if (GlState.logicOp == op) return;
        if (op < GL11C.GL_CLEAR || op > GL11C.GL_SET) {
            error(GL11C.GL_INVALID_ENUM);
            return;
        }
        GlState.logicOp = op;
        GlState.dirty |= Dirty.PIPELINE;
    }

    public static void glViewport(int x, int y, int width, int height) {
        if (GlLists.recording && GlLists.add(() -> glViewport(x, y, width, height))) return;
        if (GlState.viewportX == x && GlState.viewportY == y && GlState.viewportWidth == width && GlState.viewportHeight == height) return;
        if (width < 0 || height < 0) {
            error(GL11C.GL_INVALID_VALUE);
            return;
        }
        GlState.viewportX = x;
        GlState.viewportY = y;
        GlState.viewportWidth = width;
        GlState.viewportHeight = height;
        // Wide lines and points read the viewport size from the fixed block.
        GlState.dirty |= Dirty.VIEWPORT | Dirty.FIXED;
    }

    public static void glViewportIndexedf(int index, float x, float y, float width, float height) {
        if (index == 0) glViewport((int) x, (int) y, (int) width, (int) height);
    }

    public static void glScissor(int x, int y, int width, int height) {
        if (GlLists.recording && GlLists.add(() -> glScissor(x, y, width, height))) return;
        if (GlState.scissorX == x && GlState.scissorY == y && GlState.scissorWidth == width && GlState.scissorHeight == height) return;
        if (width < 0 || height < 0) {
            error(GL11C.GL_INVALID_VALUE);
            return;
        }
        GlState.scissorX = x;
        GlState.scissorY = y;
        GlState.scissorWidth = width;
        GlState.scissorHeight = height;
        GlState.dirty |= Dirty.SCISSOR;
    }

    public static void glScissorIndexed(int index, int x, int y, int width, int height) {
        if (index == 0) glScissor(x, y, width, height);
    }

    public static void glLineWidth(float width) {
        if (GlLists.recording && GlLists.add(() -> glLineWidth(width))) return;
        if (GlState.lineWidth == width) return;
        if (!(width > 0f)) {
            error(GL11C.GL_INVALID_VALUE);
            return;
        }
        GlState.lineWidth = width;
        GlState.dirty |= Dirty.RASTER | Dirty.FIXED;
    }

    public static void glLineStipple(int factor, short pattern) {
        if (GlLists.recording && GlLists.add(() -> glLineStipple(factor, pattern))) return;
        int clamped = Math.clamp(factor, 1, 256), bits = pattern & 0xFFFF;
        if (stippleFactor == clamped && stipplePattern == bits) return;
        stippleFactor = clamped;
        stipplePattern = bits;
        GlState.dirty |= Dirty.FIXED;
    }

    public static void glPointSize(float size) {
        if (GlLists.recording && GlLists.add(() -> glPointSize(size))) return;
        if (GlState.pointSize == size) return;
        if (!(size > 0f)) {
            error(GL11C.GL_INVALID_VALUE);
            return;
        }
        GlState.pointSize = size;
        GlState.dirty |= Dirty.CONSTANTS | Dirty.FIXED;
    }

    static void pointParameter(int name, float a, float b, float c) {
        if (GlLists.recording && GlLists.add(() -> pointParameter(name, a, b, c))) return;
        switch (name) {
            case GL14.GL_POINT_SIZE_MIN -> pointParameters[0] = a;
            case GL14.GL_POINT_SIZE_MAX -> pointParameters[1] = a;
            case GL14C.GL_POINT_FADE_THRESHOLD_SIZE -> pointParameters[2] = a;
            case GL14.GL_POINT_DISTANCE_ATTENUATION -> {
                pointParameters[3] = a;
                pointParameters[4] = b;
                pointParameters[5] = c;
            }
            case GL20C.GL_POINT_SPRITE_COORD_ORIGIN -> pointSpriteOrigin = (int) a;
            default -> {
                error(GL11C.GL_INVALID_ENUM);
                return;
            }
        }
        GlState.dirty |= Dirty.PROGRAM | Dirty.FIXED;
    }

    public static void glPointParameterf(int name, float value) {
        pointParameter(name, value, 0f, 0f);
    }

    public static void glPointParameteri(int name, int value) {
        pointParameter(name, value, 0f, 0f);
    }

    public static void nglPointParameterfv(int name, long p) {
        boolean three = name == GL14.GL_POINT_DISTANCE_ATTENUATION;
        pointParameter(name, memGetFloat(p), three ? memGetFloat(p + 4) : 0f, three ? memGetFloat(p + 8) : 0f);
    }

    public static void nglPointParameteriv(int name, long p) {
        boolean three = name == GL14.GL_POINT_DISTANCE_ATTENUATION;
        pointParameter(name, memGetInt(p), three ? memGetInt(p + 4) : 0f, three ? memGetInt(p + 8) : 0f);
    }

    public static void glShadeModel(int mode) {
        if (GlLists.recording && GlLists.add(() -> glShadeModel(mode))) return;
        boolean flat = mode == GL11.GL_FLAT;
        if (GlState.flatShade == flat) return;
        GlState.flatShade = flat;
        GlState.dirty |= Dirty.PROGRAM;
    }

    static int hintIndex(int target) {
        return switch (target) {
            case GL11.GL_PERSPECTIVE_CORRECTION_HINT -> 0;
            case GL11.GL_POINT_SMOOTH_HINT -> 1;
            case GL11C.GL_LINE_SMOOTH_HINT -> 2;
            case GL11C.GL_POLYGON_SMOOTH_HINT -> 3;
            case GL14.GL_GENERATE_MIPMAP_HINT -> 4;
            case GL20C.GL_FRAGMENT_SHADER_DERIVATIVE_HINT -> 5;
            default -> -1;
        };
    }

    public static void glHint(int target, int mode) {
        if (GlLists.recording && GlLists.add(() -> glHint(target, mode))) return;
        if (target == GL11.GL_FOG_HINT) GlState.fogHint = mode;
        else if (hintIndex(target) >= 0) hints[hintIndex(target)] = mode;
    }

    public static void glClearColor(float r, float g, float b, float a) {
        if (GlLists.recording && GlLists.add(() -> glClearColor(r, g, b, a))) return;
        put(GlState.clearColor, 0, r, g, b, a);
    }

    public static void glClearDepth(double depth) {
        if (GlLists.recording && GlLists.add(() -> glClearDepth(depth))) return;
        GlState.clearDepth = clamp(depth);
    }

    public static void glClearDepthf(float depth) {
        glClearDepth(depth);
    }

    public static void glClearStencil(int value) {
        if (GlLists.recording && GlLists.add(() -> glClearStencil(value))) return;
        GlState.clearStencil = value;
    }

    /** Integer colors cover the whole int range. */
    private static float normalized(int value) {
        return (float) Math.max(value / 2147483647.0, -1.0);
    }

    static void fog(int name, float a, float b, float c, float d) {
        if (GlLists.recording && GlLists.add(() -> fog(name, a, b, c, d))) return;
        switch (name) {
            case GL11.GL_FOG_MODE -> {
                int mode = (int) a;
                if (GlState.fogMode == mode) return;
                if (mode != GL11C.GL_LINEAR && mode != GL11.GL_EXP && mode != GL11.GL_EXP2) {
                    error(GL11C.GL_INVALID_ENUM);
                    return;
                }
                GlState.fogMode = mode;
                GlState.dirty |= Dirty.PROGRAM;
            }
            case GL11.GL_FOG_DENSITY -> {
                if (GlState.fogDensity == a) return;
                if (a < 0f) {
                    error(GL11C.GL_INVALID_VALUE);
                    return;
                }
                GlState.fogDensity = a;
                GlState.dirty |= Dirty.CONSTANTS | Dirty.FIXED;
            }
            case GL11.GL_FOG_START -> {
                if (GlState.fogStart == a) return;
                GlState.fogStart = a;
                GlState.dirty |= Dirty.CONSTANTS | Dirty.FIXED;
            }
            case GL11.GL_FOG_END -> {
                if (GlState.fogEnd == a) return;
                GlState.fogEnd = a;
                GlState.dirty |= Dirty.CONSTANTS | Dirty.FIXED;
            }
            case GL11.GL_FOG_COLOR -> {
                if (put(GlState.fogColor, 0, a, b, c, d)) GlState.dirty |= Dirty.FIXED;
            }
            case GL_FOG_DISTANCE_MODE -> {
                if (GlState.fogDistanceMode == (int) a) return;
                GlState.fogDistanceMode = (int) a;
                GlState.dirty |= Dirty.PROGRAM;
            }
            case GL14.GL_FOG_COORDINATE_SOURCE -> {
                if (fogCoordSource == (int) a) return;
                fogCoordSource = (int) a;
                GlState.dirty |= Dirty.PROGRAM;
            }
            case GL11.GL_FOG_INDEX -> {
            }
            default -> error(GL11C.GL_INVALID_ENUM);
        }
    }

    public static void glFogf(int name, float value) {
        fog(name, value, 0f, 0f, 0f);
    }

    public static void glFogi(int name, int value) {
        fog(name, value, 0f, 0f, 0f);
    }

    public static void nglFogfv(int name, long p) {
        if (name == GL11.GL_FOG_COLOR) fog(name, memGetFloat(p), memGetFloat(p + 4), memGetFloat(p + 8), memGetFloat(p + 12));
        else fog(name, memGetFloat(p), 0f, 0f, 0f);
    }

    public static void nglFogiv(int name, long p) {
        if (name == GL11.GL_FOG_COLOR) fog(name, normalized(memGetInt(p)), normalized(memGetInt(p + 4)), normalized(memGetInt(p + 8)), normalized(memGetInt(p + 12)));
        else fog(name, memGetInt(p), 0f, 0f, 0f);
    }

    static void light(int name, int parameter, float a, float b, float c, float d) {
        if (GlLists.recording && GlLists.add(() -> light(name, parameter, a, b, c, d))) return;
        int index = name - GL11.GL_LIGHT0;
        if (index < 0 || index > 7) {
            error(GL11C.GL_INVALID_ENUM);
            return;
        }
        float[] light = GlState.lights[index];
        switch (parameter) {
            case GL11.GL_POSITION -> {
                float[] m = Matrices.modelview;
                float w = light[3];
                if (!put(light, 0, m[0] * a + m[4] * b + m[8] * c + m[12] * d, m[1] * a + m[5] * b + m[9] * c + m[13] * d,
                        m[2] * a + m[6] * b + m[10] * c + m[14] * d, m[3] * a + m[7] * b + m[11] * c + m[15] * d))
                    return;
                // Directional and positional lights use different shaders.
                if (w == 0f != (light[3] == 0f)) GlState.dirty |= Dirty.PROGRAM;
            }
            case GL11.GL_AMBIENT -> {
                if (!put(light, 4, a, b, c, d)) return;
            }
            case GL11.GL_DIFFUSE -> {
                if (!put(light, 8, a, b, c, d)) return;
            }
            case GL11.GL_SPECULAR -> {
                if (!put(light, 12, a, b, c, d)) return;
                GlState.dirty |= Dirty.PROGRAM;
            }
            case GL11.GL_SPOT_DIRECTION -> {
                float[] m = Matrices.modelview;
                light[19] = m[0] * a + m[4] * b + m[8] * c;
                light[20] = m[1] * a + m[5] * b + m[9] * c;
                light[21] = m[2] * a + m[6] * b + m[10] * c;
            }
            case GL11.GL_CONSTANT_ATTENUATION, GL11.GL_LINEAR_ATTENUATION, GL11.GL_QUADRATIC_ATTENUATION, GL11.GL_SPOT_EXPONENT, GL11.GL_SPOT_CUTOFF -> {
                int at = switch (parameter) {
                    case GL11.GL_SPOT_EXPONENT -> 22;
                    case GL11.GL_SPOT_CUTOFF -> 23;
                    default -> 16 + parameter - GL11.GL_CONSTANT_ATTENUATION;
                };
                if (light[at] == a) return;
                if (a < 0f || parameter == GL11.GL_SPOT_EXPONENT && a > 128f || parameter == GL11.GL_SPOT_CUTOFF && a > 90f && a != 180f) {
                    error(GL11C.GL_INVALID_VALUE);
                    return;
                }
                light[at] = a;
                GlState.dirty |= Dirty.PROGRAM;
            }
            default -> {
                error(GL11C.GL_INVALID_ENUM);
                return;
            }
        }
        GlState.dirty |= Dirty.FIXED;
    }

    public static void glLightf(int light, int name, float value) {
        light(light, name, value, 0f, 0f, 0f);
    }

    public static void glLighti(int light, int name, int value) {
        light(light, name, value, 0f, 0f, 0f);
    }

    public static void nglLightfv(int light, int name, long p) {
        int n = lightSize(name);
        light(light, name, memGetFloat(p), n > 1 ? memGetFloat(p + 4) : 0f, n > 1 ? memGetFloat(p + 8) : 0f, n > 3 ? memGetFloat(p + 12) : 0f);
    }

    public static void nglLightiv(int light, int name, long p) {
        if (name == GL11.GL_AMBIENT || name == GL11.GL_DIFFUSE || name == GL11.GL_SPECULAR) {
            light(light, name, normalized(memGetInt(p)), normalized(memGetInt(p + 4)), normalized(memGetInt(p + 8)), normalized(memGetInt(p + 12)));
            return;
        }
        int n = lightSize(name);
        light(light, name, memGetInt(p), n > 1 ? memGetInt(p + 4) : 0f, n > 1 ? memGetInt(p + 8) : 0f, n > 3 ? memGetInt(p + 12) : 0f);
    }

    static int lightSize(int name) {
        return switch (name) {
            case GL11.GL_AMBIENT, GL11.GL_DIFFUSE, GL11.GL_SPECULAR, GL11.GL_POSITION -> 4;
            case GL11.GL_SPOT_DIRECTION -> 3;
            default -> 1;
        };
    }

    static void lightModel(int name, float a, float b, float c, float d) {
        if (GlLists.recording && GlLists.add(() -> lightModel(name, a, b, c, d))) return;
        boolean on = a != 0f;
        switch (name) {
            case GL11.GL_LIGHT_MODEL_AMBIENT -> {
                if (put(GlState.lightModelAmbient, 0, a, b, c, d)) GlState.dirty |= Dirty.FIXED;
            }
            case GL11.GL_LIGHT_MODEL_TWO_SIDE -> {
                if (GlState.lightModelTwoSide == on) return;
                GlState.lightModelTwoSide = on;
                GlState.dirty |= Dirty.PROGRAM;
            }
            case GL11.GL_LIGHT_MODEL_LOCAL_VIEWER -> {
                if (GlState.lightModelLocalViewer == on) return;
                GlState.lightModelLocalViewer = on;
                GlState.dirty |= Dirty.PROGRAM;
            }
            case GL12.GL_LIGHT_MODEL_COLOR_CONTROL -> {
                on = (int) a == GL12.GL_SEPARATE_SPECULAR_COLOR;
                if (separateSpecular == on) return;
                separateSpecular = on;
                GlState.dirty |= Dirty.PROGRAM;
            }
            default -> error(GL11C.GL_INVALID_ENUM);
        }
    }

    public static void glLightModelf(int name, float value) {
        lightModel(name, value, 0f, 0f, 0f);
    }

    public static void glLightModeli(int name, int value) {
        lightModel(name, value, 0f, 0f, 0f);
    }

    public static void nglLightModelfv(int name, long p) {
        if (name == GL11.GL_LIGHT_MODEL_AMBIENT) lightModel(name, memGetFloat(p), memGetFloat(p + 4), memGetFloat(p + 8), memGetFloat(p + 12));
        else lightModel(name, memGetFloat(p), 0f, 0f, 0f);
    }

    public static void nglLightModeliv(int name, long p) {
        if (name == GL11.GL_LIGHT_MODEL_AMBIENT) {
            lightModel(name, normalized(memGetInt(p)), normalized(memGetInt(p + 4)), normalized(memGetInt(p + 8)), normalized(memGetInt(p + 12)));
        } else {
            lightModel(name, memGetInt(p), 0f, 0f, 0f);
        }
    }

    // shortcut: one material for both faces and GL_BACK is ignored, upgrade when a mod uses two-sided materials.
    static void material(int face, int name, float a, float b, float c, float d) {
        if (GlLists.recording && GlLists.add(() -> material(face, name, a, b, c, d))) return;
        if (face == GL11C.GL_BACK) return;
        float[] material = GlState.material;
        boolean changed = switch (name) {
            case GL11.GL_AMBIENT -> put(material, 0, a, b, c, d);
            case GL11.GL_DIFFUSE -> put(material, 4, a, b, c, d);
            case GL11.GL_AMBIENT_AND_DIFFUSE -> put(material, 0, a, b, c, d) | put(material, 4, a, b, c, d);
            case GL11.GL_SPECULAR -> put(material, 8, a, b, c, d);
            case GL11.GL_EMISSION -> put(material, 12, a, b, c, d);
            case GL11.GL_SHININESS -> {
                if (a < 0f || a > 128f) {
                    error(GL11C.GL_INVALID_VALUE);
                    yield false;
                }
                boolean different = material[16] != a;
                material[16] = a;
                yield different;
            }
            case GL11.GL_COLOR_INDEXES -> false;
            default -> {
                error(GL11C.GL_INVALID_ENUM);
                yield false;
            }
        };
        if (!changed) return;
        // Properties that follow the color cannot be set by hand.
        trackMaterial();
        GlState.dirty |= name == GL11.GL_SPECULAR ? Dirty.FIXED | Dirty.PROGRAM : Dirty.FIXED;
    }

    public static void glMaterialf(int face, int name, float value) {
        material(face, name, value, 0f, 0f, 0f);
    }

    public static void glMateriali(int face, int name, int value) {
        material(face, name, value, 0f, 0f, 0f);
    }

    public static void nglMaterialfv(int face, int name, long p) {
        if (name == GL11.GL_SHININESS) material(face, name, memGetFloat(p), 0f, 0f, 0f);
        else if (name != GL11.GL_COLOR_INDEXES) material(face, name, memGetFloat(p), memGetFloat(p + 4), memGetFloat(p + 8), memGetFloat(p + 12));
    }

    public static void nglMaterialiv(int face, int name, long p) {
        if (name == GL11.GL_SHININESS) material(face, name, memGetInt(p), 0f, 0f, 0f);
        else if (name != GL11.GL_COLOR_INDEXES) {
            material(face, name, normalized(memGetInt(p)), normalized(memGetInt(p + 4)), normalized(memGetInt(p + 8)), normalized(memGetInt(p + 12)));
        }
    }

    public static void glColorMaterial(int face, int mode) {
        if (GlLists.recording && GlLists.add(() -> glColorMaterial(face, mode))) return;
        if (GlState.colorMaterialFace == face && GlState.colorMaterialMode == mode) return;
        GlState.colorMaterialFace = face;
        GlState.colorMaterialMode = mode;
        trackMaterial();
        GlState.dirty |= Dirty.PROGRAM | Dirty.FIXED;
    }

    /** Copies the current color into the material properties that follow it. */
    static void trackMaterial() {
        if (!GlState.colorMaterial || GlState.colorMaterialFace == GL11C.GL_BACK) return;
        float r = GlState.colorR, g = GlState.colorG, b = GlState.colorB, a = GlState.colorA;
        switch (GlState.colorMaterialMode) {
            case GL11.GL_AMBIENT -> put(GlState.material, 0, r, g, b, a);
            case GL11.GL_DIFFUSE -> put(GlState.material, 4, r, g, b, a);
            case GL11.GL_SPECULAR -> put(GlState.material, 8, r, g, b, a);
            case GL11.GL_EMISSION -> put(GlState.material, 12, r, g, b, a);
            default -> {
                put(GlState.material, 0, r, g, b, a);
                put(GlState.material, 4, r, g, b, a);
            }
        }
        // The fixed-function shader takes these from the vertex color, only gl_FrontMaterial reads the block.
        if (GlState.program != null) GlState.dirty |= Dirty.FIXED;
    }

    /** Index into GlState.texEnv, or -1. */
    static int texEnvIndex(int name) {
        return switch (name) {
            case GL11.GL_TEXTURE_ENV_MODE -> 0;
            case GL13.GL_COMBINE_RGB -> 1;
            case GL13.GL_COMBINE_ALPHA -> 2;
            case GL13.GL_SOURCE0_RGB, GL13.GL_SOURCE1_RGB, GL13.GL_SOURCE2_RGB -> 3 + name - GL13.GL_SOURCE0_RGB;
            case GL13.GL_SOURCE0_ALPHA, GL13.GL_SOURCE1_ALPHA, GL13.GL_SOURCE2_ALPHA -> 6 + name - GL13.GL_SOURCE0_ALPHA;
            case GL13.GL_OPERAND0_RGB, GL13.GL_OPERAND1_RGB, GL13.GL_OPERAND2_RGB -> 9 + name - GL13.GL_OPERAND0_RGB;
            case GL13.GL_OPERAND0_ALPHA, GL13.GL_OPERAND1_ALPHA, GL13.GL_OPERAND2_ALPHA -> 12 + name - GL13.GL_OPERAND0_ALPHA;
            case GL13.GL_RGB_SCALE -> 15;
            case GL11.GL_ALPHA_SCALE -> 16;
            default -> -1;
        };
    }

    static void texEnv(int target, int name, float a, float b, float c, float d) {
        if (GlLists.recording && GlLists.add(() -> texEnv(target, name, a, b, c, d))) return;
        int unit = GlState.activeTexture;
        if (target == GL14.GL_TEXTURE_FILTER_CONTROL) {
            texLodBias[unit] = a;
            return;
        }
        if (target == GL20.GL_POINT_SPRITE) {
            int mask = with(coordReplace, 1 << unit, a != 0f);
            if (coordReplace == mask) return;
            coordReplace = mask;
            GlState.dirty |= Dirty.PROGRAM;
            return;
        }
        if (target != GL11.GL_TEXTURE_ENV) {
            error(GL11C.GL_INVALID_ENUM);
            return;
        }
        if (unit >= GlState.FIXED_UNITS) return;
        if (name == GL11.GL_TEXTURE_ENV_COLOR) {
            if (put(GlState.texEnvColor[unit], 0, a, b, c, d)) GlState.dirty |= Dirty.FIXED;
            return;
        }
        int index = texEnvIndex(name);
        if (index < 0) {
            error(GL11C.GL_INVALID_ENUM);
            return;
        }
        int value = (int) a;
        if (GlState.texEnv[unit][index] == value) return;
        GlState.texEnv[unit][index] = value;
        GlState.dirty |= Dirty.PROGRAM | Dirty.FIXED;
    }

    public static void glTexEnvf(int target, int name, float value) {
        texEnv(target, name, value, 0f, 0f, 0f);
    }

    public static void glTexEnvi(int target, int name, int value) {
        texEnv(target, name, value, 0f, 0f, 0f);
    }

    public static void nglTexEnvfv(int target, int name, long p) {
        if (name == GL11.GL_TEXTURE_ENV_COLOR) texEnv(target, name, memGetFloat(p), memGetFloat(p + 4), memGetFloat(p + 8), memGetFloat(p + 12));
        else texEnv(target, name, memGetFloat(p), 0f, 0f, 0f);
    }

    public static void nglTexEnviv(int target, int name, long p) {
        if (name == GL11.GL_TEXTURE_ENV_COLOR) {
            texEnv(target, name, normalized(memGetInt(p)), normalized(memGetInt(p + 4)), normalized(memGetInt(p + 8)), normalized(memGetInt(p + 12)));
        } else {
            texEnv(target, name, memGetInt(p), 0f, 0f, 0f);
        }
    }

    static void texGen(int coordinate, int name, float a, float b, float c, float d) {
        if (GlLists.recording && GlLists.add(() -> texGen(coordinate, name, a, b, c, d))) return;
        int unit = GlState.activeTexture;
        int index = coordinate - GL11.GL_S;
        if (index < 0 || index > 3) {
            error(GL11C.GL_INVALID_ENUM);
            return;
        }
        if (unit >= GlState.FIXED_UNITS) return;
        switch (name) {
            case GL11.GL_TEXTURE_GEN_MODE -> {
                if (GlState.texGenMode[unit][index] == (int) a) return;
                GlState.texGenMode[unit][index] = (int) a;
                GlState.dirty |= Dirty.PROGRAM;
            }
            case GL11.GL_OBJECT_PLANE -> {
                if (put(GlState.texGenPlanes[unit], index * 4, a, b, c, d)) GlState.dirty |= Dirty.FIXED;
            }
            case GL11.GL_EYE_PLANE -> {
                if (toEyePlane(GlState.texGenPlanes[unit], 16 + index * 4, a, b, c, d)) GlState.dirty |= Dirty.FIXED;
            }
            default -> error(GL11C.GL_INVALID_ENUM);
        }
    }

    /** Stores plane * inverse(modelview), true when it changed. */
    private static boolean toEyePlane(float[] target, int at, float a, float b, float c, float d) {
        float[] i = INVERSE;
        if (!Matrices.invert(Matrices.modelview, i)) return put(target, at, a, b, c, d);
        return put(target, at, a * i[0] + b * i[1] + c * i[2] + d * i[3], a * i[4] + b * i[5] + c * i[6] + d * i[7],
                a * i[8] + b * i[9] + c * i[10] + d * i[11], a * i[12] + b * i[13] + c * i[14] + d * i[15]);
    }

    public static void glTexGenf(int coordinate, int name, float value) {
        texGen(coordinate, name, value, 0f, 0f, 0f);
    }

    public static void glTexGeni(int coordinate, int name, int value) {
        texGen(coordinate, name, value, 0f, 0f, 0f);
    }

    public static void glTexGend(int coordinate, int name, double value) {
        texGen(coordinate, name, (float) value, 0f, 0f, 0f);
    }

    public static void nglTexGenfv(int coordinate, int name, long p) {
        if (name == GL11.GL_TEXTURE_GEN_MODE) texGen(coordinate, name, memGetFloat(p), 0f, 0f, 0f);
        else texGen(coordinate, name, memGetFloat(p), memGetFloat(p + 4), memGetFloat(p + 8), memGetFloat(p + 12));
    }

    public static void nglTexGeniv(int coordinate, int name, long p) {
        if (name == GL11.GL_TEXTURE_GEN_MODE) texGen(coordinate, name, memGetInt(p), 0f, 0f, 0f);
        else texGen(coordinate, name, memGetInt(p), memGetInt(p + 4), memGetInt(p + 8), memGetInt(p + 12));
    }

    public static void nglTexGendv(int coordinate, int name, long p) {
        if (name == GL11.GL_TEXTURE_GEN_MODE) texGen(coordinate, name, (float) memGetDouble(p), 0f, 0f, 0f);
        else texGen(coordinate, name, (float) memGetDouble(p), (float) memGetDouble(p + 8), (float) memGetDouble(p + 16), (float) memGetDouble(p + 24));
    }

    public static void nglClipPlane(int plane, long p) {
        clipPlane(plane, (float) memGetDouble(p), (float) memGetDouble(p + 8), (float) memGetDouble(p + 16), (float) memGetDouble(p + 24));
    }

    private static void clipPlane(int plane, float a, float b, float c, float d) {
        if (GlLists.recording && GlLists.add(() -> clipPlane(plane, a, b, c, d))) return;
        int index = plane - GL11.GL_CLIP_PLANE0;
        if (index < 0 || index > 5) error(GL11C.GL_INVALID_ENUM);
        else if (toEyePlane(GlState.clipPlanes[index], 0, a, b, c, d)) GlState.dirty |= Dirty.FIXED;
    }

    // shortcut: stored for glGetPolygonStipple but not drawn, upgrade when a mod uses polygon stipple.
    public static void nglPolygonStipple(long pattern) {
        if (GlState.pixelUnpackBuffer != null) return;
        for (int i = 0; i < 128; i++) polygonStipple[i] = memGetByte(pattern + i);
    }

    public static void glProvokingVertex(int mode) {
        if (GlLists.recording && GlLists.add(() -> glProvokingVertex(mode))) return;
        if (provokingVertex == mode) return;
        provokingVertex = mode;
        GlState.dirty |= Dirty.PROGRAM;
    }

    public static void glPrimitiveRestartIndex(int index) {
        primitiveRestartIndex = index;
    }

    public static void glSampleCoverage(float value, boolean invert) {
        if (GlLists.recording && GlLists.add(() -> glSampleCoverage(value, invert))) return;
        sampleCoverage = clamp(value);
        sampleCoverageInvert = invert;
    }

    public static void glClearAccum(float r, float g, float b, float a) {
        put(clearAccum, 0, r, g, b, a);
    }

    public static void glMinSampleShading(float value) {
    }

    public static void glSampleMaski(int index, int mask) {
    }

    public static void glClampColor(int target, int clamp) {
    }

    public static void glAccum(int op, float value) {
    }

    public static void glClearIndex(float index) {
    }

    public static void glIndexMask(int mask) {
    }

    public static void glActiveStencilFaceEXT(int face) {
    }

    public static void glDepthBoundsEXT(double near, double far) {
    }

    public static void glInitNames() {
    }

    public static void glLoadName(int name) {
    }

    public static void glPushName(int name) {
    }

    public static void glPopName() {
    }

    public static void glPassThrough(float token) {
    }

    public static void nglSelectBuffer(int size, long buffer) {
    }

    public static void nglFeedbackBuffer(int size, int type, long buffer) {
    }

    /** Only GL_RENDER exists, so there are never hits to report. */
    public static int glRenderMode(int mode) {
        return 0;
    }
}
