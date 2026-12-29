package net.nostalgica.celeritas.vulkan.gl;

import static org.lwjgl.system.MemoryUtil.memAddress;
import static org.lwjgl.system.MemoryUtil.memByteBuffer;
import static org.lwjgl.system.MemoryUtil.memGetInt;
import static org.lwjgl.system.MemoryUtil.memPutAddress;
import static org.lwjgl.system.MemoryUtil.memPutByte;
import static org.lwjgl.system.MemoryUtil.memPutDouble;
import static org.lwjgl.system.MemoryUtil.memPutFloat;
import static org.lwjgl.system.MemoryUtil.memPutInt;
import static org.lwjgl.system.MemoryUtil.memPutLong;
import static org.lwjgl.system.MemoryUtil.memUTF8;

import org.lwjgl.opengl.EXTTextureFilterAnisotropic;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL14C;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL21C;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL31C;
import org.lwjgl.opengl.GL32C;
import org.lwjgl.opengl.GL33C;
import org.lwjgl.opengl.GL40C;
import org.lwjgl.opengl.GL42C;
import org.lwjgl.opengl.GL43C;
import org.lwjgl.opengl.NVFogDistance;
import net.nostalgica.celeritas.vulkan.vk.Vk;

/** State queries. */
public final class GlGet {
    public static final String[] EXTENSIONS = {
            "GL_ARB_base_instance", "GL_ARB_buffer_storage", "GL_ARB_compatibility", "GL_ARB_copy_buffer", "GL_ARB_debug_output", "GL_ARB_draw_elements_base_vertex", "GL_ARB_draw_instanced",
            "GL_ARB_fragment_shader", "GL_ARB_framebuffer_object", "GL_ARB_instanced_arrays", "GL_ARB_map_buffer_range", "GL_ARB_multi_draw_indirect",
            "GL_ARB_multitexture", "GL_ARB_occlusion_query", "GL_ARB_occlusion_query2", "GL_ARB_sampler_objects", "GL_ARB_shader_objects", "GL_ARB_sync",
            "GL_ARB_texture_env_combine", "GL_ARB_texture_non_power_of_two", "GL_ARB_texture_storage", "GL_ARB_timer_query", "GL_ARB_uniform_buffer_object",
            "GL_ARB_vertex_array_object", "GL_ARB_vertex_buffer_object", "GL_ARB_vertex_shader", "GL_EXT_blend_func_separate", "GL_EXT_framebuffer_blit",
            "GL_EXT_framebuffer_object", "GL_EXT_texture_filter_anisotropic", "GL_KHR_debug", "GL_NV_fog_distance"};

    private static final double[] VALUES = new double[16];
    /** The values are colors or depths, which become integers by stretching -1..1 over the int range. */
    private static boolean stretched;

    private static long vendor, renderer, version, shadingLanguage, extensions;
    private static final long[] EXTENSION_NAMES = new long[EXTENSIONS.length];

    private GlGet() {
    }

    public static int glGetError() {
        int error = GlState.error;
        GlState.error = 0;
        return error;
    }

    private static long string(String text) {
        return memAddress(memUTF8(text));
    }

    public static long nglGetString(int name) {
        if (version == 0) {
            vendor = string(Vk.vendorName);
            renderer = string(Vk.deviceName);
            version = string("3.3.0 Reveritas " + Vk.driverInfo);
            shadingLanguage = string("3.30");
            extensions = string(String.join(" ", EXTENSIONS));
        }
        return switch (name) {
            case GL11C.GL_VENDOR -> vendor;
            case GL11C.GL_RENDERER -> renderer;
            case GL11C.GL_VERSION -> version;
            case GL20C.GL_SHADING_LANGUAGE_VERSION -> shadingLanguage;
            case GL11C.GL_EXTENSIONS -> extensions;
            default -> {
                GlFixed.error(GL11C.GL_INVALID_ENUM);
                yield 0;
            }
        };
    }

    public static long nglGetStringi(int name, int index) {
        if (name != GL11C.GL_EXTENSIONS) {
            GlFixed.error(GL11C.GL_INVALID_ENUM);
            return 0;
        }
        if (index < 0 || index >= EXTENSIONS.length) {
            GlFixed.error(GL11C.GL_INVALID_VALUE);
            return 0;
        }
        if (EXTENSION_NAMES[index] == 0) EXTENSION_NAMES[index] = string(EXTENSIONS[index]);
        return EXTENSION_NAMES[index];
    }

    public static void nglGetFloatv(int name, long out) {
        float[] matrix = name == GL11.GL_MODELVIEW_MATRIX ? Matrices.modelview : name == GL11.GL_PROJECTION_MATRIX ? Matrices.projection : null;
        if (matrix != null) {
            for (int i = 0; i < 16; i++) memPutFloat(out + i * 4L, matrix[i]);
            return;
        }
        int count = fetch(name);
        for (int i = 0; i < count; i++) memPutFloat(out + i * 4L, (float) VALUES[i]);
    }

    public static void nglGetIntegerv(int name, long out) {
        putInts(fetch(name), out);
    }

    public static void nglGetDoublev(int name, long out) {
        putDoubles(fetch(name), out);
    }

    public static void nglGetBooleanv(int name, long out) {
        putBooleans(fetch(name), out);
    }

    public static void nglGetInteger64v(int name, long out) {
        if (name == GL33C.GL_TIMESTAMP) memPutLong(out, System.nanoTime());
        else putLongs(fetch(name), out);
    }

    public static void nglGetIntegeri_v(int name, int index, long out) {
        putInts(fetch(name, index), out);
    }

    public static void nglGetInteger64i_v(int name, int index, long out) {
        putLongs(fetch(name, index), out);
    }

