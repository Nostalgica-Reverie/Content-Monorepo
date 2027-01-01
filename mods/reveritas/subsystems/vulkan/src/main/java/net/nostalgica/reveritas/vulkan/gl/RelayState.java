package net.nostalgica.reveritas.vulkan.gl;

import static org.lwjgl.system.MemoryUtil.memGetFloat;
import static org.lwjgl.system.MemoryUtil.memGetInt;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import net.nostalgica.reveritas.vulkan.relay.Relay;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL14C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL21C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL31C;
import org.lwjgl.opengl.GL40C;
import org.lwjgl.opengl.GL43C;

public final class RelayState {
    static final int SWITCHES = 1, UNITS = 2, TEXTURES = 4, ACTIVE = 8, COLOR = 16, BLEND = 32, DEPTH = 64, ALPHA = 128, RASTER = 256, COLOR_MASK = 512,
            VIEWPORT = 1024, PROGRAM = 2048, FRAMEBUFFER = 4096, TEX_ENV = 8192, STACKS = 16384, ARRAYS = 32768, STORE = 65536, OTHER_UNITS = 1 << 17;
    private static final int MATRIX = 1 << 18, ALL = -1;
    private static final int KEYED = SWITCHES | UNITS | TEXTURES | ACTIVE | COLOR | BLEND | DEPTH | ALPHA | RASTER | COLOR_MASK | FRAMEBUFFER | TEX_ENV;
    private static final int LISTED = ALL & ~(ARRAYS | STORE);
    private static final int ENABLES = 0x9300;

    private static final byte[] BITS = new byte[ENABLES];

    static {
        Arrays.fill(BITS, (byte) -1);
        for (int i = 0; i < GlAttribs.CAPS.length; i += 2) if (GlAttribs.CAPS[i] != 0) BITS[GlAttribs.CAPS[i]] = (byte) (i / 2);
    }

    static int unknown = ALL;
    static boolean listing, compileOnly, begun, restarts;

    private static long switches;
    private static final int[] units = new int[GlState.UNITS];
    private static final int[] textures = new int[GlState.textures.length];
    private static byte[] targets = new byte[1024];
    static int active, clientActive;
    static float red, green, blue, alpha;
    private static int blendSrcRgb, blendDstRgb, blendSrcAlpha, blendDstAlpha, equationRgb, equationAlpha;
    private static int depthFunc, alphaFunc, cullMode, polygonMode, colorMask;
    private static boolean depthMask, flat;
    private static float alphaRef, lineWidth, offsetFactor, offsetUnits;
    private static int viewportX, viewportY, viewportWidth, viewportHeight;
    static int program, drawFramebuffer, readFramebuffer;
    private static final int[] texEnv = new int[GlState.FIXED_UNITS];

    private static int mode;
    private static final MatrixLog MODELVIEW = new MatrixLog(GL11.GL_MODELVIEW), PROJECTION = new MatrixLog(GL11.GL_PROJECTION);
    private static final float[] SCRATCH = new float[16];

    static int arrayBuffer, unpackBuffer, packBuffer, indirectBuffer;
    private static int vertexArray;
    private static RelayArrays arrays;
    private static RelayArrays[] allArrays = new RelayArrays[16];
    static final int[] store = new int[PixelTransfer.STORE.length];

    private static final Saved[] STACK = new Saved[GlAttribs.DEPTH];
    private static int depth;
    private static int deletions;

    private static int[] listEffects = new int[1024];
    private static int listName, effects, listDepth;
    private static boolean tracing, nested;
    private static int outerName, outerEffects, outerDepth;
    private static boolean[] usedLists = new boolean[1024];
    private static int firstFreeList;
    private static boolean listsKnown;
    private static final Map<Integer, Live> LIVE = new HashMap<>();

    private RelayState() {
    }

    public static void reset() {
        unknown = ALL;
        listing = GlLists.recording;
        compileOnly = GlLists.recording && GlLists.compileOnly;
        tracing = Trace.active;
        nested = false;
        LIVE.clear();
        begun = GlImmediate.active;
        restarts = GlFixed.primitiveRestart || GlFixed.primitiveRestartFixedIndex;
        effects = outerEffects = ALL;
        Arrays.fill(listEffects, ALL);
        Arrays.fill(targets, (byte) 0);
        listsKnown = false;
        depth = 0;
        for (int i = 0; i < GlAttribs.depth; i++) saved(depth++).unknown = ALL;
    }

    public static void forget() {
        unknown = ALL;
    }

    private static void forget(int groups) {
        unknown |= groups;
    }

    static void know(int groups) {
        if ((unknown & groups) == 0) return;
        Relay.waitFor("unknown state");
        load();
    }

