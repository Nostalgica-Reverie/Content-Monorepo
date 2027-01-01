package net.nostalgica.reveritas.vulkan.gl;

import java.util.Arrays;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL14C;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL32C;

public final class GlAttribs {
    static final int DEPTH = 16;

    static final int[] CAPS = {
            GL11C.GL_BLEND, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_ALPHA_TEST, GL11.GL_COLOR_BUFFER_BIT, GL11C.GL_COLOR_LOGIC_OP, GL11.GL_COLOR_BUFFER_BIT,
            GL11C.GL_DEPTH_TEST, GL11.GL_DEPTH_BUFFER_BIT, GL11C.GL_STENCIL_TEST, GL11.GL_STENCIL_BUFFER_BIT, GL11C.GL_SCISSOR_TEST, GL11.GL_SCISSOR_BIT,
            GL11C.GL_CULL_FACE, GL11.GL_POLYGON_BIT, GL11C.GL_POLYGON_OFFSET_FILL, GL11.GL_POLYGON_BIT, GL11C.GL_POLYGON_OFFSET_LINE, GL11.GL_POLYGON_BIT,
            GL11.GL_LIGHTING, GL11.GL_LIGHTING_BIT, GL11.GL_COLOR_MATERIAL, GL11.GL_LIGHTING_BIT, GL11.GL_FOG, GL11.GL_FOG_BIT, GL14.GL_COLOR_SUM, GL11.GL_FOG_BIT,
            GL11.GL_NORMALIZE, GL11.GL_TRANSFORM_BIT, GL12.GL_RESCALE_NORMAL, GL11.GL_TRANSFORM_BIT,
            GL11C.GL_LINE_SMOOTH, GL11.GL_LINE_BIT, GL11.GL_LINE_STIPPLE, GL11.GL_LINE_BIT,
            GL11.GL_POINT_SMOOTH, GL11.GL_POINT_BIT, GL20.GL_POINT_SPRITE, GL11.GL_POINT_BIT, GL20C.GL_VERTEX_PROGRAM_POINT_SIZE, GL11.GL_POINT_BIT,
            GL11.GL_LIGHT0, GL11.GL_LIGHTING_BIT, GL11.GL_LIGHT1, GL11.GL_LIGHTING_BIT, GL11.GL_LIGHT2, GL11.GL_LIGHTING_BIT, GL11.GL_LIGHT3, GL11.GL_LIGHTING_BIT,
            GL11.GL_LIGHT4, GL11.GL_LIGHTING_BIT, GL11.GL_LIGHT5, GL11.GL_LIGHTING_BIT, GL11.GL_LIGHT6, GL11.GL_LIGHTING_BIT, GL11.GL_LIGHT7, GL11.GL_LIGHTING_BIT,
            GL11.GL_CLIP_PLANE0, GL11.GL_TRANSFORM_BIT, GL11.GL_CLIP_PLANE1, GL11.GL_TRANSFORM_BIT, GL11.GL_CLIP_PLANE2, GL11.GL_TRANSFORM_BIT,
            GL11.GL_CLIP_PLANE3, GL11.GL_TRANSFORM_BIT, GL11.GL_CLIP_PLANE4, GL11.GL_TRANSFORM_BIT, GL11.GL_CLIP_PLANE5, GL11.GL_TRANSFORM_BIT,
            GL11C.GL_DITHER, GL11.GL_COLOR_BUFFER_BIT, GL13C.GL_MULTISAMPLE, GL13.GL_MULTISAMPLE_BIT, GL11C.GL_POLYGON_SMOOTH, GL11.GL_POLYGON_BIT,
            GL11.GL_POLYGON_STIPPLE, GL11.GL_POLYGON_BIT, GL11C.GL_POLYGON_OFFSET_POINT, GL11.GL_POLYGON_BIT,
            GL13C.GL_SAMPLE_ALPHA_TO_COVERAGE, GL13.GL_MULTISAMPLE_BIT, GL13C.GL_SAMPLE_ALPHA_TO_ONE, GL13.GL_MULTISAMPLE_BIT,
            GL13C.GL_SAMPLE_COVERAGE, GL13.GL_MULTISAMPLE_BIT, GL32C.GL_DEPTH_CLAMP, GL11.GL_TRANSFORM_BIT | GL11.GL_VIEWPORT_BIT,
            GL30C.GL_FRAMEBUFFER_SRGB, GL11.GL_COLOR_BUFFER_BIT, 0, 0, 0, 0, 0, 0, 0, 0,
            GL20.GL_VERTEX_PROGRAM_TWO_SIDE, GL11.GL_LIGHTING_BIT, GL11.GL_AUTO_NORMAL, GL11.GL_EVAL_BIT, GL11.GL_INDEX_LOGIC_OP, GL11.GL_COLOR_BUFFER_BIT};
    private static final int SWITCH_GROUPS;

