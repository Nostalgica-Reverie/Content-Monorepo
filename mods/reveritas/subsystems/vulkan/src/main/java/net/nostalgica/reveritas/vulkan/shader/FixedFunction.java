package net.nostalgica.reveritas.vulkan.shader;

import java.util.HashMap;
import java.util.concurrent.FutureTask;
import net.nostalgica.reveritas.vulkan.gl.Dirty;
import net.nostalgica.reveritas.vulkan.gl.GlProgram;
import net.nostalgica.reveritas.vulkan.gl.GlState;
import net.nostalgica.reveritas.vulkan.gl.PipelineWarmup;
import net.nostalgica.reveritas.vulkan.vk.Frames;
import net.nostalgica.reveritas.vulkan.vk.Ring;
import net.nostalgica.reveritas.vulkan.vk.Vk;

/** Turns fixed-function state into programs and uniform data. */
public final class FixedFunction {
    private static final class Entry {
        final long global, unit0, unit1, unit2, unit3;
        final GlProgram program;
        final Entry next;

        Entry(FixedKey key, GlProgram program, Entry next) {
            global = key.global;
            unit0 = key.units[0];
            unit1 = key.units[1];
            unit2 = key.units[2];
            unit3 = key.units[3];
            this.program = program;
            this.next = next;
        }

        boolean matches(FixedKey key) {
            return global == key.global && unit0 == key.units[0] && unit1 == key.units[1] && unit2 == key.units[2] && unit3 == key.units[3];
        }
    }

    private static final int KEY_BITS = Dirty.PROGRAM | Dirty.FIXED | Dirty.DESCRIPTORS;
    private static final Entry[] TABLE = new Entry[256];
    private static final FixedKey KEY = new FixedKey();
    /** Programs of earlier sessions by key text, until the game draws with them. */
    private static final HashMap<String, FutureTask<GlProgram>> PREPARED = new HashMap<>();
    private static Entry last;
    private static int lastArguments = -1;

    private static long blockBuffer, blockOffset, blockSerial;
    private static float blockLineWidth, blockPointSize, blockFogStart, blockFogEnd, blockFogDensity;
    private static int blockWidth, blockHeight;

    private FixedFunction() {
    }

    /**
     * Program for the current fixed-function state. Cheap when nothing changed, so call it whenever any of the PROGRAM,
     * FIXED, DESCRIPTORS or VERTEX dirty bits is set, before clearing them.
     *
     * @param arrays bit per Attr source that is fed by an array; other sources read the push constants
     * @param wideLines whether to use the variant that expands instance-rate line segments into quads
     * @param instanced whether the draw needs the first instance itself, so it can't select the matrices
     */
    public static GlProgram program(int arrays, boolean wideLines, boolean points, boolean instanced) {
        int arguments = arrays & 0x1FFF0000 | (wideLines ? 1 : 0) | (points ? 2 : 0) | (instanced ? 4 : 0);
        if ((GlState.dirty & KEY_BITS) == 0 && arguments == lastArguments) return last.program;
        KEY.build(arrays, wideLines, points, instanced);
        lastArguments = arguments;
        if (last != null && last.matches(KEY)) return last.program;
        int slot = KEY.hash() & TABLE.length - 1;
        for (Entry entry = TABLE[slot]; entry != null; entry = entry.next) {
            if (entry.matches(KEY)) {
                last = entry;
                return entry.program;
            }
        }
        FutureTask<GlProgram> prepared = PREPARED.remove(KEY.text());
        GlProgram program = prepared == null ? null : PipelineWarmup.join(prepared);
        last = TABLE[slot] = new Entry(KEY, program == null ? create(KEY) : program, TABLE[slot]);
        return last.program;
    }

    /** Task that builds the program for the text of a key. It may run on any thread. */
    public static FutureTask<GlProgram> prepare(String key) {
        FixedKey parsed = FixedKey.parse(key);
        return PREPARED.computeIfAbsent(key, missing -> new FutureTask<>(() -> create(parsed)));
    }

    static GlProgram create(FixedKey key) {
        FixedShaders generator = new FixedShaders(key);
        LinkedShaders shaders = generator.generate();
        try {
            GlProgram program = ProgramBuilder.build(0, shaders);
            program.wideLines = generator.wideLines;
            program.identity += ':' + key.text();
            return program;
        } catch (GlslException e) {
            throw new IllegalStateException("Generated shader does not compile: " + e.getMessage() + shaders.vertex + shaders.fragment);
        }
    }

    /** See GlPrograms.destroy. */
    public static void destroy() {
        for (int i = 0; i < TABLE.length; i++) {
            for (Entry entry = TABLE[i]; entry != null; entry = entry.next) ProgramBuilder.destroy(entry.program);
            TABLE[i] = null;
        }
        last = null;
        lastArguments = -1;
        blockSerial = 0;
    }