    private static void load() {
        switches = GlFixed.switches();
        System.arraycopy(GlState.textureEnabled, 0, units, 0, units.length);
        for (int i = 0; i < textures.length; i++) {
            GlTexture texture = GlState.textures[i];
            textures[i] = texture == null ? 0 : texture.name;
            if (texture != null) remember(texture.name, i % GlState.TARGETS);
        }
        active = GlState.activeTexture;
        red = GlState.colorR;
        green = GlState.colorG;
        blue = GlState.colorB;
        alpha = GlState.colorA;
        blendSrcRgb = GlState.blendSrcRgb;
        blendDstRgb = GlState.blendDstRgb;
        blendSrcAlpha = GlState.blendSrcAlpha;
        blendDstAlpha = GlState.blendDstAlpha;
        equationRgb = GlState.blendEquationRgb;
        equationAlpha = GlState.blendEquationAlpha;
        depthFunc = GlState.depthFunc;
        depthMask = GlState.depthMask;
        alphaFunc = GlState.alphaFunc;
        alphaRef = GlState.alphaRef;
        cullMode = GlState.cullMode;
        polygonMode = GlState.polygonMode;
        lineWidth = GlState.lineWidth;
        offsetFactor = GlState.polygonOffsetFactor;
        offsetUnits = GlState.polygonOffsetUnits;
        flat = GlState.flatShade;
        colorMask = GlState.colorMask;
        viewportX = GlState.viewportX;
        viewportY = GlState.viewportY;
        viewportWidth = GlState.viewportWidth;
        viewportHeight = GlState.viewportHeight;
        program = GlPrograms.currentProgram();
        drawFramebuffer = GlState.drawFramebuffer.name;
        readFramebuffer = GlState.readFramebuffer.name;
        for (int i = 0; i < texEnv.length; i++) texEnv[i] = GlState.texEnv[i][0];
        if ((unknown & STACKS) != 0) {
            mode = Matrices.mode;
            MODELVIEW.reload();
            PROJECTION.reload();
        } else {
            if (!MODELVIEW.known()) MODELVIEW.load(Matrices.modelview);
            if (!PROJECTION.known()) PROJECTION.load(Matrices.projection);
        }
        if ((unknown & ARRAYS) != 0) {
            Arrays.fill(allArrays, null);
            clientActive = GlState.clientActiveTexture;
            arrayBuffer = name(GlState.arrayBuffer);
            unpackBuffer = name(GlState.pixelUnpackBuffer);
            packBuffer = name(GlState.pixelPackBuffer);
            indirectBuffer = name(GlState.drawIndirectBuffer);
            vertexArray = GlState.vertexArray.name;
            arrays = loadArrays(vertexArray);
        }
        System.arraycopy(PixelTransfer.STORE, 0, store, 0, store.length);
        unknown = 0;
    }

    private static int name(GlBuffer buffer) {
        return buffer == null ? 0 : buffer.name;
    }

    private static RelayArrays loadArrays(int name) {
        GlVertexArray from = name == 0 ? GlState.defaultVertexArray : GlArrays.get(name);
        if (from == null) return null;
        RelayArrays loaded = new RelayArrays();
        loaded.load(from);
        allArrays = RelayArrays.grow(allArrays, name);
        return allArrays[name] = loaded;
    }

    static RelayArrays arrays() {
        know(ARRAYS);
        return arrays;
    }

    private static boolean skips(int group) {
        if (!listing) return false;
        effects |= group;
        return compileOnly;
    }

    private static int bit(int cap) {
        return cap >= 0 && cap < ENABLES ? BITS[cap] : -1;
    }

    private static int slot(int cap) {
        return switch (cap) {
            case GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_1D, 0x806F, GL13C.GL_TEXTURE_CUBE_MAP, GL31C.GL_TEXTURE_RECTANGLE -> GlTextures.slot(cap);
            default -> -1;
        };
    }

    public static void glEnable(int cap) {
        set(cap, true);
    }

    public static void glDisable(int cap) {
        set(cap, false);
    }

    private static void set(int cap, boolean on) {
        int bit = bit(cap);
        if (bit >= 0) {
            if (skips(SWITCHES)) return;
            long mask = 1L << bit;
            switches = on ? switches | mask : switches & ~mask;
            return;
        }
        if (cap == GL31C.GL_PRIMITIVE_RESTART || cap == GL43C.GL_PRIMITIVE_RESTART_FIXED_INDEX) {
            restarts |= on;
            return;
        }
        int slot = slot(cap);
        if (slot < 0 || skips(UNITS)) return;
        if (active > 1) effects |= OTHER_UNITS;
        units[active] = on ? units[active] | 1 << slot : units[active] & ~(1 << slot);
    }

    static int isEnabled(int cap) {
        int bit = bit(cap);
        if (bit >= 0) {
            know(SWITCHES);
            return (int) (switches >> bit & 1);
        }
        int slot = slot(cap);
        if (slot < 0) return -1;
        know(UNITS | ACTIVE);
        return units[active] >> slot & 1;
    }

    public static void glBlendFunc(int source, int destination) {
        glBlendFuncSeparate(source, destination, source, destination);
    }

    public static void glBlendFuncSeparate(int srcRgb, int dstRgb, int srcAlpha, int dstAlpha) {
        if (skips(BLEND)) return;
        blendSrcRgb = srcRgb;
        blendDstRgb = dstRgb;
        blendSrcAlpha = srcAlpha;
        blendDstAlpha = dstAlpha;
    }

    public static void glBlendEquation(int equation) {
        glBlendEquationSeparate(equation, equation);
    }

    public static void glBlendEquationSeparate(int rgb, int alpha) {
        if (skips(BLEND)) return;
        if (rgb < GL14C.GL_FUNC_ADD || rgb > GL14C.GL_FUNC_REVERSE_SUBTRACT || rgb == GL14C.GL_BLEND_EQUATION || alpha < GL14C.GL_FUNC_ADD || alpha > GL14C.GL_FUNC_REVERSE_SUBTRACT
                || alpha == GL14C.GL_BLEND_EQUATION) {
            forget(BLEND);
            return;
        }
        equationRgb = rgb;
        equationAlpha = alpha;
    }

    public static void glAlphaFunc(int func, float reference) {
        if (skips(ALPHA) || func < GL11C.GL_NEVER || func > GL11C.GL_ALWAYS) return;
        alphaFunc = func;
        alphaRef = (float) Math.clamp((double) reference, 0.0, 1.0);
    }

    public static void glDepthFunc(int func) {
        if (skips(DEPTH) || func < GL11C.GL_NEVER || func > GL11C.GL_ALWAYS) return;
        depthFunc = func;
    }

    public static void glDepthMask(boolean on) {
        if (!skips(DEPTH)) depthMask = on;
    }

    public static void glCullFace(int face) {
        if (skips(RASTER) || face != GL11C.GL_FRONT && face != GL11C.GL_BACK && face != GL11C.GL_FRONT_AND_BACK) return;
        cullMode = face;
    }