    static {
        int groups = GL11.GL_ENABLE_BIT;
        for (int i = 1; i < CAPS.length; i += 2) groups |= CAPS[i];
        SWITCH_GROUPS = groups;
    }

    private static final Entry[] STACK = new Entry[DEPTH];
    private static final Client[] CLIENT_STACK = new Client[DEPTH];
    static int depth, clientDepth;

    static {
        for (int i = 0; i < DEPTH; i++) {
            STACK[i] = new Entry();
            CLIENT_STACK[i] = new Client();
        }
    }

    private GlAttribs() {
    }

    public static void glPushAttrib(int mask) {
        if (GlLists.recording && GlLists.add(() -> glPushAttrib(mask))) return;
        if (depth == DEPTH) GlFixed.error(GL11.GL_STACK_OVERFLOW);
        else STACK[depth++].save(mask);
    }

    public static void glPopAttrib() {
        if (GlLists.recording && GlLists.add(GlAttribs::glPopAttrib)) return;
        if (depth == 0) GlFixed.error(GL11.GL_STACK_UNDERFLOW);
        else STACK[--depth].restore();
    }

    public static void glPushClientAttrib(int mask) {
        if (clientDepth == DEPTH) GlFixed.error(GL11.GL_STACK_OVERFLOW);
        else CLIENT_STACK[clientDepth++].save(mask);
    }

    public static void glPopClientAttrib() {
        if (clientDepth == 0) GlFixed.error(GL11.GL_STACK_UNDERFLOW);
        else CLIENT_STACK[--clientDepth].restore();
    }

    private static boolean restore(float[] saved, float[] target, int dirty) {
        if (Arrays.equals(saved, target)) return false;
        System.arraycopy(saved, 0, target, 0, target.length);
        GlState.dirty |= dirty;
        return true;
    }

    private static final class Entry {
        private int mask;
        private long switches;
        private int lightsVersion = -1, attributesVersion = -1;
        private final int[] ints = new int[128];
        private final float[] floats = new float[64];
        private int at, floatAt;
        private GlFramebuffer drawFramebuffer, readFramebuffer;

        private final float[] texCoord = new float[GlState.texCoord.length], generic = new float[GlState.genericAttribs.length];
        private final float[][] lights = new float[8][24], clipPlanes = new float[6][4];
        private final float[] material = new float[GlState.material.length], pointParameters = new float[6];
        private final byte[] stipple = new byte[128];

        private final int[] textureEnabled = new int[GlState.UNITS], texGenEnabled = new int[GlState.FIXED_UNITS];
        private final GlTexture[] textures = new GlTexture[GlState.textures.length];
        private final GlTexture[] parameters = new GlTexture[GlState.textures.length];
        private final GlSampler[] samplers = new GlSampler[GlState.UNITS];
        private final int[][] texEnv = new int[GlState.FIXED_UNITS][17], texGenMode = new int[GlState.FIXED_UNITS][4];
        private final float[][] texEnvColor = new float[GlState.FIXED_UNITS][4], texGenPlanes = new float[GlState.FIXED_UNITS][32];
        private final float[] texLodBias = new float[GlState.UNITS];

        private boolean has(int bit) {
            return (mask & bit) != 0;
        }

        private void put(int value) {
            ints[at++] = value;
        }

        private void put(boolean value) {
            ints[at++] = value ? 1 : 0;
        }

        private void put(float value) {
            floats[floatAt++] = value;
        }

        private void put(float[] values, int count) {
            System.arraycopy(values, 0, floats, floatAt, count);
            floatAt += count;
        }

        private int i() {
            return ints[at++];
        }

        private boolean b() {
            return ints[at++] != 0;
        }

        private float f() {
            return floats[floatAt++];
        }