    public static void nglGetBooleani_v(int name, int index, long out) {
        putBooleans(fetch(name, index), out);
    }

    public static void nglGetFloati_v(int name, int index, long out) {
        int count = fetch(name, index);
        for (int i = 0; i < count; i++) memPutFloat(out + i * 4L, (float) VALUES[i]);
    }

    public static void nglGetDoublei_v(int name, int index, long out) {
        putDoubles(fetch(name, index), out);
    }

    private static long integer(double value) {
        return stretched ? stretch(value) : Math.round(value);
    }

    private static int stretch(double value) {
        return (int) Math.floor((4294967295.0 * value - 1.0) / 2.0 + 0.5);
    }

    private static void putInts(int count, long out) {
        for (int i = 0; i < count; i++) memPutInt(out + i * 4L, (int) integer(VALUES[i]));
    }

    private static void putLongs(int count, long out) {
        for (int i = 0; i < count; i++) memPutLong(out + i * 8L, integer(VALUES[i]));
    }

    private static void putDoubles(int count, long out) {
        for (int i = 0; i < count; i++) memPutDouble(out + i * 8L, VALUES[i]);
    }

    private static void putBooleans(int count, long out) {
        for (int i = 0; i < count; i++) memPutByte(out + i, (byte) (VALUES[i] != 0 ? 1 : 0));
    }

    private static int one(double value) {
        VALUES[0] = value;
        return 1;
    }

    private static int one(boolean value) {
        VALUES[0] = value ? 1 : 0;
        return 1;
    }

    private static int two(double a, double b) {
        VALUES[0] = a;
        VALUES[1] = b;
        return 2;
    }

    private static int four(double a, double b, double c, double d) {
        VALUES[0] = a;
        VALUES[1] = b;
        VALUES[2] = c;
        VALUES[3] = d;
        return 4;
    }

    private static int color(double a, double b, double c, double d) {
        stretched = true;
        return four(a, b, c, d);
    }

    private static int color(float[] values) {
        return color(values[0], values[1], values[2], values[3]);
    }

    private static int unit(double value) {
        stretched = true;
        return one(value);
    }

    private static int matrix(float[] m, boolean transposed) {
        for (int i = 0; i < 16; i++) VALUES[i] = m[transposed ? i >> 2 | (i & 3) << 2 : i];
        return 16;
    }

    private static int name(GlBuffer buffer) {
        return one(buffer == null ? 0 : buffer.name);
    }

    private static int texture(int slot) {
        GlTexture texture = GlState.textures[GlState.activeTexture * GlState.TARGETS + slot];
        return one(texture == null ? 0 : texture.name);
    }

    /** glDrawBuffer value of a fragment output. */
    static int drawBuffer(GlFramebuffer framebuffer, int output) {
        return buffer(framebuffer, output < framebuffer.drawBufferCount ? framebuffer.drawBuffers[output] : -1);
    }

    static int readBuffer() {
        return buffer(GlState.readFramebuffer, GlState.readFramebuffer.readBuffer);
    }

    private static int buffer(GlFramebuffer framebuffer, int attachment) {
        return attachment < 0 ? GL11C.GL_NONE : framebuffer.name == 0 ? GL11C.GL_BACK : GL30C.GL_COLOR_ATTACHMENT0 + attachment;
    }

    private static PixelFormats.Format format(GlTexture texture) {
        return texture == null ? null : texture.format;
    }

    private static int colorBits(int component) {
        GlFramebuffer framebuffer = GlState.drawFramebuffer;
        PixelFormats.Format format = framebuffer.drawBuffers[0] < 0 ? null : format(framebuffer.color[framebuffer.drawBuffers[0]]);
        if (format == null) return one(0);
        return one(switch (component) {
            case 0 -> format.red();
            case 1 -> format.green();
            case 2 -> format.blue();
            default -> format.alpha();
        });
    }