    public static void glPolygonMode(int face, int fill) {
        if (skips(RASTER) || fill < GL11C.GL_POINT || fill > GL11C.GL_FILL || face == GL11C.GL_BACK) return;
        polygonMode = fill;
    }

    public static void glPolygonOffset(float factor, float offset) {
        if (skips(RASTER)) return;
        offsetFactor = factor;
        offsetUnits = offset;
    }

    public static void glLineWidth(float width) {
        if (!skips(RASTER) && width > 0f) lineWidth = width;
    }

    public static void glShadeModel(int model) {
        if (!skips(RASTER)) flat = model == GL11.GL_FLAT;
    }

    public static void glColorMask(boolean r, boolean g, boolean b, boolean a) {
        if (!skips(COLOR_MASK)) colorMask = (r ? 1 : 0) | (g ? 2 : 0) | (b ? 4 : 0) | (a ? 8 : 0);
    }

    public static void glViewport(int x, int y, int width, int height) {
        if (skips(VIEWPORT) || width < 0 || height < 0) return;
        viewportX = x;
        viewportY = y;
        viewportWidth = width;
        viewportHeight = height;
    }

    public static void glTexEnvi(int target, int name, int value) {
        if (target != GL11.GL_TEXTURE_ENV || name != GL11.GL_TEXTURE_ENV_MODE || skips(TEX_ENV)) return;
        if (active < texEnv.length) texEnv[active] = (int) (float) value;
    }

    public static void glTexEnvf(int target, int name, float value) {
        glTexEnvi(target, name, (int) value);
    }

    public static void nglTexEnvfv(int target, int name, long p) {
        if (name == GL11.GL_TEXTURE_ENV_MODE && !skips(TEX_ENV)) forget(TEX_ENV);
    }

    public static void nglTexEnviv(int target, int name, long p) {
        nglTexEnvfv(target, name, p);
    }

    static void color(float r, float g, float b, float a) {
        if (skips(COLOR)) return;
        red = r;
        green = g;
        blue = b;
        alpha = a;
        unknown &= ~COLOR;
    }

    static void forgetColor() {
        if (!skips(COLOR)) forget(COLOR);
    }

    public static void glColor3f(float r, float g, float b) {
        color(r, g, b, 1f);
    }

    public static void glColor4f(float r, float g, float b, float a) {
        color(r, g, b, a);
    }

    public static void glColor3d(double r, double g, double b) {
        color((float) r, (float) g, (float) b, 1f);
    }

    public static void glColor4d(double r, double g, double b, double a) {
        color((float) r, (float) g, (float) b, (float) a);
    }

    public static void glColor3ub(byte r, byte g, byte b) {
        color(GlCurrent.unorm8(r), GlCurrent.unorm8(g), GlCurrent.unorm8(b), 1f);
    }

    public static void glColor4ub(byte r, byte g, byte b, byte a) {
        color(GlCurrent.unorm8(r), GlCurrent.unorm8(g), GlCurrent.unorm8(b), GlCurrent.unorm8(a));
    }

    public static void nglColor3fv(long p) {
        color(memGetFloat(p), memGetFloat(p + 4), memGetFloat(p + 8), 1f);
    }

    public static void nglColor4fv(long p) {
        color(memGetFloat(p), memGetFloat(p + 4), memGetFloat(p + 8), memGetFloat(p + 12));
    }

    public static void glArrayElement(int index) {
        forgetColor();
    }

    public static void glBegin(int primitive) {
        if (primitive >= 0 && primitive <= GL11.GL_POLYGON) begun = true;
    }

    public static void glEnd() {
        begun = false;
    }

    private static void remember(int name, int slot) {
        if (name >= targets.length) targets = Arrays.copyOf(targets, Math.max(name + 1, targets.length * 2));
        targets[name] = (byte) (slot + 1);
    }

    public static void glActiveTexture(int unit) {
        if (skips(ACTIVE)) return;
        int index = unit - GL13C.GL_TEXTURE0;
        if (index >= 0 && index < GlState.UNITS) active = index;
    }

    public static void glBindTexture(int target, int name) {
        if (skips(TEXTURES)) return;
        int slot = GlTextures.slot(target);
        if (slot < 0 || name < 0) return;
        if (active > 1 || slot != GlState.T_2D) effects |= OTHER_UNITS;
        if (name != 0) {
            int known = name < targets.length ? targets[name] : 0;
            if (known == 0) {
                if ((unknown & TEXTURES) == 0 && !hasTarget(name, slot)) return;
            } else if (known != slot + 1) {
                forget(TEXTURES);
                return;
            }
        }
        textures[active * GlState.TARGETS + slot] = name;
    }

    private static boolean hasTarget(int name, int slot) {
        Relay.waitFor("new texture");
        GlTexture texture = GlTextures.get(name);
        int found = texture == null || texture.target == 0 ? slot : GlTextures.slot(texture.target);
        remember(name, found);
        return found == slot;
    }

    public static void nglDeleteTextures(int count, long names) {
        deletions++;
        for (int i = 0; i < count; i++) {
            int name = memGetInt(names + i * 4L);
            if (name <= 0) continue;
            if (name < targets.length) targets[name] = 0;
            for (int at = 0; at < textures.length; at++) if (textures[at] == name) textures[at] = 0;
        }
    }

    public static void glUseProgram(int name) {
        if (skips(PROGRAM)) return;
        if (name != 0 && name != program) forget(PROGRAM);
        else program = name;
        if (name == 0) unknown &= ~PROGRAM;
    }

    public static void glUseProgramObjectARB(int name) {
        glUseProgram(name);
    }

    public static void glBindFramebuffer(int target, int name) {
        if (skips(FRAMEBUFFER) || name < 0) return;
        if (target != GL30C.GL_DRAW_FRAMEBUFFER) readFramebuffer = name;
        if (target != GL30C.GL_READ_FRAMEBUFFER) drawFramebuffer = name;
    }