        void save(int groups) {
            mask = groups;
            at = floatAt = 0;
            if (has(SWITCH_GROUPS)) switches = GlFixed.switches();
            if (has(GL11.GL_CURRENT_BIT)) {
                put(GlState.colorR);
                put(GlState.colorG);
                put(GlState.colorB);
                put(GlState.colorA);
                put(GlState.normalX);
                put(GlState.normalY);
                put(GlState.normalZ);
                put(GlCurrent.secondaryColor, 3);
                put(GlCurrent.fogCoord);
                put(GlFramebuffers.rasterX);
                put(GlFramebuffers.rasterY);
                put(GlFramebuffers.rasterZ);
                put(GlFramebuffers.rasterValid);
                put(GlCurrent.edgeFlag);
                if (attributesVersion != GlState.attributesVersion) {
                    attributesVersion = GlState.attributesVersion;
                    System.arraycopy(GlState.texCoord, 0, texCoord, 0, texCoord.length);
                    System.arraycopy(GlState.genericAttribs, 0, generic, 0, generic.length);
                }
            }
            if (has(GL11.GL_POINT_BIT)) {
                put(GlState.pointSize);
                System.arraycopy(GlFixed.pointParameters, 0, pointParameters, 0, 6);
                put(GlFixed.pointSpriteOrigin);
                put(GlFixed.coordReplace);
            }
            if (has(GL11.GL_LINE_BIT)) {
                put(GlState.lineWidth);
                put(GlFixed.stippleFactor);
                put(GlFixed.stipplePattern);
            }
            if (has(GL11.GL_POLYGON_BIT)) {
                put(GlState.cullMode);
                put(GlState.frontFace);
                put(GlState.polygonMode);
                put(GlFixed.polygonModeBack);
                put(GlState.polygonOffsetFactor);
                put(GlState.polygonOffsetUnits);
            }
            if (has(GL11.GL_POLYGON_STIPPLE_BIT)) System.arraycopy(GlFixed.polygonStipple, 0, stipple, 0, 128);
            if (has(GL11.GL_LIGHTING_BIT)) {
                if (lightsVersion != GlState.lightsVersion) {
                    lightsVersion = GlState.lightsVersion;
                    for (int i = 0; i < 8; i++) System.arraycopy(GlState.lights[i], 0, lights[i], 0, 24);
                }
                System.arraycopy(GlState.material, 0, material, 0, material.length);
                put(GlState.lightModelAmbient, 4);
                put(GlState.lightModelTwoSide);
                put(GlState.lightModelLocalViewer);
                put(GlFixed.separateSpecular);
                put(GlState.colorMaterialFace);
                put(GlState.colorMaterialMode);
                put(GlState.flatShade);
            }
            if (has(GL11.GL_FOG_BIT)) {
                put(GlState.fogMode);
                put(GlState.fogDistanceMode);
                put(GlFixed.fogCoordSource);
                put(GlState.fogStart);
                put(GlState.fogEnd);
                put(GlState.fogDensity);
                put(GlState.fogColor, 4);
            }
            if (has(GL11.GL_DEPTH_BUFFER_BIT)) {
                put(GlState.depthFunc);
                put(GlState.depthMask);
                put(GlState.clearDepth);
            }
            if (has(GL11.GL_ACCUM_BUFFER_BIT)) put(GlFixed.clearAccum, 4);
            if (has(GL11.GL_STENCIL_BUFFER_BIT)) {
                put(GlState.stencilFunc);
                put(GlState.stencilRef);
                put(GlState.stencilMask);
                put(GlState.stencilFail);
                put(GlState.stencilDepthFail);
                put(GlState.stencilPass);
                put(GlState.stencilWriteMask);
                put(GlState.stencilBackFunc);
                put(GlState.stencilBackRef);
                put(GlState.stencilBackMask);
                put(GlState.stencilBackFail);
                put(GlState.stencilBackDepthFail);
                put(GlState.stencilBackPass);
                put(GlState.stencilBackWriteMask);
                put(GlState.clearStencil);
            }
            if (has(GL11.GL_VIEWPORT_BIT)) {
                put(GlState.viewportX);
                put(GlState.viewportY);
                put(GlState.viewportWidth);
                put(GlState.viewportHeight);
                put(GlState.depthNear);
                put(GlState.depthFar);
            }
            if (has(GL11.GL_TRANSFORM_BIT)) {
                put(Matrices.mode);
                for (int i = 0; i < 6; i++) System.arraycopy(GlState.clipPlanes[i], 0, clipPlanes[i], 0, 4);
            }
            if (has(GL11.GL_COLOR_BUFFER_BIT)) {
                put(GlState.alphaFunc);
                put(GlState.alphaRef);
                put(GlState.blendSrcRgb);
                put(GlState.blendDstRgb);
                put(GlState.blendSrcAlpha);
                put(GlState.blendDstAlpha);
                put(GlState.blendEquationRgb);
                put(GlState.blendEquationAlpha);
                put(GlState.blendColor, 4);
                put(GlState.logicOp);
                put(GlState.colorMask);
                put(GlState.clearColor, 4);
                put(GlGet.drawBuffer(GlState.drawFramebuffer, 0));
                drawFramebuffer = GlState.drawFramebuffer;
            }
            if (has(GL11.GL_PIXEL_MODE_BIT)) {
                put(GlGet.readBuffer());
                readFramebuffer = GlState.readFramebuffer;
            }
            if (has(GL11.GL_HINT_BIT)) {
                for (int hint : GlFixed.hints) put(hint);
                put(GlState.fogHint);
            }
            if (has(GL11.GL_LIST_BIT)) put(GlLists.listBase);
            if (has(GL11.GL_SCISSOR_BIT)) {
                put(GlState.scissorX);
                put(GlState.scissorY);
                put(GlState.scissorWidth);
                put(GlState.scissorHeight);
            }
            if (has(GL13.GL_MULTISAMPLE_BIT)) {
                put(GlFixed.sampleCoverage);
                put(GlFixed.sampleCoverageInvert);
            }
            if (has(GL11.GL_ENABLE_BIT | GL11.GL_TEXTURE_BIT)) {
                System.arraycopy(GlState.textureEnabled, 0, textureEnabled, 0, GlState.UNITS);
                System.arraycopy(GlState.texGenEnabled, 0, texGenEnabled, 0, GlState.FIXED_UNITS);
            }
            if (has(GL11.GL_TEXTURE_BIT)) saveTextures();
        }