    /** Puts the value of a state variable into VALUES and returns how many there are, 0 after an error. */
    private static int fetch(int name) {
        stretched = false;
        return switch (name) {
            case GL11.GL_MODELVIEW_MATRIX -> matrix(Matrices.modelview, false);
            case GL11.GL_PROJECTION_MATRIX -> matrix(Matrices.projection, false);
            case GL11.GL_TEXTURE_MATRIX -> matrix(Matrices.texture[Math.min(GlState.activeTexture, Matrices.texture.length - 1)], false);
            case GL13.GL_TRANSPOSE_MODELVIEW_MATRIX -> matrix(Matrices.modelview, true);
            case GL13.GL_TRANSPOSE_PROJECTION_MATRIX -> matrix(Matrices.projection, true);
            case GL13.GL_TRANSPOSE_TEXTURE_MATRIX -> matrix(Matrices.texture[Math.min(GlState.activeTexture, Matrices.texture.length - 1)], true);
            case GL11.GL_MATRIX_MODE -> one(Matrices.mode);
            case GL11.GL_MODELVIEW_STACK_DEPTH -> one(Matrices.depth(GL11.GL_MODELVIEW) + 1);
            case GL11.GL_PROJECTION_STACK_DEPTH -> one(Matrices.depth(GL11.GL_PROJECTION) + 1);
            case GL11.GL_TEXTURE_STACK_DEPTH -> one(Matrices.depth(GL11C.GL_TEXTURE) + 1);
            case GL11.GL_MAX_MODELVIEW_STACK_DEPTH, GL11.GL_MAX_PROJECTION_STACK_DEPTH, GL11.GL_MAX_TEXTURE_STACK_DEPTH -> one(Matrices.DEPTH);
            case GL11C.GL_VIEWPORT -> four(GlState.viewportX, GlState.viewportY, GlState.viewportWidth, GlState.viewportHeight);
            case GL11C.GL_SCISSOR_BOX -> four(GlState.scissorX, GlState.scissorY, GlState.scissorWidth, GlState.scissorHeight);
            case GL11C.GL_DEPTH_RANGE -> {
                stretched = true;
                yield two(GlState.depthNear, GlState.depthFar);
            }

            case GL11.GL_CURRENT_COLOR -> color(GlState.colorR, GlState.colorG, GlState.colorB, GlState.colorA);
            case GL11.GL_CURRENT_NORMAL -> {
                stretched = true;
                VALUES[0] = GlState.normalX;
                VALUES[1] = GlState.normalY;
                VALUES[2] = GlState.normalZ;
                yield 3;
            }
            case GL11.GL_CURRENT_TEXTURE_COORDS -> {
                int at = Math.min(GlState.activeTexture, 7) * 4;
                yield four(GlState.texCoord[at], GlState.texCoord[at + 1], GlState.texCoord[at + 2], GlState.texCoord[at + 3]);
            }
            case GL14.GL_CURRENT_SECONDARY_COLOR -> color(GlCurrent.secondaryColor[0], GlCurrent.secondaryColor[1], GlCurrent.secondaryColor[2], 1);
            case GL14.GL_CURRENT_FOG_COORDINATE -> one(GlCurrent.fogCoord);
            case GL11.GL_CURRENT_RASTER_POSITION -> four(GlFramebuffers.rasterX, GlFramebuffers.rasterY, GlFramebuffers.rasterZ, 1);
            case GL11.GL_CURRENT_RASTER_POSITION_VALID -> one(GlFramebuffers.rasterValid);
            case GL11.GL_EDGE_FLAG -> one(GlCurrent.edgeFlag);

            case GL11C.GL_BLEND_SRC, GL14C.GL_BLEND_SRC_RGB -> one(GlState.blendSrcRgb);
            case GL11C.GL_BLEND_DST, GL14C.GL_BLEND_DST_RGB -> one(GlState.blendDstRgb);
            case GL14C.GL_BLEND_SRC_ALPHA -> one(GlState.blendSrcAlpha);
            case GL14C.GL_BLEND_DST_ALPHA -> one(GlState.blendDstAlpha);
            case GL20C.GL_BLEND_EQUATION_RGB -> one(GlState.blendEquationRgb);
            case GL20C.GL_BLEND_EQUATION_ALPHA -> one(GlState.blendEquationAlpha);
            case GL14C.GL_BLEND_COLOR -> color(GlState.blendColor);
            case GL11.GL_ALPHA_TEST_FUNC -> one(GlState.alphaFunc);
            case GL11.GL_ALPHA_TEST_REF -> unit(GlState.alphaRef);
            case GL11C.GL_LOGIC_OP_MODE -> one(GlState.logicOp);
            case GL11C.GL_COLOR_WRITEMASK -> four(GlState.colorMask & 1, GlState.colorMask >> 1 & 1, GlState.colorMask >> 2 & 1, GlState.colorMask >> 3 & 1);
            case GL11C.GL_COLOR_CLEAR_VALUE -> color(GlState.clearColor);
            case GL11.GL_ACCUM_CLEAR_VALUE -> color(GlFixed.clearAccum);
            case GL11C.GL_DEPTH_CLEAR_VALUE -> unit(GlState.clearDepth);
            case GL11C.GL_DEPTH_FUNC -> one(GlState.depthFunc);
            case GL11C.GL_DEPTH_WRITEMASK -> one(GlState.depthMask);
            case GL11C.GL_CULL_FACE_MODE -> one(GlState.cullMode);
            case GL11C.GL_FRONT_FACE -> one(GlState.frontFace);
            case GL11C.GL_POLYGON_MODE -> two(GlState.polygonMode, GlFixed.polygonModeBack);
            case GL11C.GL_POLYGON_OFFSET_FACTOR -> one(GlState.polygonOffsetFactor);
            case GL11C.GL_POLYGON_OFFSET_UNITS -> one(GlState.polygonOffsetUnits);
            case GL11.GL_SHADE_MODEL -> one(GlState.flatShade ? GL11.GL_FLAT : GL11.GL_SMOOTH);
            case GL32C.GL_PROVOKING_VERTEX -> one(GlFixed.provokingVertex);
            case GL11C.GL_LINE_WIDTH -> one(GlState.lineWidth);
            case GL11.GL_LINE_STIPPLE_PATTERN -> one(GlFixed.stipplePattern & 0xFFFF);
            case GL11.GL_LINE_STIPPLE_REPEAT -> one(GlFixed.stippleFactor);
            // Wide lines are drawn as triangles where the device cannot.
            case GL11C.GL_LINE_WIDTH_RANGE, GL12.GL_ALIASED_LINE_WIDTH_RANGE -> two(1, Math.max(Vk.maxLineWidth, 64));
            case GL11C.GL_LINE_WIDTH_GRANULARITY, GL11C.GL_POINT_SIZE_GRANULARITY -> one(0.125);
            case GL11C.GL_POINT_SIZE -> one(GlState.pointSize);
            case GL11C.GL_POINT_SIZE_RANGE, GL12.GL_ALIASED_POINT_SIZE_RANGE -> two(1, Vk.maxPointSize);
            case GL14.GL_POINT_SIZE_MIN -> one(GlFixed.pointParameters[0]);
            case GL14.GL_POINT_SIZE_MAX -> one(GlFixed.pointParameters[1]);
            case GL14C.GL_POINT_FADE_THRESHOLD_SIZE -> one(GlFixed.pointParameters[2]);
            case GL14.GL_POINT_DISTANCE_ATTENUATION -> {
                VALUES[0] = GlFixed.pointParameters[3];
                VALUES[1] = GlFixed.pointParameters[4];
                VALUES[2] = GlFixed.pointParameters[5];
                yield 3;
            }
            case GL20C.GL_POINT_SPRITE_COORD_ORIGIN -> one(GlFixed.pointSpriteOrigin);
            case GL13C.GL_SAMPLE_COVERAGE_VALUE -> one(GlFixed.sampleCoverage);
            case GL13C.GL_SAMPLE_COVERAGE_INVERT -> one(GlFixed.sampleCoverageInvert);

            case GL11C.GL_STENCIL_FUNC -> one(GlState.stencilFunc);
            case GL11C.GL_STENCIL_REF -> one(GlState.stencilRef);
            case GL11C.GL_STENCIL_VALUE_MASK -> one(GlState.stencilMask);
            case GL11C.GL_STENCIL_WRITEMASK -> one(GlState.stencilWriteMask);
            case GL11C.GL_STENCIL_FAIL -> one(GlState.stencilFail);
            case GL11C.GL_STENCIL_PASS_DEPTH_FAIL -> one(GlState.stencilDepthFail);
            case GL11C.GL_STENCIL_PASS_DEPTH_PASS -> one(GlState.stencilPass);
            case GL20C.GL_STENCIL_BACK_FUNC -> one(GlState.stencilBackFunc);
            case GL20C.GL_STENCIL_BACK_REF -> one(GlState.stencilBackRef);
            case GL20C.GL_STENCIL_BACK_VALUE_MASK -> one(GlState.stencilBackMask);
            case GL20C.GL_STENCIL_BACK_WRITEMASK -> one(GlState.stencilBackWriteMask);
            case GL20C.GL_STENCIL_BACK_FAIL -> one(GlState.stencilBackFail);
            case GL20C.GL_STENCIL_BACK_PASS_DEPTH_FAIL -> one(GlState.stencilBackDepthFail);
            case GL20C.GL_STENCIL_BACK_PASS_DEPTH_PASS -> one(GlState.stencilBackPass);
            case GL11C.GL_STENCIL_CLEAR_VALUE -> one(GlState.clearStencil);

            case GL11.GL_FOG_MODE -> one(GlState.fogMode);
            case GL11.GL_FOG_DENSITY -> one(GlState.fogDensity);
            case GL11.GL_FOG_START -> one(GlState.fogStart);
            case GL11.GL_FOG_END -> one(GlState.fogEnd);
            case GL11.GL_FOG_INDEX -> one(0);
            case GL11.GL_FOG_COLOR -> color(GlState.fogColor);
            case GL14.GL_FOG_COORDINATE_SOURCE -> one(GlFixed.fogCoordSource);
            case NVFogDistance.GL_FOG_DISTANCE_MODE_NV -> one(GlState.fogDistanceMode);
            case GL11.GL_FOG_HINT -> one(GlState.fogHint == 0 ? GL11C.GL_DONT_CARE : GlState.fogHint);
            case GL11.GL_PERSPECTIVE_CORRECTION_HINT, GL11.GL_POINT_SMOOTH_HINT, GL11C.GL_LINE_SMOOTH_HINT, GL11C.GL_POLYGON_SMOOTH_HINT,
                    GL14.GL_GENERATE_MIPMAP_HINT, GL20C.GL_FRAGMENT_SHADER_DERIVATIVE_HINT ->
                one(GlFixed.hints[GlFixed.hintIndex(name)]);
            case GL11.GL_LIGHT_MODEL_AMBIENT -> color(GlState.lightModelAmbient);
            case GL11.GL_LIGHT_MODEL_TWO_SIDE -> one(GlState.lightModelTwoSide);
            case GL11.GL_LIGHT_MODEL_LOCAL_VIEWER -> one(GlState.lightModelLocalViewer);
            case GL12.GL_LIGHT_MODEL_COLOR_CONTROL -> one(GlFixed.separateSpecular ? GL12.GL_SEPARATE_SPECULAR_COLOR : GL12.GL_SINGLE_COLOR);
            case GL11.GL_COLOR_MATERIAL_FACE -> one(GlState.colorMaterialFace);
            case GL11.GL_COLOR_MATERIAL_PARAMETER -> one(GlState.colorMaterialMode);
            case GL11.GL_LIST_BASE -> one(GlLists.listBase);
            case GL11.GL_LIST_INDEX -> one(GlLists.name);
            case GL11.GL_LIST_MODE -> one(!GlLists.recording ? 0 : GlLists.compileOnly ? GL11.GL_COMPILE : GL11.GL_COMPILE_AND_EXECUTE);
            case GL11.GL_MAX_LIST_NESTING -> one(64);
            case GL11.GL_ATTRIB_STACK_DEPTH -> one(GlAttribs.depth);
            case GL11.GL_CLIENT_ATTRIB_STACK_DEPTH -> one(GlAttribs.clientDepth);
            case GL11.GL_MAX_ATTRIB_STACK_DEPTH, GL11.GL_MAX_CLIENT_ATTRIB_STACK_DEPTH -> one(GlAttribs.DEPTH);
            case GL11.GL_RENDER_MODE -> one(GL11.GL_RENDER);
            case GL11.GL_RGBA_MODE, GL11C.GL_DOUBLEBUFFER -> one(1);
            case GL11.GL_INDEX_MODE, GL11C.GL_STEREO, GL11.GL_AUX_BUFFERS, GL11.GL_NAME_STACK_DEPTH -> one(0);
            case GL11.GL_MAX_NAME_STACK_DEPTH -> one(64);

            case GL13C.GL_ACTIVE_TEXTURE -> one(GL13C.GL_TEXTURE0 + GlState.activeTexture);
            case GL13.GL_CLIENT_ACTIVE_TEXTURE -> one(GL13C.GL_TEXTURE0 + GlState.clientActiveTexture);
            case GL11C.GL_TEXTURE_BINDING_2D -> texture(GlState.T_2D);
            case GL11C.GL_TEXTURE_BINDING_1D -> texture(GlState.T_1D);
            case GL12C.GL_TEXTURE_BINDING_3D -> texture(GlState.T_3D);
            case GL13C.GL_TEXTURE_BINDING_CUBE_MAP -> texture(GlState.T_CUBE);
            case GL30C.GL_TEXTURE_BINDING_2D_ARRAY -> texture(GlState.T_2D_ARRAY);
            case GL31C.GL_TEXTURE_BINDING_BUFFER -> texture(GlState.T_BUFFER);
            case GL31C.GL_TEXTURE_BINDING_RECTANGLE -> texture(GlState.T_RECT);
            case GL33C.GL_SAMPLER_BINDING -> one(GlState.samplers[GlState.activeTexture] == null ? 0 : GlState.samplers[GlState.activeTexture].name);
            case GL20C.GL_CURRENT_PROGRAM -> one(GlState.program == null ? 0 : GlState.program.name);
            case GL30C.GL_VERTEX_ARRAY_BINDING -> one(GlState.vertexArray.name);
            case GL15C.GL_ARRAY_BUFFER_BINDING -> name(GlState.arrayBuffer);
            case GL15C.GL_ELEMENT_ARRAY_BUFFER_BINDING -> name(GlState.vertexArray.elementBuffer);
            case GL21C.GL_PIXEL_PACK_BUFFER_BINDING -> name(GlState.pixelPackBuffer);
            case GL21C.GL_PIXEL_UNPACK_BUFFER_BINDING -> name(GlState.pixelUnpackBuffer);
            case GL31C.GL_COPY_READ_BUFFER -> name(GlState.copyReadBuffer);
            case GL31C.GL_COPY_WRITE_BUFFER -> name(GlState.copyWriteBuffer);
            case GL31C.GL_UNIFORM_BUFFER_BINDING -> name(GlState.uniformBuffer);
            case GL31C.GL_TEXTURE_BUFFER -> name(GlState.textureBuffer);
            case GL40C.GL_DRAW_INDIRECT_BUFFER_BINDING -> name(GlState.drawIndirectBuffer);
            case GL43C.GL_SHADER_STORAGE_BUFFER_BINDING -> name(GlState.storageBuffer);
            case GL15.GL_VERTEX_ARRAY_BUFFER_BINDING -> name(GlState.vertexArray.buffer[Attr.VERTEX]);
            case GL15.GL_NORMAL_ARRAY_BUFFER_BINDING -> name(GlState.vertexArray.buffer[Attr.NORMAL]);
            case GL15.GL_COLOR_ARRAY_BUFFER_BINDING -> name(GlState.vertexArray.buffer[Attr.COLOR]);
            case GL15.GL_TEXTURE_COORD_ARRAY_BUFFER_BINDING -> name(GlState.vertexArray.buffer[Attr.TEXCOORD0 + GlState.clientActiveTexture]);
            case GL11.GL_VERTEX_ARRAY_SIZE -> array(GlState.vertexArray.size, Attr.VERTEX, 4);
            case GL11.GL_VERTEX_ARRAY_TYPE -> array(GlState.vertexArray.type, Attr.VERTEX, GL11C.GL_FLOAT);
            case GL11.GL_VERTEX_ARRAY_STRIDE -> array(GlState.vertexArray.stride, Attr.VERTEX, 0);
            case GL11.GL_NORMAL_ARRAY_TYPE -> array(GlState.vertexArray.type, Attr.NORMAL, GL11C.GL_FLOAT);
            case GL11.GL_NORMAL_ARRAY_STRIDE -> array(GlState.vertexArray.stride, Attr.NORMAL, 0);
            case GL11.GL_COLOR_ARRAY_SIZE -> array(GlState.vertexArray.size, Attr.COLOR, 4);
            case GL11.GL_COLOR_ARRAY_TYPE -> array(GlState.vertexArray.type, Attr.COLOR, GL11C.GL_FLOAT);
            case GL11.GL_COLOR_ARRAY_STRIDE -> array(GlState.vertexArray.stride, Attr.COLOR, 0);
            case GL11.GL_TEXTURE_COORD_ARRAY_SIZE -> array(GlState.vertexArray.size, Attr.TEXCOORD0 + GlState.clientActiveTexture, 4);
            case GL11.GL_TEXTURE_COORD_ARRAY_TYPE -> array(GlState.vertexArray.type, Attr.TEXCOORD0 + GlState.clientActiveTexture, GL11C.GL_FLOAT);
            case GL11.GL_TEXTURE_COORD_ARRAY_STRIDE -> array(GlState.vertexArray.stride, Attr.TEXCOORD0 + GlState.clientActiveTexture, 0);
            case GL30C.GL_DRAW_FRAMEBUFFER_BINDING -> one(GlState.drawFramebuffer.name);
            case GL30C.GL_READ_FRAMEBUFFER_BINDING -> one(GlState.readFramebuffer.name);
            case GL30C.GL_RENDERBUFFER_BINDING -> one(GlFramebuffers.renderbuffer == null ? 0 : GlFramebuffers.renderbuffer.name);
            case GL11C.GL_DRAW_BUFFER -> one(drawBuffer(GlState.drawFramebuffer, 0));
            case GL11C.GL_READ_BUFFER -> one(readBuffer());
            case GL11.GL_RED_BITS -> colorBits(0);
            case GL11.GL_GREEN_BITS -> colorBits(1);
            case GL11.GL_BLUE_BITS -> colorBits(2);
            case GL11.GL_ALPHA_BITS -> colorBits(3);
            case GL11.GL_DEPTH_BITS -> {
                PixelFormats.Format format = format(GlState.drawFramebuffer.depth);
                yield one(format == null ? 0 : format.depthBits());
            }
            case GL11.GL_STENCIL_BITS -> {
                PixelFormats.Format format = format(GlState.drawFramebuffer.stencil);
                yield one(format == null ? 0 : format.stencilBits());
            }
            case GL11.GL_ACCUM_RED_BITS, GL11.GL_ACCUM_GREEN_BITS, GL11.GL_ACCUM_BLUE_BITS, GL11.GL_ACCUM_ALPHA_BITS, GL11.GL_INDEX_BITS,
                    GL13C.GL_SAMPLES, GL13C.GL_SAMPLE_BUFFERS ->
                one(0);

            case GL11C.GL_MAX_TEXTURE_SIZE, GL13C.GL_MAX_CUBE_MAP_TEXTURE_SIZE, GL30C.GL_MAX_RENDERBUFFER_SIZE, GL31C.GL_MAX_RECTANGLE_TEXTURE_SIZE,
                    GL43C.GL_MAX_FRAMEBUFFER_WIDTH, GL43C.GL_MAX_FRAMEBUFFER_HEIGHT ->
                one(Vk.maxTextureSize);
            case GL11C.GL_MAX_VIEWPORT_DIMS -> two(Vk.maxTextureSize, Vk.maxTextureSize);
            case GL12C.GL_MAX_3D_TEXTURE_SIZE, GL30C.GL_MAX_ARRAY_TEXTURE_LAYERS -> one(2048);
            case GL31C.GL_MAX_TEXTURE_BUFFER_SIZE -> one(1 << 26);
            case EXTTextureFilterAnisotropic.GL_MAX_TEXTURE_MAX_ANISOTROPY_EXT -> one(Math.max(Vk.maxAnisotropy, 1));
            case GL14C.GL_MAX_TEXTURE_LOD_BIAS -> one(15);
            case GL13.GL_MAX_TEXTURE_UNITS -> one(GlState.FIXED_UNITS);
            case GL20.GL_MAX_TEXTURE_COORDS -> one(8);
            case GL20C.GL_MAX_TEXTURE_IMAGE_UNITS, GL20C.GL_MAX_VERTEX_TEXTURE_IMAGE_UNITS, GL32C.GL_MAX_GEOMETRY_TEXTURE_IMAGE_UNITS -> one(16);
            case GL20C.GL_MAX_COMBINED_TEXTURE_IMAGE_UNITS -> one(GlState.UNITS);
            case GL20C.GL_MAX_VERTEX_ATTRIBS -> one(16);
            case GL20C.GL_MAX_VERTEX_UNIFORM_COMPONENTS, GL20C.GL_MAX_FRAGMENT_UNIFORM_COMPONENTS, GL32C.GL_MAX_GEOMETRY_UNIFORM_COMPONENTS -> one(4096);
            case GL20.GL_MAX_VARYING_FLOATS, GL32C.GL_MAX_VERTEX_OUTPUT_COMPONENTS, GL32C.GL_MAX_FRAGMENT_INPUT_COMPONENTS -> one(64);
            case GL20C.GL_MAX_DRAW_BUFFERS, GL30C.GL_MAX_COLOR_ATTACHMENTS -> one(Math.min(Vk.maxColorAttachments, GlFramebuffer.MAX_COLOR));
            case GL11.GL_MAX_LIGHTS -> one(8);
            case GL11.GL_MAX_CLIP_PLANES -> one(6);
            case GL30C.GL_MAX_SAMPLES, GL32C.GL_MAX_COLOR_TEXTURE_SAMPLES, GL32C.GL_MAX_DEPTH_TEXTURE_SAMPLES, GL32C.GL_MAX_INTEGER_SAMPLES -> one(1);
            case GL12C.GL_MAX_ELEMENTS_VERTICES, GL12C.GL_MAX_ELEMENTS_INDICES -> one(1 << 20);
            case GL11C.GL_SUBPIXEL_BITS -> one(8);
            case GL31C.GL_MAX_UNIFORM_BUFFER_BINDINGS -> one(GlState.uniformBuffers.length);
            case GL31C.GL_MAX_VERTEX_UNIFORM_BLOCKS, GL31C.GL_MAX_FRAGMENT_UNIFORM_BLOCKS -> one(12);
            case GL31C.GL_MAX_COMBINED_UNIFORM_BLOCKS -> one(24);
            case GL31C.GL_MAX_UNIFORM_BLOCK_SIZE -> one(65536);
            case GL31C.GL_UNIFORM_BUFFER_OFFSET_ALIGNMENT -> one(Vk.minUniformAlignment);
            case GL43C.GL_MAX_SHADER_STORAGE_BUFFER_BINDINGS -> one(GlState.storageBuffers.length);
            case GL43C.GL_SHADER_STORAGE_BUFFER_OFFSET_ALIGNMENT -> one(Vk.minStorageAlignment);
            case GL32C.GL_MAX_SERVER_WAIT_TIMEOUT -> one(Integer.MAX_VALUE);
            case GL40C.GL_PATCH_VERTICES -> one(3);
            case GL42C.GL_MIN_MAP_BUFFER_ALIGNMENT -> one(64);
            case GL30C.GL_MAJOR_VERSION, GL30C.GL_MINOR_VERSION -> one(3);
            case GL30C.GL_NUM_EXTENSIONS -> one(EXTENSIONS.length);
            case GL30C.GL_CONTEXT_FLAGS -> one(0);
            case GL32C.GL_CONTEXT_PROFILE_MASK -> one(GL32C.GL_CONTEXT_COMPATIBILITY_PROFILE_BIT);
            case GL43C.GL_MAX_LABEL_LENGTH -> one(256);
            case GL43C.GL_MAX_DEBUG_MESSAGE_LENGTH -> one(4096);
            case GL43C.GL_MAX_DEBUG_LOGGED_MESSAGES, GL43C.GL_MAX_DEBUG_GROUP_STACK_DEPTH -> one(64);
            case GL43C.GL_DEBUG_LOGGED_MESSAGES, GL43C.GL_DEBUG_GROUP_STACK_DEPTH -> one(name == GL43C.GL_DEBUG_GROUP_STACK_DEPTH ? 1 : 0);
            case GL20C.GL_SHADING_LANGUAGE_VERSION, GL13C.GL_NUM_COMPRESSED_TEXTURE_FORMATS -> one(0);
            case GL13C.GL_COMPRESSED_TEXTURE_FORMATS -> 0;
            case GL31C.GL_PRIMITIVE_RESTART_INDEX -> one(GlFixed.primitiveRestartIndex);
            case GL30.GL_CLAMP_VERTEX_COLOR, GL30.GL_CLAMP_FRAGMENT_COLOR, GL30C.GL_CLAMP_READ_COLOR -> one(GL30C.GL_FIXED_ONLY);
            case GL11.GL_ZOOM_X, GL11.GL_ZOOM_Y, GL11.GL_RED_SCALE, GL11.GL_GREEN_SCALE, GL11.GL_BLUE_SCALE, GL11.GL_ALPHA_SCALE, GL11.GL_DEPTH_SCALE -> one(1);
            case GL11.GL_RED_BIAS, GL11.GL_GREEN_BIAS, GL11.GL_BLUE_BIAS, GL11.GL_ALPHA_BIAS, GL11.GL_DEPTH_BIAS, GL11.GL_MAP_COLOR, GL11.GL_MAP_STENCIL,
                    GL11.GL_INDEX_SHIFT, GL11.GL_INDEX_OFFSET ->
                one(0);
            default -> {
                int store = PixelTransfer.storeIndex(name);
                if (store >= 0) yield one(PixelTransfer.STORE[store]);
                int output = name - GL20C.GL_DRAW_BUFFER0;
                if (output >= 0 && output < GlFramebuffer.MAX_COLOR) yield one(drawBuffer(GlState.drawFramebuffer, output));
                int before = GlState.error;
                GlState.error = 0;
                boolean on = GlFixed.glIsEnabled(name);
                boolean known = GlState.error == 0;
                GlState.error = before;
                if (known) yield one(on);
                GlFixed.error(GL11C.GL_INVALID_ENUM);
                yield 0;
            }
        };
    }