    public static void nglDeleteFramebuffers(int count, long names) {
        for (int i = 0; i < count; i++) {
            int name = memGetInt(names + i * 4L);
            if (drawFramebuffer == name) drawFramebuffer = 0;
            if (readFramebuffer == name) readFramebuffer = 0;
        }
    }

    public static void glMatrixMode(int matrixMode) {
        if (listing && (!tracing || compileOnly || matrixMode == GL11.GL_PROJECTION)) effects |= STACKS;
        if (listing && compileOnly) return;
        if (matrixMode == GL11.GL_MODELVIEW || matrixMode == GL11.GL_PROJECTION || matrixMode == GL11C.GL_TEXTURE || matrixMode == 0x1800) mode = matrixMode;
    }

    private static MatrixLog log() {
        return mode == GL11.GL_MODELVIEW ? MODELVIEW : mode == GL11.GL_PROJECTION ? PROJECTION : null;
    }

    private static boolean countsDepth() {
        return !tracing || compileOnly || mode == GL11.GL_MODELVIEW;
    }

    private static MatrixLog moving() {
        if (listing) {
            if (listDepth == 0 && countsDepth()) effects |= MATRIX;
            if (compileOnly) return null;
        }
        return (unknown & STACKS) != 0 ? null : log();
    }

    public static void glPushMatrix() {
        if (listing && countsDepth()) listDepth++;
        if (listing && compileOnly || (unknown & STACKS) != 0) return;
        MatrixLog log = log();
        if (log != null) log.push();
    }

    public static void glPopMatrix() {
        if (listing && countsDepth() && --listDepth < 0) effects |= STACKS;
        if (listing && compileOnly || (unknown & STACKS) != 0) return;
        MatrixLog log = log();
        if (log != null) log.pop();
    }

    public static void glLoadIdentity() {
        MatrixLog log = moving();
        if (log != null) log.load(Matrices.identity());
    }

    public static void glTranslatef(float x, float y, float z) {
        MatrixLog log = moving();
        if (log != null) log.translate(x, y, z);
    }

    public static void glTranslated(double x, double y, double z) {
        glTranslatef((float) x, (float) y, (float) z);
    }

    public static void glScalef(float x, float y, float z) {
        MatrixLog log = moving();
        if (log != null) log.scale(x, y, z);
    }

    public static void glScaled(double x, double y, double z) {
        glScalef((float) x, (float) y, (float) z);
    }

    public static void glRotatef(float angle, float x, float y, float z) {
        glRotated(angle, x, y, z);
    }

    public static void glRotated(double angle, double x, double y, double z) {
        MatrixLog log = moving();
        if (log != null) log.rotate(angle, (float) x, (float) y, (float) z);
    }

    public static void glOrtho(double left, double right, double bottom, double top, double near, double far) {
        MatrixLog log = moving();
        if (log == null || left == right || bottom == top || near == far) return;
        Matrices.ortho(SCRATCH, left, right, bottom, top, near, far);
        log.multiply(SCRATCH);
    }

    public static void glFrustum(double left, double right, double bottom, double top, double near, double far) {
        MatrixLog log = moving();
        if (log == null || left == right || bottom == top || near == far || near <= 0 || far <= 0) return;
        Matrices.frustum(SCRATCH, left, right, bottom, top, near, far);
        log.multiply(SCRATCH);
    }

    private static void matrix(long address, boolean isDouble, boolean transposed, boolean loads) {
        MatrixLog log = moving();
        if (log == null) return;
        Matrices.readInto(SCRATCH, address, isDouble, transposed);
        if (loads) log.load(SCRATCH);
        else log.multiply(SCRATCH);
    }

    public static void nglLoadMatrixf(long m) {
        matrix(m, false, false, true);
    }

    public static void nglLoadMatrixd(long m) {
        matrix(m, true, false, true);
    }

    public static void nglLoadTransposeMatrixf(long m) {
        matrix(m, false, true, true);
    }

    public static void nglLoadTransposeMatrixd(long m) {
        matrix(m, true, true, true);
    }

    public static void nglMultMatrixf(long m) {
        matrix(m, false, false, false);
    }

    public static void nglMultMatrixd(long m) {
        matrix(m, true, false, false);
    }

    public static void nglMultTransposeMatrixf(long m) {
        matrix(m, false, true, false);
    }

    public static void nglMultTransposeMatrixd(long m) {
        matrix(m, true, true, false);
    }

    static float[] matrix(int name) {
        MatrixLog log = name == GL11.GL_MODELVIEW_MATRIX ? MODELVIEW : name == GL11.GL_PROJECTION_MATRIX ? PROJECTION : null;
        if (log == null) return null;
        know(STACKS);
        if (!log.known()) {
            Relay.waitFor("matrix");
            log.load(name == GL11.GL_MODELVIEW_MATRIX ? Matrices.modelview : Matrices.projection);
        }
        log.evaluate(SCRATCH);
        return SCRATCH;
    }