        private void saveTextures() {
            put(GlState.activeTexture);
            System.arraycopy(GlState.textures, 0, textures, 0, textures.length);
            System.arraycopy(GlState.samplers, 0, samplers, 0, samplers.length);
            System.arraycopy(GlFixed.texLodBias, 0, texLodBias, 0, texLodBias.length);
            for (int i = 0; i < textures.length; i++) {
                if (textures[i] == null) continue;
                if (parameters[i] == null) parameters[i] = new GlTexture(0);
                copyParameters(textures[i], parameters[i]);
            }
            for (int unit = 0; unit < GlState.FIXED_UNITS; unit++) {
                System.arraycopy(GlState.texEnv[unit], 0, texEnv[unit], 0, 17);
                System.arraycopy(GlState.texEnvColor[unit], 0, texEnvColor[unit], 0, 4);
                System.arraycopy(GlState.texGenMode[unit], 0, texGenMode[unit], 0, 4);
                System.arraycopy(GlState.texGenPlanes[unit], 0, texGenPlanes[unit], 0, 32);
            }
        }

        void restore() {
            at = floatAt = 0;
            if (has(GL11.GL_CURRENT_BIT)) {
                GlCurrent.color(f(), f(), f(), f());
                GlCurrent.normal(f(), f(), f());
                GlCurrent.secondaryColor(f(), f(), f());
                GlCurrent.fogCoord(f());
                GlFramebuffers.rasterX = f();
                GlFramebuffers.rasterY = f();
                GlFramebuffers.rasterZ = f();
                GlFramebuffers.rasterValid = b();
                GlCurrent.edgeFlag = b();
                if (attributesVersion != GlState.attributesVersion) {
                    GlAttribs.restore(texCoord, GlState.texCoord, Dirty.CONSTANTS | Dirty.FIXED);
                    GlAttribs.restore(generic, GlState.genericAttribs, Dirty.CONSTANTS);
                    GlState.attributesVersion = attributesVersion;
                }
            }
            long changed = has(SWITCH_GROUPS) ? switches ^ GlFixed.switches() : 0;
            for (; changed != 0; changed &= changed - 1) {
                int i = Long.numberOfTrailingZeros(changed);
                if (has(CAPS[i * 2 + 1] | GL11.GL_ENABLE_BIT)) GlFixed.set(CAPS[i * 2], (switches >> i & 1) != 0);
            }
            if (has(GL11.GL_POINT_BIT)) {
                GlFixed.glPointSize(f());
                GlAttribs.restore(pointParameters, GlFixed.pointParameters, Dirty.PROGRAM | Dirty.FIXED);
                GlFixed.pointSpriteOrigin = i();
                int replace = i();
                if (GlFixed.coordReplace != replace) {
                    GlFixed.coordReplace = replace;
                    GlState.dirty |= Dirty.PROGRAM;
                }
            }
            if (has(GL11.GL_LINE_BIT)) {
                GlFixed.glLineWidth(f());
                GlFixed.glLineStipple(i(), (short) i());
            }
            if (has(GL11.GL_POLYGON_BIT)) {
                GlFixed.glCullFace(i());
                GlFixed.glFrontFace(i());
                GlFixed.glPolygonMode(GL11C.GL_FRONT, i());
                GlFixed.glPolygonMode(GL11C.GL_BACK, i());
                GlFixed.glPolygonOffset(f(), f());
            }
            if (has(GL11.GL_POLYGON_STIPPLE_BIT)) System.arraycopy(stipple, 0, GlFixed.polygonStipple, 0, 128);
            if (has(GL11.GL_LIGHTING_BIT)) {
                if (lightsVersion != GlState.lightsVersion) {
                    for (int i = 0; i < 8; i++) {
                        if (GlAttribs.restore(lights[i], GlState.lights[i], 0)) Settings.lightChanged(i, Dirty.PROGRAM);
                    }
                    GlState.lightsVersion = lightsVersion;
                }
                GlFixed.lightModel(GL11.GL_LIGHT_MODEL_AMBIENT, f(), f(), f(), f());
                GlFixed.glLightModeli(GL11.GL_LIGHT_MODEL_TWO_SIDE, i());
                GlFixed.glLightModeli(GL11.GL_LIGHT_MODEL_LOCAL_VIEWER, i());
                GlFixed.glLightModeli(GL12.GL_LIGHT_MODEL_COLOR_CONTROL, b() ? GL12.GL_SEPARATE_SPECULAR_COLOR : GL12.GL_SINGLE_COLOR);
                GlFixed.glColorMaterial(i(), i());
                GlFixed.glShadeModel(b() ? GL11.GL_FLAT : GL11.GL_SMOOTH);
                if (GlAttribs.restore(material, GlState.material, 0)) Settings.materialChanged(Dirty.PROGRAM);
            }
            if (has(GL11.GL_FOG_BIT)) {
                GlFixed.glFogi(GL11.GL_FOG_MODE, i());
                int distance = i();
                if (GlState.fogDistanceMode != distance) {
                    GlState.fogDistanceMode = distance;
                    GlState.dirty |= Dirty.PROGRAM;
                }
                GlFixed.glFogi(GL14.GL_FOG_COORDINATE_SOURCE, i());
                GlFixed.glFogf(GL11.GL_FOG_START, f());
                GlFixed.glFogf(GL11.GL_FOG_END, f());
                GlFixed.glFogf(GL11.GL_FOG_DENSITY, f());
                GlFixed.fog(GL11.GL_FOG_COLOR, f(), f(), f(), f());
            }
            if (has(GL11.GL_DEPTH_BUFFER_BIT)) {
                GlFixed.glDepthFunc(i());
                GlFixed.glDepthMask(b());
                GlState.clearDepth = f();
            }
            if (has(GL11.GL_ACCUM_BUFFER_BIT)) GlFixed.glClearAccum(f(), f(), f(), f());
            if (has(GL11.GL_STENCIL_BUFFER_BIT)) {
                GlFixed.glStencilFuncSeparate(GL11C.GL_FRONT, i(), i(), i());
                GlFixed.glStencilOpSeparate(GL11C.GL_FRONT, i(), i(), i());
                GlFixed.glStencilMaskSeparate(GL11C.GL_FRONT, i());
                GlFixed.glStencilFuncSeparate(GL11C.GL_BACK, i(), i(), i());
                GlFixed.glStencilOpSeparate(GL11C.GL_BACK, i(), i(), i());
                GlFixed.glStencilMaskSeparate(GL11C.GL_BACK, i());
                GlState.clearStencil = i();
            }
            if (has(GL11.GL_VIEWPORT_BIT)) {
                GlFixed.glViewport(i(), i(), i(), i());
                GlFixed.glDepthRange(f(), f());
            }
            if (has(GL11.GL_TRANSFORM_BIT)) {
                Matrices.glMatrixMode(i());
                for (int i = 0; i < 6; i++) GlAttribs.restore(clipPlanes[i], GlState.clipPlanes[i], Dirty.FIXED);
            }
            if (has(GL11.GL_COLOR_BUFFER_BIT)) {
                GlFixed.glAlphaFunc(i(), f());
                GlFixed.glBlendFuncSeparate(i(), i(), i(), i());
                GlFixed.glBlendEquationSeparate(i(), i());
                GlFixed.glBlendColor(f(), f(), f(), f());
                GlFixed.glLogicOp(i());
                GlFixed.colorMask(i());
                GlFixed.glClearColor(f(), f(), f(), f());
                int buffer = i();
                if (drawFramebuffer == GlState.drawFramebuffer && GlGet.drawBuffer(drawFramebuffer, 0) != buffer) GlFramebuffers.glDrawBuffer(buffer);
            }
            if (has(GL11.GL_PIXEL_MODE_BIT)) {
                int buffer = i();
                if (readFramebuffer == GlState.readFramebuffer && GlGet.readBuffer() != buffer) GlFramebuffers.glReadBuffer(buffer);
            }
            if (has(GL11.GL_HINT_BIT)) {
                for (int i = 0; i < GlFixed.hints.length; i++) GlFixed.hints[i] = i();
                GlState.fogHint = i();
            }
            if (has(GL11.GL_LIST_BIT)) GlLists.listBase = i();
            if (has(GL11.GL_SCISSOR_BIT)) GlFixed.glScissor(i(), i(), i(), i());
            if (has(GL13.GL_MULTISAMPLE_BIT)) GlFixed.glSampleCoverage(f(), b());
            if (has(GL11.GL_ENABLE_BIT | GL11.GL_TEXTURE_BIT)) {
                if (!Arrays.equals(textureEnabled, GlState.textureEnabled)) {
                    System.arraycopy(textureEnabled, 0, GlState.textureEnabled, 0, GlState.UNITS);
                    GlState.dirty |= Dirty.PROGRAM | Dirty.DESCRIPTORS;
                }
                if (!Arrays.equals(texGenEnabled, GlState.texGenEnabled)) {
                    System.arraycopy(texGenEnabled, 0, GlState.texGenEnabled, 0, GlState.FIXED_UNITS);
                    GlState.dirty |= Dirty.PROGRAM;
                }
            }
            if (has(GL11.GL_TEXTURE_BIT)) restoreTextures();
        }