    private static int array(int[] values, int source, int initial) {
        return one(values[source] == 0 ? initial : values[source]);
    }

    private static int fetch(int name, int index) {
        GlBuffer[] buffers;
        long[] ranges = null;
        switch (name) {
            case GL31C.GL_UNIFORM_BUFFER_BINDING -> buffers = GlState.uniformBuffers;
            case GL31C.GL_UNIFORM_BUFFER_START -> {
                buffers = GlState.uniformBuffers;
                ranges = GlState.uniformOffsets;
            }
            case GL31C.GL_UNIFORM_BUFFER_SIZE -> {
                buffers = GlState.uniformBuffers;
                ranges = GlState.uniformSizes;
            }
            case GL43C.GL_SHADER_STORAGE_BUFFER_BINDING -> buffers = GlState.storageBuffers;
            case GL43C.GL_SHADER_STORAGE_BUFFER_START -> {
                buffers = GlState.storageBuffers;
                ranges = GlState.storageOffsets;
            }
            case GL43C.GL_SHADER_STORAGE_BUFFER_SIZE -> {
                buffers = GlState.storageBuffers;
                ranges = GlState.storageSizes;
            }
            default -> {
                return fetch(name);
            }
        }
        stretched = false;
        if (index < 0 || index >= buffers.length) {
            GlFixed.error(GL11C.GL_INVALID_VALUE);
            return 0;
        }
        return ranges == null ? name(buffers[index]) : one((double) ranges[index]);
    }