    static int get(int name, double[] out) {
        switch (name) {
            case GL11C.GL_VIEWPORT:
                know(VIEWPORT);
                return put(out, viewportX, viewportY, viewportWidth, viewportHeight);
            case GL11.GL_CURRENT_COLOR:
                know(COLOR);
                return -put(out, red, green, blue, alpha);
            case GL11C.GL_BLEND_SRC, GL14C.GL_BLEND_SRC_RGB:
                know(BLEND);
                return put(out, blendSrcRgb);
            case GL11C.GL_BLEND_DST, GL14C.GL_BLEND_DST_RGB:
                know(BLEND);
                return put(out, blendDstRgb);
            case GL14C.GL_BLEND_SRC_ALPHA:
                know(BLEND);
                return put(out, blendSrcAlpha);
            case GL14C.GL_BLEND_DST_ALPHA:
                know(BLEND);
                return put(out, blendDstAlpha);
            case GL20C.GL_BLEND_EQUATION_RGB:
                know(BLEND);
                return put(out, equationRgb);
            case GL20C.GL_BLEND_EQUATION_ALPHA:
                know(BLEND);
                return put(out, equationAlpha);
            case GL11.GL_ALPHA_TEST_FUNC:
                know(ALPHA);
                return put(out, alphaFunc);
            case GL11.GL_ALPHA_TEST_REF:
                know(ALPHA);
                return -put(out, alphaRef);
            case GL11C.GL_DEPTH_FUNC:
                know(DEPTH);
                return put(out, depthFunc);
            case GL11C.GL_DEPTH_WRITEMASK:
                know(DEPTH);
                return put(out, depthMask ? 1 : 0);
            case GL11C.GL_COLOR_WRITEMASK:
                know(COLOR_MASK);
                return put(out, colorMask & 1, colorMask >> 1 & 1, colorMask >> 2 & 1, colorMask >> 3 & 1);
            case GL11C.GL_CULL_FACE_MODE:
                know(RASTER);
                return put(out, cullMode);
            case GL11C.GL_LINE_WIDTH:
                know(RASTER);
                return put(out, lineWidth);
            case GL11.GL_SHADE_MODEL:
                know(RASTER);
                return put(out, flat ? GL11.GL_FLAT : GL11.GL_SMOOTH);
            case GL13C.GL_ACTIVE_TEXTURE:
                know(ACTIVE);
                return put(out, GL13C.GL_TEXTURE0 + active);
            case GL11C.GL_TEXTURE_BINDING_2D:
                know(ACTIVE | TEXTURES);
                return put(out, textures[active * GlState.TARGETS + GlState.T_2D]);
            case GL11.GL_MATRIX_MODE:
                know(STACKS);
                return put(out, mode);
            case GL11.GL_MODELVIEW_STACK_DEPTH:
                know(STACKS);
                return put(out, MODELVIEW.depth() + 1);
            case GL11.GL_PROJECTION_STACK_DEPTH:
                know(STACKS);
                return put(out, PROJECTION.depth() + 1);
            case GL20C.GL_CURRENT_PROGRAM:
                know(PROGRAM);
                return put(out, program);
            case GL30C.GL_DRAW_FRAMEBUFFER_BINDING:
                know(FRAMEBUFFER);
                return put(out, drawFramebuffer);
            case GL30C.GL_READ_FRAMEBUFFER_BINDING:
                know(FRAMEBUFFER);
                return put(out, readFramebuffer);
            case GL30C.GL_VERTEX_ARRAY_BINDING:
                know(ARRAYS);
                return put(out, vertexArray);
            case GL15C.GL_ARRAY_BUFFER_BINDING:
                know(ARRAYS);
                return put(out, arrayBuffer);
            case GL15C.GL_ELEMENT_ARRAY_BUFFER_BINDING:
                know(ARRAYS);
                return put(out, arrays.elementBuffer);
            default:
                return 0;
        }
    }

    private static int put(double[] out, double value) {
        out[0] = value;
        return 1;
    }

    private static int put(double[] out, double a, double b, double c, double d) {
        out[0] = a;
        out[1] = b;
        out[2] = c;
        out[3] = d;
        return 4;
    }

    static long key() {
        know(ALL);
        if (listing || begun || program != 0 || mode != GL11.GL_MODELVIEW) return 0;
        long key = units[0] | (long) units[1] << 8 | (long) active << 16 | (long) clientActive << 24 | (depthMask ? 1L << 32 : 0) | (flat ? 1L << 33 : 0)
                | (long) colorMask << 34 | (long) (depthFunc & 7) << 38 | (long) (alphaFunc & 7) << 41;
        key = Trace.mix(switches, key);
        key = Trace.mix(key, (long) blendSrcRgb << 32 | blendDstRgb);
        key = Trace.mix(key, (long) blendSrcAlpha << 32 | blendDstAlpha);
        key = Trace.mix(key, (long) equationRgb << 32 | equationAlpha);
        key = Trace.mix(key, (long) cullMode << 32 | polygonMode);
        key = Trace.mix(key, (long) textures[GlState.T_2D] << 32 | textures[GlState.TARGETS + GlState.T_2D]);
        key = Trace.mix(key, (long) texEnv[0] << 32 | texEnv[1]);
        key = Trace.mix(key, Trace.pair(red, green));
        key = Trace.mix(key, Trace.pair(blue, alpha));
        key = Trace.mix(key, Trace.pair(alphaRef, lineWidth));
        key = Trace.mix(key, Trace.pair(offsetFactor, offsetUnits));
        key = Trace.mix(key, drawFramebuffer);
        return key == 0 ? 1 : key;
    }

    static boolean drawsPlainly() {
        know(PROGRAM);
        return !listing && !begun && program == 0;
    }

    static boolean movesModels() {
        know(STACKS);
        return mode == GL11.GL_MODELVIEW;
    }

    static boolean keepsLetterColor() {
        know(PROGRAM | UNITS | SWITCHES);
        return (!listing || tracing && !compileOnly) && !begun && program == 0 && units[0] == 1 << GlState.T_2D && (switches >> bit(GL11.GL_LIGHTING) & 1) == 0;
    }

    public static void glBindBuffer(int target, int name) {
        switch (target) {
            case GL15C.GL_ARRAY_BUFFER -> arrayBuffer = name;
            case GL15C.GL_ELEMENT_ARRAY_BUFFER -> {
                if ((unknown & ARRAYS) == 0) arrays.elementBuffer = name;
            }
            case GL21C.GL_PIXEL_PACK_BUFFER -> packBuffer = name;
            case GL21C.GL_PIXEL_UNPACK_BUFFER -> unpackBuffer = name;
            case GL40C.GL_DRAW_INDIRECT_BUFFER -> indirectBuffer = name;
            default -> {
            }
        }
    }