        private void restoreTextures() {
            GlTextures.glActiveTexture(GL13C.GL_TEXTURE0 + i());
            for (int i = 0; i < textures.length; i++) {
                GlTexture texture = textures[i];
                if (texture != null) {
                    if (texture.name != 0 && GlTextures.get(texture.name) != texture) texture = null;
                    else restoreParameters(parameters[i], texture);
                    textures[i] = null;
                }
                if (GlState.textures[i] != texture) {
                    GlState.textures[i] = texture;
                    GlTextures.boundChanged(i, Dirty.DESCRIPTORS | Dirty.PROGRAM);
                }
            }
            if (!Arrays.equals(samplers, GlState.samplers)) {
                System.arraycopy(samplers, 0, GlState.samplers, 0, samplers.length);
                GlState.dirty |= Dirty.DESCRIPTORS;
            }
            GlAttribs.restore(texLodBias, GlFixed.texLodBias, Dirty.DESCRIPTORS);
            for (int unit = 0; unit < GlState.FIXED_UNITS; unit++) {
                if (!Arrays.equals(texEnv[unit], GlState.texEnv[unit])) {
                    System.arraycopy(texEnv[unit], 0, GlState.texEnv[unit], 0, 17);
                    GlState.dirty |= Dirty.PROGRAM | Dirty.FIXED;
                }
                if (!Arrays.equals(texGenMode[unit], GlState.texGenMode[unit])) {
                    System.arraycopy(texGenMode[unit], 0, GlState.texGenMode[unit], 0, 4);
                    GlState.dirty |= Dirty.PROGRAM;
                }
                GlAttribs.restore(texEnvColor[unit], GlState.texEnvColor[unit], Dirty.FIXED);
                GlAttribs.restore(texGenPlanes[unit], GlState.texGenPlanes[unit], Dirty.FIXED);
            }
        }
    }