    /** Writes the fixed-function block for the current state into the ring. Result in Ring.buffer and Ring.offset. */
    public static void uploadBlock() {
        boolean same = blockSerial == Frames.serial && (GlState.dirty & (Dirty.FIXED | Dirty.CONSTANTS)) == 0
                && blockWidth == GlState.viewportWidth && blockHeight == GlState.viewportHeight && blockLineWidth == GlState.lineWidth;
        if (!same) same = blockSerial == Frames.serial && (GlState.dirty & Dirty.FIXED) == 0 && constantsMatch();
        if (same) {
            Ring.buffer = blockBuffer;
            Ring.offset = blockOffset;
            return;
        }
        FixedBlock.write(Ring.alloc(FixedBlock.SIZE, Math.max(16, Vk.minUniformAlignment)));
        blockBuffer = Ring.buffer;
        blockOffset = Ring.offset;
        blockSerial = Frames.serial;
        blockWidth = GlState.viewportWidth;
        blockHeight = GlState.viewportHeight;
        blockLineWidth = GlState.lineWidth;
        blockPointSize = GlState.pointSize;
        blockFogStart = GlState.fogStart;
        blockFogEnd = GlState.fogEnd;
        blockFogDensity = GlState.fogDensity;
        System.arraycopy(GlState.texCoord, 8, BLOCK_TEXCOORDS, 0, 24);
    }

    private static final float[] BLOCK_TEXCOORDS = new float[24];

    /** Most CONSTANTS changes are the current color, which is not in the block. */
    private static boolean constantsMatch() {
        if (blockWidth != GlState.viewportWidth || blockHeight != GlState.viewportHeight || blockLineWidth != GlState.lineWidth
                || blockPointSize != GlState.pointSize || blockFogStart != GlState.fogStart || blockFogEnd != GlState.fogEnd
                || blockFogDensity != GlState.fogDensity)
            return false;
        for (int i = 0; i < 24; i++) if (BLOCK_TEXCOORDS[i] != GlState.texCoord[8 + i]) return false;
        return true;
    }

    public static int blockSize() {
        return FixedBlock.SIZE;
    }

    /**
     * GLSL for programs without a vertex shader.
     * shortcut: no lighting or texgen, generate it from FixedShaders when a mod combines those with a lone fragment shader.
     */
    static String fallbackVertex(GlslShader fragment) {
        StringBuilder out = new StringBuilder("#version 120\nvoid main() {\ngl_Position = ftransform();\ngl_FrontColor = gl_Color;\n");
        if (fragment.referenced.contains("gl_FogFragCoord")) out.append("gl_FogFragCoord = abs((gl_ModelViewMatrix * gl_Vertex).z);\n");
        if (fragment.referenced.contains("gl_TexCoord")) {
            for (int i = 0; i < 2; i++) out.append("gl_TexCoord[").append(i).append("] = gl_TextureMatrix[").append(i).append("] * gl_MultiTexCoord").append(i).append(";\n");
        }
        return out.append("}\n").toString();
    }

    /** Base format class of a texture: 0 with color and alpha, 1 without alpha, 2 alpha only. */
    static int textureClass(int internalFormat) {
        return switch (internalFormat) {
            case 0x1906, 0x803B, 0x803C, 0x803D, 0x803E -> 2;
            // RED, RGB, LUMINANCE, SRGB and depth formats, sized or not.
            case 1, 3, 0x1903, 0x1907, 0x1909, 0x2A10, 0x803F, 0x8040, 0x8041, 0x8042, 0x804F, 0x8050, 0x8051, 0x8052, 0x8053, 0x8054,
                    0x8227, 0x8229, 0x822A, 0x822B, 0x822D, 0x822E, 0x822F, 0x8230, 0x8815, 0x881B, 0x83F0, 0x8C3A, 0x8C3D, 0x8C40, 0x8C41, 0x8C46, 0x8C47,
                    0x1902, 0x81A5, 0x81A6, 0x81A7, 0x8CAC, 0x88F0, 0x8CAD ->
                1;
            default -> 0;
        };
    }

    static final int IDENTITY = 0, AFFINE = 1, PROJECTIVE = 2, LIGHTMAP = 3;

    static int matrixClass(float[] m) {
        if (m[3] != 0f || m[7] != 0f || m[11] != 0f || m[15] != 1f) return PROJECTIVE;
        if (m[1] != 0f || m[2] != 0f || m[4] != 0f || m[6] != 0f || m[8] != 0f || m[9] != 0f) return AFFINE;
        if (m[0] == 1f && m[5] == 1f && m[10] == 1f && m[12] == 0f && m[13] == 0f && m[14] == 0f) return IDENTITY;
        // The matrix Minecraft always uses for the lightmap; as a constant it saves reading the block for most of the world.
        return m[0] == 0.00390625f && m[5] == 0.00390625f && m[12] == 0.03125f && m[13] == 0.03125f ? LIGHTMAP : AFFINE;
    }

    static boolean hasArray(int arrays, int source) {
        return (arrays >> source & 1) != 0;
    }
}