    public static void nglDeleteBuffers(int count, long names) {
        for (int i = 0; i < count; i++) {
            int name = memGetInt(names + i * 4L);
            if (name <= 0) continue;
            if (arrayBuffer == name) arrayBuffer = 0;
            if (packBuffer == name) packBuffer = 0;
            if (unpackBuffer == name) unpackBuffer = 0;
            if (indirectBuffer == name) indirectBuffer = 0;
            if ((unknown & ARRAYS) == 0) arrays.unbind(name);
        }
    }

    public static void glBindVertexArray(int name) {
        if (name < 0) return;
        know(ARRAYS);
        allArrays = RelayArrays.grow(allArrays, name);
        RelayArrays found = allArrays[name];
        if (found == null) {
            Relay.waitFor("new vertex array");
            found = loadArrays(name);
            if (found == null) return;
        }
        arrays = found;
        vertexArray = name;
    }

    public static void nglDeleteVertexArrays(int count, long names) {
        for (int i = 0; i < count; i++) {
            int name = memGetInt(names + i * 4L);
            if (name <= 0 || name >= allArrays.length) continue;
            if (name == vertexArray && (unknown & ARRAYS) == 0) glBindVertexArray(0);
            allArrays[name] = null;
        }
    }

    private static int clientSource(int array) {
        return switch (array) {
            case GL11.GL_VERTEX_ARRAY -> Attr.VERTEX;
            case GL11.GL_NORMAL_ARRAY -> Attr.NORMAL;
            case GL11.GL_COLOR_ARRAY -> Attr.COLOR;
            case GL11.GL_TEXTURE_COORD_ARRAY -> Attr.TEXCOORD0 + clientActive;
            case 0x8457 -> Attr.FOG_COORD;
            case 0x845E -> Attr.SECONDARY_COLOR;
            default -> -1;
        };
    }

    public static void glEnableClientState(int array) {
        enable(clientSource(array), true);
    }

    public static void glDisableClientState(int array) {
        enable(clientSource(array), false);
    }

    private static void enable(int source, boolean on) {
        if (source >= 0 && (unknown & ARRAYS) == 0) arrays.enable(source, on);
    }

    public static void glEnableVertexAttribArray(int index) {
        if (index < 16) enable(index, true);
    }

    public static void glDisableVertexAttribArray(int index) {
        if (index < 16) enable(index, false);
    }

    public static void glVertexAttribDivisor(int index, int divisor) {
        if (index >= 0 && index < 16 && (unknown & ARRAYS) == 0) arrays.divide(index, divisor);
    }

    public static void glClientActiveTexture(int texture) {
        int unit = texture - GL13C.GL_TEXTURE0;
        if (unit >= 0 && unit < 8) clientActive = unit;
    }

    private static void pointer(int source, int size, int type, int stride, long pointer) {
        if ((unknown & ARRAYS) == 0) arrays.set(source, arrayBuffer, size, type, stride, pointer);
    }

    public static void nglVertexPointer(int size, int type, int stride, long pointer) {
        pointer(Attr.VERTEX, size, type, stride, pointer);
    }

    public static void nglNormalPointer(int type, int stride, long pointer) {
        pointer(Attr.NORMAL, 3, type, stride, pointer);
    }

    public static void nglColorPointer(int size, int type, int stride, long pointer) {
        pointer(Attr.COLOR, size, type, stride, pointer);
    }

    public static void nglSecondaryColorPointer(int size, int type, int stride, long pointer) {
        pointer(Attr.SECONDARY_COLOR, size, type, stride, pointer);
    }

    public static void nglFogCoordPointer(int type, int stride, long pointer) {
        pointer(Attr.FOG_COORD, 1, type, stride, pointer);
    }

    public static void nglTexCoordPointer(int size, int type, int stride, long pointer) {
        pointer(Attr.TEXCOORD0 + clientActive, size, type, stride, pointer);
    }

    public static void nglVertexAttribPointer(int index, int size, int type, boolean normalized, int stride, long pointer) {
        if (index >= 0 && index < 16) pointer(index, size, type, stride, pointer);
    }

    public static void nglVertexAttribIPointer(int index, int size, int type, int stride, long pointer) {
        if (index >= 0 && index < 16) pointer(index, size, type, stride, pointer);
    }

    public static void glPixelStorei(int name, int value) {
        int index = PixelTransfer.storeIndex(name);
        if (index < 0 || value < 0 || (index & 7) == PixelTransfer.ALIGNMENT && (value > 8 || Integer.bitCount(value) != 1)) return;
        store[index] = value;
    }

    public static void glPushClientAttrib(int mask) {
    }

    public static void glPopClientAttrib() {
        forget(ARRAYS | STORE);
    }

    private static Saved saved(int at) {
        if (STACK[at] == null) STACK[at] = new Saved();
        return STACK[at];
    }

    public static void glPushAttrib(int mask) {
        if (skips(compileOnly ? LISTED : 0) || depth == GlAttribs.DEPTH) return;
        saved(depth++).save(mask);
    }

    public static void glPopAttrib() {
        if (skips(compileOnly ? LISTED : 0) || depth == 0) return;
        saved(--depth).restore();
    }

    private static final class Saved {
        private int mask, unknown, deletions;
        private long switches;
        private final int[] units = new int[GlState.UNITS], textures = new int[GlState.textures.length], texEnv = new int[GlState.FIXED_UNITS];
        private int active, mode;
        private float red, green, blue, alpha;
        private int blendSrcRgb, blendDstRgb, blendSrcAlpha, blendDstAlpha, equationRgb, equationAlpha;
        private int depthFunc, alphaFunc, cullMode, polygonMode, colorMask;
        private boolean depthMask, flat;
        private float alphaRef, lineWidth, offsetFactor, offsetUnits;
        private int viewportX, viewportY, viewportWidth, viewportHeight;

        private boolean has(int bits) {
            return (mask & bits) != 0;
        }