    private static void put(float[] from, int at, int count, long out, boolean ints, boolean color) {
        for (int i = 0; i < count; i++) {
            float value = from[at + i];
            if (!ints) memPutFloat(out + i * 4L, value);
            else memPutInt(out + i * 4L, color ? stretch(value) : Math.round(value));
        }
    }

    private static void light(int light, int name, long out, boolean ints) {
        int index = light - GL11.GL_LIGHT0;
        int at = switch (name) {
            case GL11.GL_POSITION -> 0;
            case GL11.GL_AMBIENT -> 4;
            case GL11.GL_DIFFUSE -> 8;
            case GL11.GL_SPECULAR -> 12;
            case GL11.GL_CONSTANT_ATTENUATION -> 16;
            case GL11.GL_LINEAR_ATTENUATION -> 17;
            case GL11.GL_QUADRATIC_ATTENUATION -> 18;
            case GL11.GL_SPOT_DIRECTION -> 19;
            case GL11.GL_SPOT_EXPONENT -> 22;
            case GL11.GL_SPOT_CUTOFF -> 23;
            default -> -1;
        };
        if (at < 0 || index < 0 || index > 7) GlFixed.error(GL11C.GL_INVALID_ENUM);
        else put(GlState.lights[index], at, GlFixed.lightSize(name), out, ints, at >= 4 && at < 16);
    }