    private static void copyParameters(GlTexture from, GlTexture to) {
        to.minFilter = from.minFilter;
        to.magFilter = from.magFilter;
        to.wrapS = from.wrapS;
        to.wrapT = from.wrapT;
        to.wrapR = from.wrapR;
        to.baseLevel = from.baseLevel;
        to.maxLevel = from.maxLevel;
        to.minLod = from.minLod;
        to.maxLod = from.maxLod;
        to.lodBias = from.lodBias;
        to.anisotropy = from.anisotropy;
        to.compareMode = from.compareMode;
        to.compareFunc = from.compareFunc;
        to.generateMipmap = from.generateMipmap;
        to.swizzle = from.swizzle;
        to.depthMode = from.depthMode;
        System.arraycopy(from.borderColor, 0, to.borderColor, 0, 4);
    }

    private static void restoreParameters(GlTexture saved, GlTexture texture) {
        boolean view = saved.baseLevel != texture.baseLevel || saved.maxLevel != texture.maxLevel || saved.swizzle != texture.swizzle || saved.depthMode != texture.depthMode;
        boolean sampler = saved.minFilter != texture.minFilter || saved.magFilter != texture.magFilter || saved.wrapS != texture.wrapS || saved.wrapT != texture.wrapT
                || saved.wrapR != texture.wrapR || saved.minLod != texture.minLod || saved.maxLod != texture.maxLod || saved.lodBias != texture.lodBias
                || saved.anisotropy != texture.anisotropy || saved.compareMode != texture.compareMode || saved.compareFunc != texture.compareFunc
                || !Arrays.equals(saved.borderColor, texture.borderColor);
        texture.generateMipmap = saved.generateMipmap;
        if (!view && !sampler) return;
        copyParameters(saved, texture);
        texture.viewDirty |= view;
        texture.samplerDirty = true;
        GlState.dirty |= Dirty.DESCRIPTORS | Dirty.SETTINGS;
    }