        void save(int groups) {
            mask = groups;
            unknown = RelayState.unknown;
            deletions = RelayState.deletions;
            switches = RelayState.switches;
            if (has(GL11.GL_ENABLE_BIT | GL11.GL_TEXTURE_BIT)) System.arraycopy(RelayState.units, 0, units, 0, units.length);
            if (has(GL11.GL_TEXTURE_BIT)) {
                System.arraycopy(RelayState.textures, 0, textures, 0, textures.length);
                System.arraycopy(RelayState.texEnv, 0, texEnv, 0, texEnv.length);
            }
            active = RelayState.active;
            mode = RelayState.mode;
            red = RelayState.red;
            green = RelayState.green;
            blue = RelayState.blue;
            alpha = RelayState.alpha;
            blendSrcRgb = RelayState.blendSrcRgb;
            blendDstRgb = RelayState.blendDstRgb;
            blendSrcAlpha = RelayState.blendSrcAlpha;
            blendDstAlpha = RelayState.blendDstAlpha;
            equationRgb = RelayState.equationRgb;
            equationAlpha = RelayState.equationAlpha;
            depthFunc = RelayState.depthFunc;
            depthMask = RelayState.depthMask;
            alphaFunc = RelayState.alphaFunc;
            alphaRef = RelayState.alphaRef;
            cullMode = RelayState.cullMode;
            polygonMode = RelayState.polygonMode;
            lineWidth = RelayState.lineWidth;
            offsetFactor = RelayState.offsetFactor;
            offsetUnits = RelayState.offsetUnits;
            flat = RelayState.flat;
            colorMask = RelayState.colorMask;
            viewportX = RelayState.viewportX;
            viewportY = RelayState.viewportY;
            viewportWidth = RelayState.viewportWidth;
            viewportHeight = RelayState.viewportHeight;
        }

        void replay() {
            if (unknown != 0) {
                forget(LISTED);
                return;
            }
            RelayState.switches = switches;
            for (int i = 0; i < 2; i++) {
                RelayState.units[i] = units[i];
                RelayState.textures[i * GlState.TARGETS + GlState.T_2D] = textures[i * GlState.TARGETS + GlState.T_2D];
                RelayState.texEnv[i] = texEnv[i];
            }
            RelayState.active = active;
            RelayState.mode = mode;
            RelayState.red = red;
            RelayState.green = green;
            RelayState.blue = blue;
            RelayState.alpha = alpha;
            RelayState.blendSrcRgb = blendSrcRgb;
            RelayState.blendDstRgb = blendDstRgb;
            RelayState.blendSrcAlpha = blendSrcAlpha;
            RelayState.blendDstAlpha = blendDstAlpha;
            RelayState.equationRgb = equationRgb;
            RelayState.equationAlpha = equationAlpha;
            RelayState.depthFunc = depthFunc;
            RelayState.depthMask = depthMask;
            RelayState.alphaFunc = alphaFunc;
            RelayState.alphaRef = alphaRef;
            RelayState.cullMode = cullMode;
            RelayState.polygonMode = polygonMode;
            RelayState.lineWidth = lineWidth;
            RelayState.offsetFactor = offsetFactor;
            RelayState.offsetUnits = offsetUnits;
            RelayState.flat = flat;
            RelayState.colorMask = colorMask;
            RelayState.unknown &= ~KEYED | FRAMEBUFFER;
        }

        private void settle(int groups) {
            RelayState.unknown = RelayState.unknown & ~groups | unknown & groups;
        }

        void restore() {
            if (unknown == ALL) {
                forget(LISTED);
                return;
            }
            long changed = switches ^ RelayState.switches;
            for (long left = changed; left != 0; left &= left - 1) {
                int i = Long.numberOfTrailingZeros(left);
                if (!has(GlAttribs.CAPS[i * 2 + 1] | GL11.GL_ENABLE_BIT)) changed &= ~(1L << i);
            }
            RelayState.switches ^= changed;
            forget(unknown & SWITCHES);
            if (has(GL11.GL_CURRENT_BIT)) {
                RelayState.red = red;
                RelayState.green = green;
                RelayState.blue = blue;
                RelayState.alpha = alpha;
                settle(COLOR);
            }
            if (has(GL11.GL_LINE_BIT)) RelayState.lineWidth = lineWidth;
            if (has(GL11.GL_POLYGON_BIT)) {
                RelayState.cullMode = cullMode;
                RelayState.polygonMode = polygonMode;
                RelayState.offsetFactor = offsetFactor;
                RelayState.offsetUnits = offsetUnits;
            }
            if (has(GL11.GL_LIGHTING_BIT)) RelayState.flat = flat;
            forget(unknown & RASTER);
            if (has(GL11.GL_DEPTH_BUFFER_BIT)) {
                RelayState.depthFunc = depthFunc;
                RelayState.depthMask = depthMask;
                settle(DEPTH);
            }
            if (has(GL11.GL_VIEWPORT_BIT)) {
                RelayState.viewportX = viewportX;
                RelayState.viewportY = viewportY;
                RelayState.viewportWidth = viewportWidth;
                RelayState.viewportHeight = viewportHeight;
                settle(VIEWPORT);
            }
            if (has(GL11.GL_TRANSFORM_BIT)) {
                RelayState.mode = mode;
                forget(unknown & STACKS);
            }
            if (has(GL11.GL_COLOR_BUFFER_BIT)) {
                RelayState.alphaFunc = alphaFunc;
                RelayState.alphaRef = alphaRef;
                RelayState.blendSrcRgb = blendSrcRgb;
                RelayState.blendDstRgb = blendDstRgb;
                RelayState.blendSrcAlpha = blendSrcAlpha;
                RelayState.blendDstAlpha = blendDstAlpha;
                RelayState.equationRgb = equationRgb;
                RelayState.equationAlpha = equationAlpha;
                RelayState.colorMask = colorMask;
                settle(ALPHA | BLEND | COLOR_MASK);
            }
            if (has(GL11.GL_ENABLE_BIT | GL11.GL_TEXTURE_BIT)) {
                System.arraycopy(units, 0, RelayState.units, 0, units.length);
                settle(UNITS);
            }
            if (!has(GL11.GL_TEXTURE_BIT)) return;
            RelayState.active = active;
            System.arraycopy(textures, 0, RelayState.textures, 0, textures.length);
            System.arraycopy(texEnv, 0, RelayState.texEnv, 0, texEnv.length);
            settle(ACTIVE | TEXTURES | TEX_ENV);
            if (deletions != RelayState.deletions) forget(TEXTURES);
        }
    }