    public static void nglGetLightfv(int light, int name, long out) {
        light(light, name, out, false);
    }

    public static void nglGetLightiv(int light, int name, long out) {
        light(light, name, out, true);
    }

    private static void material(int name, long out, boolean ints) {
        int at = switch (name) {
            case GL11.GL_AMBIENT -> 0;
            case GL11.GL_DIFFUSE -> 4;
            case GL11.GL_SPECULAR -> 8;
            case GL11.GL_EMISSION -> 12;
            case GL11.GL_SHININESS -> 16;
            default -> -1;
        };
        if (at < 0) GlFixed.error(GL11C.GL_INVALID_ENUM);
        else put(GlState.material, at, at == 16 ? 1 : 4, out, ints, at < 16);
    }

    public static void nglGetMaterialfv(int face, int name, long out) {
        material(name, out, false);
    }

    public static void nglGetMaterialiv(int face, int name, long out) {
        material(name, out, true);
    }

    private static void texEnv(int target, int name, long out, boolean ints) {
        int unit = GlState.activeTexture;
        int index = GlFixed.texEnvIndex(name);
        float value;
        if (target == GL20.GL_POINT_SPRITE && name == GL20.GL_COORD_REPLACE) value = GlFixed.coordReplace >> unit & 1;
        else if (target == GL14.GL_TEXTURE_FILTER_CONTROL && name == GL14C.GL_TEXTURE_LOD_BIAS) value = GlFixed.texLodBias[unit];
        else if (target != GL11.GL_TEXTURE_ENV || unit >= GlState.FIXED_UNITS || index < 0 && name != GL11.GL_TEXTURE_ENV_COLOR) {
            GlFixed.error(GL11C.GL_INVALID_ENUM);
            return;
        } else if (name == GL11.GL_TEXTURE_ENV_COLOR) {
            put(GlState.texEnvColor[unit], 0, 4, out, ints, true);
            return;
        } else value = GlState.texEnv[unit][index];
        if (ints) memPutInt(out, Math.round(value));
        else memPutFloat(out, value);
    }