    private static final class Client {
        private int mask;
        private GlVertexArray bound;
        private final GlVertexArray arrays = new GlVertexArray(0);
        private GlBuffer arrayBuffer, packBuffer, unpackBuffer;
        private int activeTexture, restartIndex;
        private boolean restart, restartFixed;
        private final int[] store = new int[PixelTransfer.STORE.length];

        void save(int groups) {
            mask = groups;
            if ((mask & GL11.GL_CLIENT_PIXEL_STORE_BIT) != 0) {
                System.arraycopy(PixelTransfer.STORE, 0, store, 0, store.length);
                packBuffer = GlState.pixelPackBuffer;
                unpackBuffer = GlState.pixelUnpackBuffer;
            }
            if ((mask & GL11.GL_CLIENT_VERTEX_ARRAY_BIT) != 0) {
                bound = GlState.vertexArray;
                GlArrays.copy(bound, arrays);
                arrayBuffer = GlState.arrayBuffer;
                activeTexture = GlState.clientActiveTexture;
                restart = GlFixed.primitiveRestart;
                restartFixed = GlFixed.primitiveRestartFixedIndex;
                restartIndex = GlFixed.primitiveRestartIndex;
            }
        }

        void restore() {
            if ((mask & GL11.GL_CLIENT_PIXEL_STORE_BIT) != 0) {
                System.arraycopy(store, 0, PixelTransfer.STORE, 0, store.length);
                GlState.pixelPackBuffer = alive(packBuffer);
                GlState.pixelUnpackBuffer = alive(unpackBuffer);
            }
            if ((mask & GL11.GL_CLIENT_VERTEX_ARRAY_BIT) != 0) {
                if (bound.name == 0 || GlArrays.glIsVertexArray(bound.name)) {
                    GlArrays.copy(arrays, bound);
                    GlState.vertexArray = bound;
                    GlState.dirty |= Dirty.VERTEX | Dirty.PROGRAM;
                }
                GlState.arrayBuffer = alive(arrayBuffer);
                GlState.clientActiveTexture = activeTexture;
                GlFixed.primitiveRestart = restart;
                GlFixed.primitiveRestartFixedIndex = restartFixed;
                GlFixed.primitiveRestartIndex = restartIndex;
            }
        }

        private static GlBuffer alive(GlBuffer buffer) {
            return buffer != null && GlBuffers.get(buffer.name) == buffer ? buffer : null;
        }
    }
}