    private static void knowLists() {
        if (listsKnown) return;
        Relay.waitFor("list names");
        int size = GlLists.capacity();
        if (size > usedLists.length) usedLists = new boolean[size];
        else Arrays.fill(usedLists, false);
        firstFreeList = 1;
        for (int i = 1; i < size; i++) usedLists[i] = GlLists.calls(i) != null;
        listsKnown = true;
    }

    private static void growLists(int size) {
        if (size <= usedLists.length) return;
        int length = Math.max(size, usedLists.length * 2), before = listEffects.length;
        usedLists = Arrays.copyOf(usedLists, length);
        listEffects = Arrays.copyOf(listEffects, length);
        if (before < length) Arrays.fill(listEffects, before, length, 0);
    }

    static int takeLists(int range) {
        knowLists();
        int start = firstFreeList;
        for (int i = start; i < start + range; i++) if (i < usedLists.length && usedLists[i]) start = i + 1;
        growLists(start + range);
        Arrays.fill(usedLists, start, start + range, true);
        Arrays.fill(listEffects, start, start + range, 0);
        if (start == firstFreeList) firstFreeList += range;
        return start;
    }

    public static void glDeleteLists(int first, int range) {
        knowLists();
        int end = (int) Math.min((long) first + range, usedLists.length);
        for (int i = Math.max(first, 1); i < end; i++) {
            usedLists[i] = false;
            listEffects[i] = 0;
            firstFreeList = Math.min(firstFreeList, i);
        }
    }

    static Live live(int list) {
        return LIVE.isEmpty() ? null : LIVE.get(list);
    }

    static Live dropLive(int list) {
        return LIVE.isEmpty() ? null : LIVE.remove(list);
    }

    static final class Live {
        final Runnable part;
        final int next;
        private final int moved;
        private final Saved state = new Saved();

        private Live(Runnable part, int next, int moved) {
            this.part = part;
            this.next = next;
            this.moved = moved;
            state.save(ALL);
        }

        void enter() {
            state.replay();
            if ((unknown & STACKS) != 0) return;
            MODELVIEW.forget();
            for (int i = 0; i < moved; i++) {
                MODELVIEW.push();
                MODELVIEW.forget();
            }
        }

        void leave() {
            if ((unknown & STACKS) != 0) return;
            for (int i = 0; i < moved; i++) MODELVIEW.pop();
        }
    }

    static Object keep() {
        know(ALL);
        Saved state = new Saved();
        state.save(ALL);
        return state;
    }

    static void restore(Object state) {
        ((Saved) state).replay();
        if ((unknown & STACKS) == 0) MODELVIEW.forget();
    }

    public static void glNewList(int list, int listMode) {
        if (begun || list <= 0 || listing && (!tracing || nested) || listMode != GL11.GL_COMPILE && listMode != GL11.GL_COMPILE_AND_EXECUTE) return;
        knowLists();
        growLists(list + 1);
        if (tracing) {
            outerName = listName;
            outerEffects = effects;
            outerDepth = listDepth;
            nested = true;
        }
        listing = true;
        compileOnly = listMode == GL11.GL_COMPILE;
        listName = list;
        effects = listDepth = 0;
    }

    public static void glEndList() {
        if (!listing || begun || tracing && !nested) return;
        finish(listName, 0);
        listing = compileOnly = false;
        if (!tracing) return;
        nested = false;
        listing = true;
        listName = outerName;
        effects = outerEffects;
        listDepth = outerDepth;
    }

    private static void finish(int name, int without) {
        int found = effects & ~without;
        if (listDepth != 0) found |= STACKS;
        if (name <= 0) return;
        usedLists[name] = true;
        listEffects[name] = found;
    }

    static void startTrace(int list) {
        tracing = listing = true;
        compileOnly = false;
        listName = list;
        effects = listDepth = 0;
    }

    static void pauseTrace(boolean paused) {
        if (tracing) listing = !paused;
    }

    static boolean isTracing() {
        return tracing;
    }

    static boolean isRecording() {
        return tracing && listing && !nested;
    }

    static void splitTrace(Runnable part, int next) {
        if (listName > 0) LIVE.put(listName, new Live(part, next, listDepth));
        listName = next;
    }

    static void stopTrace() {
        int without = (effects & OTHER_UNITS) != 0 ? KEYED & ~(UNITS | TEXTURES) : KEYED;
        finish(listName, without | OTHER_UNITS);
        tracing = listing = false;
        listName = 0;
    }

    public static void glCallList(int list) {
        if (list <= 0) return;
        int found = list < listEffects.length ? listEffects[list] : 0;
        if (found == 0) return;
        if (listing) {
            effects |= (found & MATRIX) != 0 && listDepth > 0 ? found & ~MATRIX : found;
            if (compileOnly) return;
        }
        if ((found & MATRIX) != 0 && (found & STACKS) == 0 && (unknown & STACKS) == 0) {
            MatrixLog log = log();
            if (log != null) log.forget();
        }
        forget(found & ~(MATRIX | OTHER_UNITS));
    }

    public static void nglCallLists(int count, int type, long lists) {
        if (listing) effects |= LISTED;
        if (!compileOnly) forget(LISTED);
    }
}