    public static void nglGetTexEnvfv(int target, int name, long out) {
        texEnv(target, name, out, false);
    }

    public static void nglGetTexEnviv(int target, int name, long out) {
        texEnv(target, name, out, true);
    }

    /** Fills VALUES like {@link #fetch(int)}. */
    private static int texGen(int coordinate, int name) {
        int unit = GlState.activeTexture, c = coordinate - GL11.GL_S;
        stretched = false;
        if (c < 0 || c > 3 || unit >= GlState.FIXED_UNITS) {
            GlFixed.error(GL11C.GL_INVALID_ENUM);
            return 0;
        }
        if (name == GL11.GL_TEXTURE_GEN_MODE) return one(GlState.texGenMode[unit][c]);
        if (name != GL11.GL_OBJECT_PLANE && name != GL11.GL_EYE_PLANE) {
            GlFixed.error(GL11C.GL_INVALID_ENUM);
            return 0;
        }
        float[] planes = GlState.texGenPlanes[unit];
        int at = c * 4 + (name == GL11.GL_EYE_PLANE ? 16 : 0);
        return four(planes[at], planes[at + 1], planes[at + 2], planes[at + 3]);
    }

    public static void nglGetTexGenfv(int coordinate, int name, long out) {
        int count = texGen(coordinate, name);
        for (int i = 0; i < count; i++) memPutFloat(out + i * 4L, (float) VALUES[i]);
    }

    public static void nglGetTexGeniv(int coordinate, int name, long out) {
        putInts(texGen(coordinate, name), out);
    }

    public static void nglGetTexGendv(int coordinate, int name, long out) {
        putDoubles(texGen(coordinate, name), out);
    }

    public static void nglGetClipPlane(int plane, long out) {
        int index = plane - GL11.GL_CLIP_PLANE0;
        if (index < 0 || index > 5) {
            GlFixed.error(GL11C.GL_INVALID_ENUM);
            return;
        }
        for (int i = 0; i < 4; i++) memPutDouble(out + i * 8L, GlState.clipPlanes[index][i]);
    }

    public static void nglGetPolygonStipple(long out) {
        memByteBuffer(out, 128).put(GlFixed.polygonStipple);
    }

    public static void nglGetPointerv(int name, long out) {
        memPutAddress(out, GlArrays.clientPointer(name));
    }

    public static void nglGetVertexAttribdv(int index, int name, long out) {
        if (name != GL20C.GL_CURRENT_VERTEX_ATTRIB) {
            GlArrays.nglGetVertexAttribiv(index, name, out);
            memPutDouble(out, memGetInt(out));
        } else if (index >= 0 && index < 16) {
            for (int i = 0; i < 4; i++) memPutDouble(out + i * 8L, GlState.genericAttribs[index * 4 + i]);
        } else {
            GlFixed.error(GL11C.GL_INVALID_VALUE);
        }
    }

    public static void nglGetVertexAttribIiv(int index, int name, long out) {
        GlArrays.nglGetVertexAttribiv(index, name, out);
    }

    public static void nglGetVertexAttribIuiv(int index, int name, long out) {
        GlArrays.nglGetVertexAttribiv(index, name, out);
    }

    public static void nglGetMultisamplefv(int name, int index, long out) {
        memPutFloat(out, 0.5f);
        memPutFloat(out + 4, 0.5f);
    }
}
