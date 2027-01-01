package net.nostalgica.reveritas.vulkan.gl;

import static org.lwjgl.system.MemoryUtil.memCopy;
import static org.lwjgl.system.MemoryUtil.memGetAddress;
import static org.lwjgl.system.MemoryUtil.memGetByte;
import static org.lwjgl.system.MemoryUtil.memGetDouble;
import static org.lwjgl.system.MemoryUtil.memGetFloat;
import static org.lwjgl.system.MemoryUtil.memGetInt;
import static org.lwjgl.system.MemoryUtil.memGetLong;
import static org.lwjgl.system.MemoryUtil.memGetShort;
import static org.lwjgl.system.MemoryUtil.memPutFloat;
import static org.lwjgl.system.MemoryUtil.memPutInt;
import static org.lwjgl.system.MemoryUtil.memPutLong;
import static org.lwjgl.system.MemoryUtil.memPutShort;
import static org.lwjgl.system.MemoryUtil.nmemAllocChecked;
import static org.lwjgl.system.MemoryUtil.nmemCalloc;

import java.util.Arrays;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL14C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.vulkan.EXTExtendedDynamicState;
import org.lwjgl.vulkan.EXTIndexTypeUint8;
import org.lwjgl.vulkan.EXTMultiDraw;
import org.lwjgl.vulkan.KHRPushDescriptor;
import org.lwjgl.vulkan.VK12;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.lwjgl.vulkan.VkDrawIndexedIndirectCommand;
import org.lwjgl.vulkan.VkMultiDrawIndexedInfoEXT;
import org.lwjgl.vulkan.VkRect2D;
import org.lwjgl.vulkan.VkViewport;
import net.nostalgica.reveritas.vulkan.shader.FixedFunction;
import net.nostalgica.reveritas.vulkan.shader.PushConstants;
import net.nostalgica.reveritas.vulkan.vk.Frames;
import net.nostalgica.reveritas.vulkan.vk.Memory;
import net.nostalgica.reveritas.vulkan.vk.Ring;
import net.nostalgica.reveritas.vulkan.vk.Vk;

public final class GlDraw {
    private static final int MAX_GROUPS = 32;
    private static final int DESCRIPTOR = 24;
    private static final int MAX_DESCRIPTORS = 128;
    private static final int MAX_STRIDE = 2048;

    private static final long PUSH = nmemCalloc(1, PushConstants.SIZE);
    private static final long DESCRIPTORS = nmemCalloc(MAX_DESCRIPTORS, DESCRIPTOR);
    private static final long PUSHED = nmemCalloc(MAX_DESCRIPTORS, DESCRIPTOR);
    private static final long BIND_BUFFERS = nmemCalloc(MAX_GROUPS, 8);
    private static final long BIND_OFFSETS = nmemCalloc(MAX_GROUPS, 8);
    private static final int MAX_MULTI = 1024;
    private static final int MAX_INDIRECT = 65535;
    private static final long MULTI = nmemCalloc(MAX_MULTI, VkMultiDrawIndexedInfoEXT.SIZEOF);
    private static final VkViewport.Buffer VIEWPORT = VkViewport.calloc(1);
    private static final VkRect2D.Buffer SCISSOR = VkRect2D.calloc(1);

    private static VkCommandBuffer recorded;
    private static long boundPipeline;
    private static int boundTopology;
    private static boolean pipelineStale;
    private static long boundIndexBuffer, boundIndexOffset;
    private static int boundIndexType;
    private static GlProgram pushedProgram;
    private static final long[] boundBuffers = new long[MAX_GROUPS];
    private static final long[] boundOffsets = new long[MAX_GROUPS];
    private static int cullMode, frontFace, depthBits, stencilBits;
    private static float biasUnits, biasFactor, lineWidth;

    private static GlProgram program;
    private static GlVertexArray vertexArray;
    private static int arrayMask, layoutVersion, variant;
    private static int layoutId, topologyClass;
    private static boolean perDrawVertices;
    private static int vertexOffset;
    private static float fixedPointSize, fixedLineWidth;

    private static long matrixBuffer, matrixOffset;
    private static boolean matricesValid;
    private static long slotsAddress, slotsBuffer, slotsOffset;
    private static int slot;
    private static boolean slotValid;
    private static long posesAddress, posesBuffer, posesOffset;
    private static int nextPose, neededPoses;
    private static boolean poses, storedPoses;
    private static boolean mvpPushed;
    private static boolean instanced;

    private static final GlBuffer[] groupBuffer = new GlBuffer[MAX_GROUPS];
    private static final long[] groupBase = new long[MAX_GROUPS];
    private static final int[] groupStride = new int[MAX_GROUPS];
    private static final int[] groupDivisor = new int[MAX_GROUPS];
    private static final int[] groupSpan = new int[MAX_GROUPS];
    private static final long[] groupVk = new long[MAX_GROUPS];
    private static final int[] locationGroup = new int[MAX_GROUPS];
    private static final long[] locationPointer = new long[MAX_GROUPS];
    private static final int[] locationFormat = new int[MAX_GROUPS];
    private static final int[] layoutData = new int[1 + MAX_GROUPS * 4];
    private static final int[] lastLayout = new int[1 + MAX_GROUPS * 4];
    private static int lastLayoutLength;
    private static int groupCount;

    private static VertexLayout heldLayout;
    private static boolean heldLetters;
    private static int heldMode, heldCount, heldStart, heldInstance;
    private static long heldEnd, heldPosition;
    private static int storedCount;
    private static GlVertexArray storedArray;
    private static boolean storedFlat, storedLetters;
    private static long storedTarget, storedBuffer, storedOffset;
    private static final int MIN_INDIRECT = 4;
    private static final long STORED = nmemCalloc(Matrices.SLOTS, VkDrawIndexedIndirectCommand.SIZEOF);
    private static long verticesPosition;

    static final int SMALL_VERTICES = 65536;
    private static long quadIndices, stripIndices, fanIndices;
    private static long bigQuadIndices, bigQuadAllocation;
    private static int bigQuadVertices;

    private static long dummyBuffer;

    private GlDraw() {
    }

    public static void destroy() {
        PipelineWarmup.stop();
    }

    static final VertexLayout LETTER = VertexLayout.POSITION.with(Attr.TEXCOORD0, 2);
    static final VertexLayout LETTERS = LETTER.with(Attr.COLOR, 4);
    private static final int LETTERS_COLOR = LETTERS.offsets[Attr.COLOR], LETTERS_COORDINATES = LETTERS.offsets[Attr.TEXCOORD0];
    private static final int MAX_LETTERS = 16;
    private static final long LETTER_VERTICES = nmemAllocChecked(MAX_LETTERS * 4L * LETTERS.stride);
    private static boolean letters;
    private static GlTexture lettersTexture;

    private static int corner(int mode, int vertex) {
        return mode != GL11.GL_QUADS ? vertex : (GlState.flatShade ? 0x2310 : 0x1203) >> vertex * 4 & 3;
    }

    private static boolean letters(VertexLayout layout, int mode, int count, long data) {
        if (layout != LETTER || (count & 3) != 0 || count > MAX_LETTERS * 4 || mode != GL11.GL_QUADS && (mode != GL11C.GL_TRIANGLE_STRIP || count != 4)) return false;
        if (GlState.program != null || !isEvenlyLit() || GlState.textureEnabled[0] != 1 << GlState.T_2D) return false;
        int coordinates = LETTER.offsets[Attr.TEXCOORD0];
        for (int i = 0; i < count; i++) {
            long from = data + (long) (i & -4 | corner(mode, i & 3)) * LETTER.stride, to = LETTER_VERTICES + (long) i * LETTERS.stride;
            memPutFloat(to, memGetFloat(from));
            memPutFloat(to + 4, memGetFloat(from + 4));
            memPutFloat(to + 8, memGetFloat(from + 8));
            memPutFloat(to + LETTERS_COORDINATES, memGetFloat(from + coordinates));
            memPutFloat(to + LETTERS_COORDINATES + 4, memGetFloat(from + coordinates + 4));
            putVec4(to + LETTERS_COLOR, GlState.colorR, GlState.colorG, GlState.colorB, GlState.colorA);
        }
        lettersTexture = GlState.textures[GlState.T_2D];
        letters = true;
        immediate(LETTERS, GL11C.GL_TRIANGLE_STRIP, count, LETTER_VERTICES);
        letters = false;
        return true;
    }

    private static boolean isEvenlyLit() {
        if (!GlState.lighting) return true;
        if (GlState.lightModelLocalViewer) return false;
        for (int left = GlState.lightEnabled & 0xFF; left != 0; left &= left - 1) {
            float[] light = GlState.lights[Integer.numberOfTrailingZeros(left)];
            if (light[3] != 0f || light[23] != 180f) return false;
        }
        return true;
    }

    static boolean fitsLine(int count) {
        return count * 4 <= SMALL_VERTICES && GlState.program == null && isEvenlyLit() && GlState.textureEnabled[0] == 1 << GlState.T_2D;
    }

    static boolean line(long data, int count) {
        if (!fitsLine(count)) return false;
        lettersTexture = GlState.textures[GlState.T_2D];
        letters = true;
        immediate(LETTERS, GL11C.GL_TRIANGLE_STRIP, count * 4, data);
        letters = false;
        return true;
    }

    private static boolean boxVertices(GlVertexArray vertices, int mode, int first, int count) {
        if (mode != GL11.GL_QUADS || count < 4 || count > MAX_LETTERS * 4 || (count & 3) != 0) return false;
        if (GlState.program != null || GlState.lighting || GlState.textureEnabled[0] != 0 || GlState.texGenEnabled[0] != 0) return false;
        if (lettersTexture == null || lettersTexture != GlState.textures[GlState.T_2D] || GlState.texEnv[0][0] != GL11.GL_MODULATE) return false;
        int enabled = vertices.enabled & ~(1 << Attr.TEXCOORD0);
        boolean colors = enabled == (1 << Attr.VERTEX | 1 << Attr.COLOR);
        if (!colors && enabled != 1 << Attr.VERTEX || !FixedFunction.isIdentity(Matrices.texture[0])) return false;
        if (vertices.buffer[Attr.VERTEX] != null || vertices.type[Attr.VERTEX] != GL11C.GL_FLOAT || vertices.size[Attr.VERTEX] != 3 || vertices.divisor[Attr.VERTEX] != 0) return false;
        if (colors && (vertices.buffer[Attr.COLOR] != null || vertices.type[Attr.COLOR] != GL11C.GL_UNSIGNED_BYTE || vertices.size[Attr.COLOR] != 4
                || !vertices.normalized[Attr.COLOR] || vertices.divisor[Attr.COLOR] != 0)) return false;
        int stride = vertices.stride[Attr.VERTEX], colorStride = vertices.stride[Attr.COLOR];
        long positions = vertices.pointer[Attr.VERTEX] + (long) first * stride, color = vertices.pointer[Attr.COLOR] + (long) first * colorStride;
        for (int i = 0; colors && i < count; i++) {
            if (memGetInt(color + (long) i * colorStride) != memGetInt(color + (long) (i & -4) * colorStride)) return false;
        }
        for (int i = 0; i < count; i++) {
            long from = positions + (long) (i & -4 | corner(mode, i & 3)) * stride, to = LETTER_VERTICES + (long) i * LETTERS.stride;
            memPutFloat(to, memGetFloat(from));
            memPutFloat(to + 4, memGetFloat(from + 4));
            memPutFloat(to + 8, memGetFloat(from + 8));
            memPutFloat(to + LETTERS_COORDINATES, FixedFunction.UNTEXTURED);
            memPutFloat(to + LETTERS_COORDINATES + 4, FixedFunction.UNTEXTURED);
            if (colors) {
                long at = color + (long) i * colorStride;
                putVec4(to + LETTERS_COLOR, GlCurrent.unorm8(memGetByte(at)), GlCurrent.unorm8(memGetByte(at + 1)), GlCurrent.unorm8(memGetByte(at + 2)), GlCurrent.unorm8(memGetByte(at + 3)));
            } else {
                putVec4(to + LETTERS_COLOR, GlState.colorR, GlState.colorG, GlState.colorB, GlState.colorA);
            }
        }
        return true;
    }

    private static boolean boxes(GlVertexArray vertices, int mode, int first, int count) {
        if (!boxVertices(vertices, mode, first, count)) return false;
        GlState.textureEnabled[0] = 1 << GlState.T_2D;
        letters = true;
        immediate(LETTERS, GL11C.GL_TRIANGLE_STRIP, count, LETTER_VERTICES);
        letters = false;
        GlState.textureEnabled[0] = 0;
        GlState.dirty |= Dirty.SWITCHES;
        return true;
    }

    static void immediate(VertexLayout layout, int mode, int count, long data) {
        if (!letters && letters(layout, mode, count, data)) return;
        long bytes = (long) count * layout.stride;
        if (joinsHeld(layout, mode, count)) {
            long target = Ring.extend(boundBuffers[0], heldEnd, bytes);
            if (target != 0) {
                memCopy(data, target, bytes);
                heldCount += count;
                heldEnd += bytes;
                heldPosition = Ring.position();
                return;
            }
        }
        GlVertexArray vertices = layout.client(data);
        boolean joinable = mode == GL11.GL_QUADS && count <= SMALL_VERTICES || mode == GL11C.GL_TRIANGLE_STRIP && (letters || count == 4);
        if (!joinable || GlState.program != null || !letters && isFlat(layout)) {
            arrays(vertices, mode, 0, count, 1, 0);
            return;
        }
        instanced = false;
        if (!prepare(vertices, Pipelines.TRIANGLES, 0, count, false)) return;
        topology(VK12.VK_PRIMITIVE_TOPOLOGY_TRIANGLE_LIST);
        if (mode == GL11.GL_QUADS) bindQuadIndices(count);
        else bindIndices(stripIndices(), 0, VK12.VK_INDEX_TYPE_UINT16);
        heldLayout = layout;
        heldLetters = letters;
        heldMode = mode;
        heldCount = count;
        heldStart = vertexOffset;
        heldInstance = firstInstance(0);
        heldEnd = boundOffsets[0] + (long) vertexOffset * layout.stride + bytes;
        heldPosition = Ring.position();
        if (groupCount != 1 || groupSpan[0] != layout.stride || verticesPosition != heldPosition) flushHeld();
    }

    private static boolean isFlat(VertexLayout layout) {
        return GlState.flatShade && (GlState.lighting || (layout.enabled >> Attr.COLOR & 1) != 0);
    }

    @SuppressWarnings("ReferenceEquality")
    private static boolean joinsHeld(VertexLayout layout, int mode, int count) {
        if (heldCount == 0) return false;
        if (GlState.dirty != Dirty.ALL) Settings.settle();
        if (layout != heldLayout || letters != heldLetters || mode != heldMode || mode == GL11C.GL_TRIANGLE_STRIP && !letters && count != 4 || heldCount + count > SMALL_VERTICES) return false;
        int dirty = GlState.dirty & ~(letters ? Dirty.SWITCHES | Dirty.VERTEX : 0);
        if ((dirty & ~(Dirty.CONSTANTS | Dirty.FIXED)) != 0 || (dirty & Dirty.FIXED) != 0 && program.usesFixed) return false;
        if (Frames.cmd != recorded || heldPosition != Ring.position() || !letters && isFlat(layout) || !Passes.current()) return false;
        return (dirty & Dirty.CONSTANTS) == 0 || pushedConstantsMatch(layout.enabled);
    }

    private static boolean pushedConstantsMatch(int enabled) {
        long color = PUSH + PushConstants.COLOR, normal = PUSH + PushConstants.NORMAL;
        if ((enabled >> Attr.COLOR & 1) == 0 && (memGetFloat(color) != GlState.colorR || memGetFloat(color + 4) != GlState.colorG || memGetFloat(color + 8) != GlState.colorB || memGetFloat(color + 12) != GlState.colorA)) return false;
        if (memGetFloat(normal) != GlState.normalX || memGetFloat(normal + 4) != GlState.normalY || memGetFloat(normal + 8) != GlState.normalZ || memGetFloat(normal + 12) != GlState.alphaRef) return false;
        for (int i = 0; i < 8; i++) {
            if ((enabled >> Attr.TEXCOORD0 + i / 4 & 1) == 0 && memGetFloat(PUSH + PushConstants.TEXCOORD0 + i * 4L) != GlState.texCoord[i]) return false;
        }
        return true;
    }

    static void stored(GlVertexArray vertices, int mode, int first, int count) {
        if (mode != GL11.GL_QUADS || count > SMALL_VERTICES || GlState.program != null) {
            arrays(vertices, mode, first, count, 1, 0);
            return;
        }
        if (count < 4) return;
        if (joinsStored(vertices)) {
            if ((GlState.dirty & Dirty.MATRIX) != 0) {
                matricesValid = slotValid = mvpPushed = false;
                slot();
                GlState.dirty &= ~Dirty.MATRIX;
            }
            store(first, count, firstInstance(0));
            return;
        }
        instanced = false;
        if (!prepare(vertices, Pipelines.TRIANGLES, first, count, false)) return;
        topology(VK12.VK_PRIMITIVE_TOPOLOGY_TRIANGLE_LIST);
        bindQuadIndices(count);
        storedArray = vertices;
        storedFlat = GlState.flatShade;
        storedLetters = letters;
        storedPoses = false;
        store(first, count, firstInstance(0));
        if (perDrawVertices || !program.usesMatrixSlots) flushHeld();
    }

    static void storedLetters(GlVertexArray vertices, int first, int count, boolean boxes) {
        int enabled = GlState.textureEnabled[0];
        boolean switches = boxes && enabled != 1 << GlState.T_2D;
        if (switches) {
            GlState.textureEnabled[0] = 1 << GlState.T_2D;
            GlState.dirty |= Dirty.SWITCHES;
        }
        letters = true;
        stored(vertices, GL11.GL_QUADS, first, count);
        letters = false;
        if (switches) {
            GlState.textureEnabled[0] = enabled;
            GlState.dirty |= Dirty.SWITCHES;
        }
    }

    static void posed(VertexLayout.Draw[] draws, long parts, int count) {
        poses = true;
        neededPoses = count;
        long written = 0;
        int first = 0;
        for (int i = 0; i < count; i++) {
            VertexLayout.Draw draw = draws[i];
            if (draw == null) continue;
            if (joinsStored(draw.array)) {
                if ((GlState.dirty & Dirty.MATRIX) != 0) {
                    matricesValid = slotValid = mvpPushed = false;
                    slot();
                    GlState.dirty &= ~Dirty.MATRIX;
                }
            } else {
                instanced = false;
                if (nextPose + neededPoses > ModelParts.POSES) GlState.dirty |= Dirty.DESCRIPTORS;
                if (!prepare(draw.array, Pipelines.TRIANGLES, draw.first, draw.count, false)) break;
                topology(VK12.VK_PRIMITIVE_TOPOLOGY_TRIANGLE_LIST);
                bindQuadIndices(draw.count);
                storedArray = draw.array;
                storedFlat = GlState.flatShade;
                storedLetters = false;
                storedPoses = true;
            }
            if (posesAddress != written) {
                written = posesAddress;
                first = nextPose;
                nextPose += count;
                neededPoses = 0;
                ModelParts.putPoses(parts, count, written, first, slot);
            }
            store(draw.first, draw.count, first + i);
            if (perDrawVertices) flushHeld();
        }
        poses = false;
    }

    private static boolean poseRoom() {
        if (posesAddress != 0 && nextPose + neededPoses <= ModelParts.POSES) return false;
        posesAddress = Ring.alloc((long) ModelParts.POSES * ModelParts.POSE_SIZE, Vk.minUniformAlignment);
        posesBuffer = Ring.buffer;
        posesOffset = Ring.offset;
        nextPose = 0;
        return true;
    }

    private static void store(int first, int count, int instance) {
        if (storedCount == MIN_INDIRECT - 1 && Vk.indirectInstances) {
            storedTarget = Ring.alloc((long) Matrices.SLOTS * VkDrawIndexedIndirectCommand.SIZEOF, 4);
            storedBuffer = Ring.buffer;
            storedOffset = Ring.offset;
        }
        long at = STORED + (long) storedCount++ * VkDrawIndexedIndirectCommand.SIZEOF;
        memPutInt(at, count / 4 * 6);
        memPutInt(at + 4, 1);
        memPutInt(at + 8, 0);
        memPutInt(at + 12, first + vertexOffset);
        memPutInt(at + 16, instance);
    }

    @SuppressWarnings("ReferenceEquality")
    private static boolean joinsStored(GlVertexArray vertices) {
        if (storedCount == 0) return false;
        if (GlState.dirty != Dirty.ALL) Settings.settle();
        if (storedCount == Matrices.SLOTS || vertices != storedArray || GlState.flatShade != storedFlat || letters != storedLetters || poses != storedPoses) return false;
        if (poses && nextPose + neededPoses > ModelParts.POSES) return false;
        int dirty = GlState.dirty & ~(letters ? Dirty.SWITCHES | Dirty.VERTEX : 0);
        if ((dirty & ~(Dirty.MATRIX | Dirty.CONSTANTS | Dirty.FIXED)) != 0 || (dirty & Dirty.FIXED) != 0 && program.usesFixed) return false;
        if ((dirty & Dirty.MATRIX) != 0 && slot + 1 == Matrices.SLOTS) return false;
        if (Frames.cmd != recorded || !Passes.current()) return false;
        return (dirty & Dirty.CONSTANTS) == 0 || pushedConstantsMatch(vertices.enabled);
    }

    private static void flushStored() {
        int count = storedCount;
        storedCount = 0;
        if (count >= MIN_INDIRECT && Vk.indirectInstances) {
            memCopy(STORED, storedTarget, (long) count * VkDrawIndexedIndirectCommand.SIZEOF);
            VK12.vkCmdDrawIndexedIndirect(recorded, storedBuffer, storedOffset, count, VkDrawIndexedIndirectCommand.SIZEOF);
            return;
        }
        for (int i = 0; i < count; i++) {
            long at = STORED + (long) i * VkDrawIndexedIndirectCommand.SIZEOF;
            VK12.vkCmdDrawIndexed(recorded, memGetInt(at), 1, 0, memGetInt(at + 12), memGetInt(at + 16));
        }
    }

    static void flushHeld() {
        if (storedCount != 0) flushStored();
        int count = heldCount;
        if (count == 0) return;
        heldCount = 0;
        VK12.vkCmdDrawIndexed(recorded, count / 4 * 6, 1, 0, heldStart, heldInstance);
    }

    public static void arrays(GlVertexArray vertices, int mode, int first, int count, int instances, int baseInstance) {
        if (count <= 0 || instances <= 0) return;
        if (wideLines(mode)) {
            wideLineArrays(vertices, mode, first, count);
            return;
        }
        instanced = instanced(vertices, instances, baseInstance);
        if (!prepare(vertices, topologyClass(mode), first, count, false)) return;
        baseInstance = firstInstance(baseInstance);
        VkCommandBuffer cmd = Frames.cmd;
        int start = first + vertexOffset;
        switch (mode) {
            case GL11.GL_QUADS -> {
                topology(VK12.VK_PRIMITIVE_TOPOLOGY_TRIANGLE_LIST);
                bindQuadIndices(count);
                VK12.vkCmdDrawIndexed(cmd, count / 4 * 6, instances, 0, start, baseInstance);
            }
            case GL11C.GL_TRIANGLE_FAN, GL11.GL_POLYGON -> {
                if (count < 3) return;
                topology(VK12.VK_PRIMITIVE_TOPOLOGY_TRIANGLE_LIST);
                if (count <= SMALL_VERTICES) {
                    bindIndices(fanIndices(), 0, VK12.VK_INDEX_TYPE_UINT16);
                } else {
                    long indices = Ring.alloc((count - 2) * 12L, 4);
                    for (int i = 0; i < count - 2; i++) putTriangle(indices + i * 12L, i + 2, 0, i + 1);
                    bindIndices(Ring.buffer, Ring.offset, VK12.VK_INDEX_TYPE_UINT32);
                }
                VK12.vkCmdDrawIndexed(cmd, (count - 2) * 3, instances, 0, start, baseInstance);
            }
            case GL11C.GL_LINE_LOOP -> {
                if (flatLines(mode)) {
                    drawFlatLines(cmd, mode, count, instances, start, baseInstance);
                    return;
                }
                topology(VK12.VK_PRIMITIVE_TOPOLOGY_LINE_STRIP);
                long indices = Ring.alloc((count + 1) * 4L, 4);
                for (int i = 0; i < count; i++) memPutInt(indices + i * 4L, i);
                memPutInt(indices + count * 4L, 0);
                bindIndices(Ring.buffer, Ring.offset, VK12.VK_INDEX_TYPE_UINT32);
                VK12.vkCmdDrawIndexed(cmd, count + 1, instances, 0, start, baseInstance);
            }
            default -> {
                if (flatLines(mode)) {
                    drawFlatLines(cmd, mode, count, instances, start, baseInstance);
                    return;
                }
                topology(listTopology(mode));
                if (flatTriangles(mode)) {
                    int triangles = mode == GL11C.GL_TRIANGLES ? count / 3 : count - 2;
                    if (triangles <= 0) return;
                    long indices = Ring.alloc(triangles * 12L, 4);
                    for (int i = 0; i < triangles; i++) putFlatTriangle(indices + i * 12L, mode, i);
                    topology(VK12.VK_PRIMITIVE_TOPOLOGY_TRIANGLE_LIST);
                    bindIndices(Ring.buffer, Ring.offset, VK12.VK_INDEX_TYPE_UINT32);
                    VK12.vkCmdDrawIndexed(cmd, triangles * 3, instances, 0, start, baseInstance);
                    return;
                }
                VK12.vkCmdDraw(cmd, count, instances, start, baseInstance);
            }
        }
    }

    public static void elements(GlVertexArray vertices, int mode, int count, int type, long indices, int instances, int baseVertex, int baseInstance) {
        if (count <= 0 || instances <= 0) return;
        GlBuffer buffer = vertices.elementBuffer;
        if (buffer == null && indices == 0) return;
        int size = indexSize(type);
        if (GlFixed.primitiveRestart || GlFixed.primitiveRestartFixedIndex) {
            restarting(vertices, mode, count, type, indices, instances, baseVertex, baseInstance);
            return;
        }
        boolean rewrite = mode == GL11.GL_QUADS || mode == GL11C.GL_TRIANGLE_FAN || mode == GL11.GL_POLYGON || mode == GL11C.GL_LINE_LOOP || flatTriangles(mode) || flatLines(mode)
                || size == 1 && !Vk.indexUint8 || buffer != null && indices % size != 0;
        int first = 0;
        int vertexCount = 0;
        if (needsRange(vertices)) {
            long data = buffer == null ? indices : GlBuffers.readable(buffer) + indices;
            int min = Integer.MAX_VALUE, max = 0;
            for (int i = 0; i < count; i++) {
                int index = index(data, size, i);
                min = Math.min(min, index);
                max = Math.max(max, index);
            }
            first = min + baseVertex;
            vertexCount = max - min + 1;
        }
        long source = rewrite ? buffer == null ? indices : GlBuffers.readable(buffer) + indices : 0;
        instanced = instanced(vertices, instances, baseInstance);
        if (!prepare(vertices, topologyClass(mode), first, vertexCount, true)) return;
        baseInstance = firstInstance(baseInstance);
        if (rewrite) {
            count = rewriteIndices(mode, count, source, size);
            if (count == 0) return;
            bindIndices(Ring.buffer, Ring.offset, VK12.VK_INDEX_TYPE_UINT32);
            VK12.vkCmdDrawIndexed(Frames.cmd, count, instances, 0, baseVertex + vertexOffset, baseInstance);
            return;
        }
        topology(listTopology(mode));
        int firstIndex = 0;
        if (buffer == null) {
            memCopy(indices, Ring.alloc((long) count * size, 4), (long) count * size);
            bindIndices(Ring.buffer, Ring.offset, indexType(size));
        } else {
            buffer.lastUsed = Frames.serial;
            bindIndices(buffer.vkBuffer, buffer.offset, indexType(size));
            firstIndex = (int) (indices / size);
        }
        VK12.vkCmdDrawIndexed(Frames.cmd, count, instances, firstIndex, baseVertex + vertexOffset, baseInstance);
    }

    private static void restarting(GlVertexArray vertices, int mode, int count, int type, long indices, int instances, int baseVertex, int baseInstance) {
        boolean custom = GlFixed.primitiveRestart, fixed = GlFixed.primitiveRestartFixedIndex;
        int size = indexSize(type);
        int restart = fixed ? -1 >>> 32 - size * 8 : GlFixed.primitiveRestartIndex;
        GlBuffer buffer = vertices.elementBuffer;
        int[] ends = new int[count + 1];
        int runs = 0;
        long data = buffer == null ? indices : GlBuffers.readable(buffer) + indices;
        for (int i = 0; i < count; i++) if (index(data, size, i) == restart) ends[runs++] = i;
        ends[runs++] = count;
        GlFixed.primitiveRestart = GlFixed.primitiveRestartFixedIndex = false;
        try {
            int start = 0;
            for (int i = 0; i < runs; i++) {
                int end = ends[i];
                elements(vertices, mode, end - start, type, indices + (long) start * size, instances, baseVertex, baseInstance);
                start = end + 1;
            }
        } finally {
            GlFixed.primitiveRestart = custom;
            GlFixed.primitiveRestartFixedIndex = fixed;
        }
    }

    private static void multiElements(int mode, long counts, int type, long offsets, int drawCount, long baseVertices) {
        GlVertexArray vertices = GlState.vertexArray;
        GlBuffer buffer = vertices.elementBuffer;
        int size = indexSize(type);
        boolean direct = buffer != null && (mode == GL11C.GL_TRIANGLES || mode == GL11C.GL_TRIANGLE_STRIP) && (size != 1 || Vk.indexUint8) && !flatTriangles(mode) && !needsRange(vertices)
                && !GlFixed.primitiveRestart && !GlFixed.primitiveRestartFixedIndex;
        instanced = instanced(vertices, 1, 0);
        if (!direct || !prepare(vertices, Pipelines.TRIANGLES, 0, 0, true)) {
            if (direct) return;
            for (int i = 0; i < drawCount; i++) {
                elements(vertices, mode, memGetInt(counts + i * 4L), type, memGetAddress(offsets + i * 8L), 1, baseVertices == 0 ? 0 : memGetInt(baseVertices + i * 4L), 0);
            }
            return;
        }
        topology(listTopology(mode));
        buffer.lastUsed = Frames.serial;
        bindIndices(buffer.vkBuffer, buffer.offset, indexType(size));
        VkCommandBuffer cmd = Frames.cmd;
        int shift = Integer.numberOfTrailingZeros(size);
        int queued = 0;
        int instance = firstInstance(0);
        boolean indirect = !Vk.multiDraw && Vk.indirectDraws && instance == 0 && drawCount > 1 && drawCount <= MAX_INDIRECT;
        long commands = indirect ? Ring.alloc((long) drawCount * VkDrawIndexedIndirectCommand.SIZEOF, 4) : 0;
        for (int i = 0; i < drawCount; i++) {
            int count = memGetInt(counts + i * 4L);
            if (count <= 0) continue;
            int start = (int) (memGetAddress(offsets + i * 8L) >>> shift);
            int base = (baseVertices == 0 ? 0 : memGetInt(baseVertices + i * 4L)) + vertexOffset;
            if (indirect) {
                long at = commands + (long) queued++ * VkDrawIndexedIndirectCommand.SIZEOF;
                memPutInt(at, count);
                memPutInt(at + 4, 1);
                memPutInt(at + 8, start);
                memPutInt(at + 12, base);
                memPutInt(at + 16, 0);
                continue;
            }
            if (!Vk.multiDraw) {
                VK12.vkCmdDrawIndexed(cmd, count, 1, start, base, instance);
                continue;
            }
            long at = MULTI + (long) queued * VkMultiDrawIndexedInfoEXT.SIZEOF;
            memPutInt(at, start);
            memPutInt(at + 4, count);
            memPutInt(at + 8, base);
            if (++queued == MAX_MULTI) {
                EXTMultiDraw.nvkCmdDrawMultiIndexedEXT(cmd, queued, MULTI, 1, instance, VkMultiDrawIndexedInfoEXT.SIZEOF, 0);
                queued = 0;
            }
        }
        if (indirect) {
            if (queued > 0) VK12.vkCmdDrawIndexedIndirect(cmd, Ring.buffer, Ring.offset, queued, VkDrawIndexedIndirectCommand.SIZEOF);
        } else if (queued > 0) EXTMultiDraw.nvkCmdDrawMultiIndexedEXT(cmd, queued, MULTI, 1, instance, VkMultiDrawIndexedInfoEXT.SIZEOF, 0);
    }

    /** Vulkan takes flat colors from a triangle's first vertex and GL from its last, so these need rotated indices. GL_POLYGON is the exception and stays wrong. */
    private static boolean flatTriangles(int mode) {
        return GlState.flatShade && GlState.program == null && (mode == GL11C.GL_TRIANGLES || mode == GL11C.GL_TRIANGLE_STRIP);
    }

    private static void putFlatTriangle(long at, int mode, int i) {
        if (mode == GL11C.GL_TRIANGLES) putTriangle(at, i * 3 + 2, i * 3, i * 3 + 1);
        else if ((i & 1) == 0) putTriangle(at, i + 2, i, i + 1);
        else putTriangle(at, i + 2, i + 1, i);
    }

    private static boolean flatLines(int mode) {
        return GlState.flatShade && GlState.program == null && mode >= GL11C.GL_LINES && mode <= GL11C.GL_LINE_STRIP;
    }

    private static int putFlatLines(int mode, int count, long data, int size) {
        boolean pairs = mode == GL11C.GL_LINES;
        int lines = pairs ? count / 2 : mode == GL11C.GL_LINE_LOOP ? count : count - 1;
        if (count < 2) return 0;
        topology(VK12.VK_PRIMITIVE_TOPOLOGY_LINE_LIST);
        long out = Ring.alloc(lines * 8L, 4);
        for (int i = 0; i < lines; i++) {
            int start = pairs ? i * 2 : i, end = (start + 1) % count;
            memPutInt(out + i * 8L, data == 0 ? end : index(data, size, end));
            memPutInt(out + i * 8L + 4, data == 0 ? start : index(data, size, start));
        }
        return lines * 2;
    }

    private static void drawFlatLines(VkCommandBuffer cmd, int mode, int count, int instances, int start, int baseInstance) {
        int indices = putFlatLines(mode, count, 0, 0);
        if (indices == 0) return;
        bindIndices(Ring.buffer, Ring.offset, VK12.VK_INDEX_TYPE_UINT32);
        VK12.vkCmdDrawIndexed(cmd, indices, instances, 0, start, baseInstance);
    }

    private static boolean wideLines(int mode) {
        return mode >= GL11C.GL_LINES && mode <= GL11C.GL_LINE_STRIP && GlState.lineWidth > 1f && !Vk.wideLines && GlState.program == null;
    }

    private static void wideLineArrays(GlVertexArray vertices, int mode, int first, int count) {
        if (count < 2) return;
        instanced = true;
        variant(vertices, Pipelines.TRIANGLES, true);
        if (!bindProgram()) return;
        int step = mode == GL11C.GL_LINES ? 2 : 1;
        int segments = mode == GL11C.GL_LINES ? count / 2 : mode == GL11C.GL_LINE_LOOP ? count : count - 1;
        int[] attribs = program.attribs;
        int half = attribs.length / 2;
        int stride = 0;
        for (int i = 0; i < half; i++) {
            int source = attribs[i];
            int format = Pipelines.attributeFormat(vertices.size[source], vertices.type[source], vertices.normalized[source], 0);
            locationFormat[i] = format != 0 ? format : VK12.VK_FORMAT_R32G32B32A32_SFLOAT;
            locationPointer[i] = stride;
            stride += format != 0 ? GlArrays.elementSize(vertices.size[source], vertices.type[source]) + 3 & -4 : 16;
        }
        long target = Ring.alloc((count + 1L) * stride, 4);
        long buffer = Ring.buffer;
        long offset = Ring.offset;
        for (int i = 0; i < half; i++) {
            int source = attribs[i];
            long from = data(vertices, source);
            int sourceStride = vertices.stride[source];
            int bytes = GlArrays.elementSize(vertices.size[source], vertices.type[source]);
            boolean convert = Pipelines.attributeFormat(vertices.size[source], vertices.type[source], vertices.normalized[source], 0) == 0;
            for (int v = 0; v <= count; v++) {
                long element = from + (long) (first + v % count) * sourceStride;
                long to = target + (long) v * stride + locationPointer[i];
                if (convert) convertElement(element, to, vertices.size[source], vertices.type[source], vertices.normalized[source], false);
                else memCopy(element, to, bytes);
            }
        }
        for (int i = 0; i < half * 2; i++) {
            locationGroup[i] = i / half;
            locationFormat[i] = locationFormat[i % half];
        }
        for (int g = 0; g < 2; g++) {
            groupBuffer[g] = null;
            groupVk[g] = buffer;
            groupBase[g] = offset + (long) (GlState.flatShade ? 1 - g : g) * stride;
            groupStride[g] = stride * step;
            groupDivisor[g] = 1;
        }
        buildLayout(2, half * 2, half, 0L);
        finish(2);
        vertexArray = null;
        topology(VK12.VK_PRIMITIVE_TOPOLOGY_TRIANGLE_LIST);
        VK12.vkCmdDraw(Frames.cmd, 6, segments, 0, 0);
    }

    private static boolean needsRange(GlVertexArray vertices) {
        GlProgram user = GlState.program;
        int used = vertices.enabled;
        if (user != null) {
            int wanted = 0;
            for (int source : user.attribs) wanted |= 1 << source;
            used &= wanted;
        }
        while (used != 0) {
            int source = Integer.numberOfTrailingZeros(used);
            if (vertices.buffer[source] == null) return true;
            used &= used - 1;
        }
        return false;
    }

    @SuppressWarnings("ReferenceEquality")
    private static void variant(GlVertexArray vertices, int topology, boolean wide) {
        flushHeld();
        if (Frames.cmd != recorded || GlState.dirty == Dirty.ALL) reset();
        Settings.settle();
        int mask = vertices.enabled;
        int wanted = (topology == Pipelines.POINTS ? 1 : wide ? 2 : 0) | (instanced && !wide ? 4 : 0) | (letters ? 8 : 0) | (poses ? 16 : 0);
        int dirty = GlState.dirty;
        if ((dirty & Dirty.SWITCHES) != 0) dirty = dirty & ~Dirty.SWITCHES | Dirty.PROGRAM | Dirty.DESCRIPTORS;
        if (vertices != vertexArray || vertices.layoutVersion != layoutVersion) {
            vertexArray = vertices;
            layoutVersion = vertices.layoutVersion;
            dirty |= Dirty.VERTEX;
        }
        if (mask != arrayMask || wanted != variant) {
            arrayMask = mask;
            variant = wanted;
            dirty |= Dirty.PROGRAM | Dirty.RASTER;
        }
        if (topology != topologyClass) {
            topologyClass = topology;
            dirty |= Dirty.PIPELINE | Dirty.RASTER;
        }
        if (topology == Pipelines.POINTS && GlState.program != null) dirty |= Dirty.PIPELINE;
        GlState.dirty = dirty;
    }

    private static void reset() {
        recorded = Frames.cmd;
        boundPipeline = 0;
        boundTopology = -1;
        boundIndexBuffer = 0;
        pushedProgram = null;
        Arrays.fill(boundBuffers, 0);
        cullMode = frontFace = depthBits = stencilBits = -1;
        biasUnits = biasFactor = lineWidth = Float.NaN;
        matricesValid = slotValid = mvpPushed = false;
        slotsAddress = posesAddress = 0;
        GlState.dirty = Dirty.ALL;
    }

    private static boolean instanced(GlVertexArray vertices, int instances, int baseInstance) {
        if (GlState.program != null) return false;
        if (instances != 1 || baseInstance != 0) return true;
        for (int left = vertices.enabled; left != 0; left &= left - 1) if (vertices.divisor[Integer.numberOfTrailingZeros(left)] != 0) return true;
        return false;
    }

    private static int firstInstance(int baseInstance) {
        return program.usesMatrixSlots && !instanced ? slot : baseInstance;
    }

    private static boolean slot() {
        if (slotValid && (!instanced || slot == 0)) return false;
        boolean next = slotsAddress == 0 || instanced || slot + 1 == Matrices.SLOTS;
        if (next) {
            slotsAddress = Ring.alloc((long) Matrices.SLOTS * Matrices.BLOCK_SIZE, Vk.minUniformAlignment);
            slotsBuffer = Ring.buffer;
            slotsOffset = Ring.offset;
        }
        slot = next ? 0 : slot + 1;
        Matrices.putSlot(slotsAddress + (long) slot * Matrices.BLOCK_SIZE);
        slotValid = true;
        return next;
    }

    private static boolean bindProgram() {
        if ((GlState.dirty & Dirty.PROGRAM) != 0) {
            GlProgram next = GlState.program;
            if (next == null) next = FixedFunction.program(arrayMask, (variant & 2) != 0, (variant & 1) != 0, (variant & 4) != 0, (variant & 8) != 0, (variant & 16) != 0);
            if (next != program) {
                program = next;
                GlState.dirty |= Dirty.PIPELINE | Dirty.VERTEX | Dirty.DESCRIPTORS;
            }
        }
        return program != null && program.linked;
    }

    @SuppressWarnings("ReferenceEquality")
    private static boolean prepare(GlVertexArray vertices, int topology, int first, int count, boolean indexed) {
        variant(vertices, topology, false);
        if (!bindProgram()) return false;
        if (perDrawVertices || (GlState.dirty & Dirty.VERTEX) != 0) {
            int groups = vertices(vertices, first, count, indexed);
            if (Frames.cmd != recorded) {
                reset();
                bindProgram();
                groups = vertices(vertices, first, count, indexed);
            }
            finish(groups);
        } else if (GlState.dirty != 0 || !Passes.active) {
            finish(0);
        }
        return true;
    }

    private static int vertices(GlVertexArray vertices, int first, int count, boolean indexed) {
        int[] attribs = program.attribs;
        int[] types = program.attribTypes;
        int groups = 0;
        int constants = -1;
        int step = Vk.moltenVk ? 3 : 0;
        boolean client = false;
        for (int i = 0; i < attribs.length; i++) {
            int source = attribs[i];
            if (source == 0 || source == Attr.VERTEX) source = (vertices.enabled & 1) != 0 ? 0 : (vertices.enabled >> Attr.VERTEX & 1) != 0 ? Attr.VERTEX : source;
            if ((vertices.enabled >> source & 1) == 0) {
                if (constants < 0) {
                    constants = groups++;
                    long address = Ring.alloc(attribs.length * 16L, 16);
                    groupBuffer[constants] = null;
                    groupVk[constants] = Ring.buffer;
                    groupBase[constants] = Ring.offset;
                    groupStride[constants] = 0;
                    groupDivisor[constants] = 0;
                    groupSpan[constants] = Integer.MAX_VALUE;
                    constantAddress = address;
                }
                putConstant(constantAddress + i * 16L, source, types[i]);
                locationGroup[i] = constants;
                locationPointer[i] = groupBase[constants] + i * 16L;
                locationFormat[i] = types[i] == 0 ? VK12.VK_FORMAT_R32G32B32A32_SFLOAT : types[i] == 1 ? VK12.VK_FORMAT_R32G32B32A32_SINT : VK12.VK_FORMAT_R32G32B32A32_UINT;
                continue;
            }
            GlBuffer buffer = vertices.buffer[source];
            long pointer = vertices.pointer[source];
            int stride = vertices.stride[source];
            int divisor = vertices.divisor[source];
            if (buffer == null) client = true;
            int format = Pipelines.attributeFormat(vertices.size[source], vertices.type[source], vertices.normalized[source], types[i]);
            if (format == 0 || (stride & step) != 0 || stride > MAX_STRIDE || (pointer & step) != 0 && buffer != null) {
                locationGroup[i] = groups;
                convertArray(groups++, vertices, source, types[i], first, count, indexed);
                locationPointer[i] = groupBase[locationGroup[i]];
                locationFormat[i] = types[i] == 0 ? VK12.VK_FORMAT_R32G32B32A32_SFLOAT : types[i] == 1 ? VK12.VK_FORMAT_R32G32B32A32_SINT : VK12.VK_FORMAT_R32G32B32A32_UINT;
                client = true;
                continue;
            }
            int bytes = GlArrays.elementSize(vertices.size[source], vertices.type[source]);
            int group = 0;
            for (; group < groups; group++) {
                if (groupVk[group] != 0 || groupBuffer[group] != buffer || groupStride[group] != stride || groupDivisor[group] != divisor) continue;
                long base = Math.min(groupBase[group], pointer);
                long end = Math.max(groupBase[group] + groupSpan[group], pointer + bytes);
                if (end - base > stride) continue;
                groupBase[group] = base;
                groupSpan[group] = (int) (end - base);
                break;
            }
            if (group == groups) {
                groups++;
                groupBuffer[group] = buffer;
                groupVk[group] = 0;
                groupBase[group] = pointer;
                groupStride[group] = stride;
                groupDivisor[group] = divisor;
                groupSpan[group] = bytes;
            }
            locationGroup[i] = group;
            locationPointer[i] = pointer;
            locationFormat[i] = format;
        }
        buildLayout(groups, attribs.length, 0, -1L);
        perDrawVertices = client || constants >= 0;
        vertexOffset = 0;
        boolean slide = groups == 1 && groupStride[0] > 0 && groupDivisor[0] == 0 && (client || GlState.program == null) && lastLayoutMatchesBound();
        for (int g = 0; g < groups; g++) {
            int stride = groupStride[g];
            boolean perVertex = groupDivisor[g] == 0;
            if (groupVk[g] != 0) continue;
            GlBuffer buffer = groupBuffer[g];
            if (buffer == null) {
                long start = perVertex ? first : 0;
                int elements = perVertex ? count : 1;
                long bytes = (elements - 1L) * stride + groupSpan[g];
                long shift = 0;
                long target = Ring.alloc(bytes + (slide ? stride : 0), 4);
                if (slide && Ring.buffer == boundBuffers[0] && Ring.offset >= boundOffsets[0]) {
                    long past = (Ring.offset - boundOffsets[0]) % stride;
                    if (past != 0) shift = stride - past;
                }
                memCopy(groupBase[g] + start * stride, target + shift, bytes);
                groupVk[g] = Ring.buffer;
                groupBase[g] = Ring.offset + shift;
            } else {
                buffer.lastUsed = Frames.serial;
                groupVk[g] = buffer.vkBuffer;
                groupBase[g] += buffer.offset + (client && perVertex ? (long) first * stride : 0);
            }
        }
        groupCount = groups;
        verticesPosition = Ring.position();
        if (client) vertexOffset = -first;
        if (slide && groupVk[0] == boundBuffers[0]) {
            long delta = groupBase[0] - boundOffsets[0];
            if (delta >= 0 && delta % groupStride[0] == 0 && delta / groupStride[0] < 1 << 24) {
                vertexOffset += (int) (delta / groupStride[0]);
                groupBase[0] = boundOffsets[0];
            }
        }
        return groups;
    }

    private static long constantAddress;
    private static int boundStride;

    private static boolean lastLayoutMatchesBound() {
        return boundBuffers[0] != 0 && boundStride == groupStride[0];
    }

    private static void buildLayout(int groups, int locations, int half, long pointers) {
        int[] data = layoutData;
        int at = 0;
        data[at++] = groups;
        for (int g = 0; g < groups; g++) {
            data[at++] = groupStride[g];
            data[at++] = groupDivisor[g];
        }
        for (int i = 0; i < locations; i++) {
            long offset = pointers == 0 ? locationPointer[i % half] : locationPointer[i] - groupBase[locationGroup[i]];
            data[at++] = locationGroup[i] << 16 | (int) offset;
            data[at++] = locationFormat[i];
        }
        if (at == lastLayoutLength && Arrays.equals(data, 0, at, lastLayout, 0, at)) return;
        System.arraycopy(data, 0, lastLayout, 0, at);
        lastLayoutLength = at;
        layoutId = Pipelines.layout(data, at);
        GlState.dirty |= Dirty.PIPELINE;
    }

    private static void finish(int groups) {
        int dirty = GlState.dirty;
        GlProgram program = GlDraw.program;
        if ((dirty & Dirty.MATRIX) != 0) matricesValid = slotValid = mvpPushed = false;
        if (program.usesFixed && (GlState.pointSize != fixedPointSize || GlState.lineWidth != fixedLineWidth || (dirty & (Dirty.VIEWPORT | Dirty.FRAMEBUFFER)) != 0)) {
            fixedPointSize = GlState.pointSize;
            fixedLineWidth = GlState.lineWidth;
            GlState.dirty = dirty |= Dirty.FIXED;
        }
        boolean uniforms = program.uniformsSize > 0 && (program.uniformsVersion != program.uploadedVersion || program.uploadedSerial != Frames.serial);
        boolean matrices = program.usesMatrixSlots ? slot() : program.usesMatrices && !matricesValid;
        if (program.usesPoses) matrices |= poseRoom();
        if (uniforms || pushedProgram != program || matrices
                || (dirty & (Dirty.DESCRIPTORS | Dirty.FRAMEBUFFER)) != 0 || program.usesFixed && (dirty & Dirty.FIXED) != 0) {
            descriptors(program, uniforms);
        }
        Passes.ensure();
        VkCommandBuffer cmd = Frames.cmd;
        dirty = GlState.dirty;
        if (!Vk.extendedDynamicState) pipelineStale |= (dirty & (Dirty.PIPELINE | Dirty.FRAMEBUFFER | Dirty.RASTER)) != 0;
        else if ((dirty & (Dirty.PIPELINE | Dirty.FRAMEBUFFER)) != 0) bindPipeline(cmd, 0);
        if (descriptorsChanged) pushDescriptors(cmd, program);
        for (int g = 0; g < groups; g++) {
            if (groupVk[g] == boundBuffers[g] && groupBase[g] == boundOffsets[g]) continue;
            for (int i = g; i < groups; i++) {
                memPutLong(BIND_BUFFERS + (i - g) * 8L, boundBuffers[i] = groupVk[i]);
                memPutLong(BIND_OFFSETS + (i - g) * 8L, boundOffsets[i] = groupBase[i]);
            }
            VK12.nvkCmdBindVertexBuffers(cmd, g, groups - g, BIND_BUFFERS, BIND_OFFSETS);
            break;
        }
        if (groups > 0) boundStride = groupStride[0];
        pushConstants(cmd, program, (dirty & Dirty.CONSTANTS) != 0, !mvpPushed && !program.usesMatrixSlots);
        if ((dirty & (Dirty.VIEWPORT | Dirty.SCISSOR | Dirty.FRAMEBUFFER)) != 0) viewport(cmd);
        if ((dirty & (Dirty.RASTER | Dirty.CONSTANTS)) != 0) raster(cmd);
        if ((dirty & Dirty.BLEND_COLOR) != 0) VK12.vkCmdSetBlendConstants(cmd, GlState.blendColor);
        GlState.dirty = program.usesFixed ? 0 : dirty & Dirty.FIXED;
    }

    private static void bindPipeline(VkCommandBuffer cmd, long raster) {
        long pipeline = Pipelines.get(program, layoutId, GlState.drawFramebuffer.formatId, topologyClass, Pipelines.packState(topologyClass) | raster);
        if (pipeline == boundPipeline) return;
        boundPipeline = pipeline;
        VK12.vkCmdBindPipeline(cmd, VK12.VK_PIPELINE_BIND_POINT_GRAPHICS, pipeline);
    }

    private static void pushConstants(VkCommandBuffer cmd, GlProgram program, boolean constants, boolean mvp) {
        if (!constants && !mvp) return;
        int from = PushConstants.COLOR, to = PushConstants.COLOR;
        if (mvp) {
            mvpPushed = true;
            Matrices.putMvp(PUSH + PushConstants.MVP);
            from = PushConstants.MVP;
        }
        if (constants) {
            putVec4(PUSH + PushConstants.COLOR, GlState.colorR, GlState.colorG, GlState.colorB, GlState.colorA);
            putVec4(PUSH + PushConstants.NORMAL, GlState.normalX, GlState.normalY, GlState.normalZ, GlState.alphaRef);
            float[] coords = GlState.texCoord;
            for (int i = 0; i < 8; i++) memPutFloat(PUSH + PushConstants.TEXCOORD0 + i * 4L, coords[i]);
            to = PushConstants.SIZE;
        }
        VK12.nvkCmdPushConstants(cmd, program.pipelineLayout, VK12.VK_SHADER_STAGE_ALL_GRAPHICS, from, to - from, PUSH + from);
    }

    private static void putVec4(long at, float x, float y, float z, float w) {
        memPutFloat(at, x);
        memPutFloat(at + 4, y);
        memPutFloat(at + 8, z);
        memPutFloat(at + 12, w);
    }

    private static void viewport(VkCommandBuffer cmd) {
        VIEWPORT.x(GlState.viewportX).y(GlState.viewportY).width(Math.max(1, GlState.viewportWidth)).height(Math.max(1, GlState.viewportHeight))
                .minDepth(GlState.depthNear).maxDepth(GlState.depthFar);
        VK12.vkCmdSetViewport(cmd, 0, VIEWPORT);
        GlFramebuffer target = GlState.drawFramebuffer;
        int left = 0, bottom = 0, right = target.width, top = target.height;
        if (GlState.scissorTest) {
            left = Math.clamp(GlState.scissorX, 0, right);
            bottom = Math.clamp(GlState.scissorY, 0, top);
            right = Math.clamp((long) GlState.scissorX + GlState.scissorWidth, left, right);
            top = Math.clamp((long) GlState.scissorY + GlState.scissorHeight, bottom, top);
        }
        SCISSOR.offset().set(left, bottom);
        SCISSOR.extent().set(right - left, top - bottom);
        VK12.vkCmdSetScissor(cmd, 0, SCISSOR);
    }

    private static int cull() {
        return (variant & 2) != 0 || !GlState.cullFace ? 0 : GlState.cullMode == GL11C.GL_FRONT ? 1 : GlState.cullMode == GL11C.GL_BACK ? 2 : 3;
    }

    private static int front() {
        return GlState.frontFace == GL11C.GL_CCW ? VK12.VK_FRONT_FACE_CLOCKWISE : VK12.VK_FRONT_FACE_COUNTER_CLOCKWISE;
    }

    private static boolean depthTest() {
        return GlState.depthTest && (Vk.dynamicRendering || GlFramebuffers.formats(GlState.drawFramebuffer.formatId).depth() != 0);
    }

    private static boolean stencilTest() {
        return GlState.stencilTest && (Vk.dynamicRendering || GlFramebuffers.formats(GlState.drawFramebuffer.formatId).stencil() != 0);
    }

    private static void raster(VkCommandBuffer cmd) {
        if (Vk.extendedDynamicState) {
            int cull = cull();
            if (cull != cullMode) EXTExtendedDynamicState.vkCmdSetCullModeEXT(cmd, cullMode = cull);
            int front = front();
            if (front != frontFace) EXTExtendedDynamicState.vkCmdSetFrontFaceEXT(cmd, frontFace = front);
            boolean depthTest = depthTest();
            int depth = (depthTest ? 1 : 0) | (GlState.depthMask ? 2 : 0) | (GlState.depthFunc & 7) << 2;
            if (depth != depthBits) {
                depthBits = depth;
                EXTExtendedDynamicState.vkCmdSetDepthTestEnableEXT(cmd, depthTest);
                EXTExtendedDynamicState.vkCmdSetDepthWriteEnableEXT(cmd, GlState.depthMask);
                EXTExtendedDynamicState.vkCmdSetDepthCompareOpEXT(cmd, GlState.depthFunc & 7);
            }
        }
        boolean offset = GlState.polygonMode == GL11C.GL_LINE ? GlState.polygonOffsetLine : GlState.polygonOffsetFill;
        float units = offset ? GlState.polygonOffsetUnits : 0f;
        float factor = offset ? GlState.polygonOffsetFactor : 0f;
        if (units != biasUnits || factor != biasFactor) VK12.vkCmdSetDepthBias(cmd, biasUnits = units, 0f, biasFactor = factor);
        float width = Vk.wideLines ? Math.clamp(GlState.lineWidth, 1f, Vk.maxLineWidth) : 1f;
        if (width != lineWidth) VK12.vkCmdSetLineWidth(cmd, lineWidth = width);
        if (!stencilTest()) {
            if (stencilBits != 0) {
                if (stencilBits == -1) stencil(cmd);
                if (Vk.extendedDynamicState) EXTExtendedDynamicState.vkCmdSetStencilTestEnableEXT(cmd, false);
                stencilBits = 0;
            }
            return;
        }
        if (Vk.extendedDynamicState) EXTExtendedDynamicState.vkCmdSetStencilTestEnableEXT(cmd, true);
        stencilBits = 1;
        stencil(cmd);
    }

    private static void stencil(VkCommandBuffer cmd) {
        int front = VK12.VK_STENCIL_FACE_FRONT_BIT, back = VK12.VK_STENCIL_FACE_BACK_BIT;
        if (Vk.extendedDynamicState) {
            EXTExtendedDynamicState.vkCmdSetStencilOpEXT(cmd, front, stencilOp(GlState.stencilFail), stencilOp(GlState.stencilPass), stencilOp(GlState.stencilDepthFail), GlState.stencilFunc & 7);
            EXTExtendedDynamicState.vkCmdSetStencilOpEXT(cmd, back, stencilOp(GlState.stencilBackFail), stencilOp(GlState.stencilBackPass), stencilOp(GlState.stencilBackDepthFail), GlState.stencilBackFunc & 7);
        }
        VK12.vkCmdSetStencilCompareMask(cmd, front, GlState.stencilMask);
        VK12.vkCmdSetStencilCompareMask(cmd, back, GlState.stencilBackMask);
        VK12.vkCmdSetStencilWriteMask(cmd, front, GlState.stencilWriteMask);
        VK12.vkCmdSetStencilWriteMask(cmd, back, GlState.stencilBackWriteMask);
        VK12.vkCmdSetStencilReference(cmd, front, GlState.stencilRef);
        VK12.vkCmdSetStencilReference(cmd, back, GlState.stencilBackRef);
    }

    static int stencilOp(int gl) {
        return switch (gl) {
            case GL11C.GL_ZERO -> 1;
            case GL11C.GL_REPLACE -> 2;
            case GL11C.GL_INCR -> 3;
            case GL11C.GL_DECR -> 4;
            case GL11C.GL_INVERT -> 5;
            case GL14C.GL_INCR_WRAP -> 6;
            case GL14C.GL_DECR_WRAP -> 7;
            default -> 0;
        };
    }

    private static boolean descriptorsChanged;

    private static void descriptors(GlProgram program, boolean uniforms) {
        long serial = Frames.serial;
        if (program.usesFixed) {
            FixedFunction.uploadBlock(program.fixedParts);
            putBuffer(GlProgram.BINDING_FIXED, Ring.buffer, Ring.offset, FixedFunction.blockSize());
        } else {
            putDummy(GlProgram.BINDING_FIXED);
        }
        if (program.uniformsSize > 0) {
            if (uniforms) {
                memCopy(program.uniforms, Ring.alloc(program.uniformsSize, Vk.minUniformAlignment), program.uniformsSize);
                program.uploadedBuffer = Ring.buffer;
                program.uploadedOffset = Ring.offset;
                program.uploadedVersion = program.uniformsVersion;
                program.uploadedSerial = serial;
            }
            putBuffer(GlProgram.BINDING_UNIFORMS, program.uploadedBuffer, program.uploadedOffset, program.uniformsSize);
        } else if (program.usesPoses) {
            putBuffer(GlProgram.BINDING_UNIFORMS, posesBuffer, posesOffset, (long) ModelParts.POSES * ModelParts.POSE_SIZE);
        } else {
            putDummy(GlProgram.BINDING_UNIFORMS);
        }
        if (program.usesMatrixSlots) {
            putBuffer(GlProgram.BINDING_MATRICES, slotsBuffer, slotsOffset, (long) Matrices.SLOTS * Matrices.BLOCK_SIZE);
        } else if (program.usesMatrices) {
            if (!matricesValid) {
                Matrices.putBlock(Ring.alloc(Matrices.BLOCK_SIZE, Vk.minUniformAlignment));
                matrixBuffer = Ring.buffer;
                matrixOffset = Ring.offset;
                matricesValid = true;
            }
            putBuffer(GlProgram.BINDING_MATRICES, matrixBuffer, matrixOffset, Matrices.BLOCK_SIZE);
        } else {
            putDummy(GlProgram.BINDING_MATRICES);
        }
        int binding = GlProgram.BINDING_RESOURCES;
        for (int i = 0; i < program.samplerCount; i++, binding++) {
            GlTexture texture = GlTextures.resolve(program.samplerUnits[i], program.samplerTargets[i]);
            Passes.beforeSample(texture);
            texture.lastUsed = serial;
            long at = DESCRIPTORS + (long) binding * DESCRIPTOR;
            memPutLong(at, GlTextures.resolvedSampler);
            memPutLong(at + 8, texture.sampleView);
            memPutLong(at + 16, VK12.VK_IMAGE_LAYOUT_GENERAL);
        }
        for (int i = 0; i < program.texelBufferCount; i++, binding++) {
            long at = DESCRIPTORS + (long) binding * DESCRIPTOR;
            memPutLong(at, GlTextures.texelView(program.texelBufferUnits[i]));
            memPutLong(at + 8, 0);
            memPutLong(at + 16, 0);
        }
        for (int i = 0; i < program.uniformBlockCount; i++, binding++) {
            int point = program.uniformBlockBindings[i];
            putBound(binding, GlState.uniformBuffers[point], GlState.uniformOffsets[point], GlState.uniformSizes[point], 65536);
        }
        for (int i = 0; i < program.storageBlockCount; i++, binding++) {
            int point = program.storageBlockBindings[i];
            putBound(binding, GlState.storageBuffers[point], GlState.storageOffsets[point], GlState.storageSizes[point], Integer.MAX_VALUE);
        }
        long bytes = (long) binding * DESCRIPTOR;
        boolean same = pushedProgram == program;
        for (long i = 0; same && i < bytes; i += 8) same = memGetLong(DESCRIPTORS + i) == memGetLong(PUSHED + i);
        if (same) return;
        memCopy(DESCRIPTORS, PUSHED, bytes);
        descriptorsChanged = true;
    }

    private static void pushDescriptors(VkCommandBuffer cmd, GlProgram program) {
        descriptorsChanged = false;
        pushedProgram = program;
        if (program.updateTemplate == 0) return;
        if (Vk.pushDescriptors) {
            KHRPushDescriptor.vkCmdPushDescriptorSetWithTemplateKHR(cmd, program.updateTemplate, program.pipelineLayout, 0, DESCRIPTORS);
        } else {
            DescriptorSets.bind(cmd, program, DESCRIPTORS);
        }
    }

    private static void putBuffer(int binding, long buffer, long offset, long range) {
        long at = DESCRIPTORS + (long) binding * DESCRIPTOR;
        memPutLong(at, buffer);
        memPutLong(at + 8, offset);
        memPutLong(at + 16, range);
    }

    private static void putDummy(int binding) {
        if (dummyBuffer == 0) {
            Memory.createBuffer(65536, true, false);
            dummyBuffer = Memory.handle;
        }
        putBuffer(binding, dummyBuffer, 0, 65536);
    }

    private static void putBound(int binding, GlBuffer buffer, long offset, long size, long limit) {
        if (buffer == null || offset >= buffer.size) {
            putDummy(binding);
            return;
        }
        buffer.lastUsed = Frames.serial;
        long rest = buffer.size - offset;
        putBuffer(binding, buffer.vkBuffer, buffer.offset + offset, Math.min(size == 0 ? rest : Math.min(size, rest), limit));
    }

    private static void putConstant(long at, int source, int type) {
        float x, y, z, w;
        if (source < Attr.VERTEX) {
            float[] values = GlState.genericAttribs;
            x = values[source * 4];
            y = values[source * 4 + 1];
            z = values[source * 4 + 2];
            w = values[source * 4 + 3];
        } else if (source == Attr.COLOR) {
            x = GlState.colorR;
            y = GlState.colorG;
            z = GlState.colorB;
            w = GlState.colorA;
        } else if (source == Attr.NORMAL) {
            x = GlState.normalX;
            y = GlState.normalY;
            z = GlState.normalZ;
            w = 1f;
        } else if (source >= Attr.TEXCOORD0) {
            int unit = (source - Attr.TEXCOORD0) * 4;
            x = GlState.texCoord[unit];
            y = GlState.texCoord[unit + 1];
            z = GlState.texCoord[unit + 2];
            w = GlState.texCoord[unit + 3];
        } else if (source == Attr.SECONDARY_COLOR) {
            x = GlCurrent.secondaryColor[0];
            y = GlCurrent.secondaryColor[1];
            z = GlCurrent.secondaryColor[2];
            w = 1f;
        } else if (source == Attr.FOG_COORD) {
            x = GlCurrent.fogCoord;
            y = z = 0f;
            w = 1f;
        } else {
            x = y = z = 0f;
            w = 1f;
        }
        if (type == 0) {
            putVec4(at, x, y, z, w);
        } else {
            memPutInt(at, (int) x);
            memPutInt(at + 4, (int) y);
            memPutInt(at + 8, (int) z);
            memPutInt(at + 12, (int) w);
        }
    }

    private static long data(GlVertexArray vertices, int source) {
        GlBuffer buffer = vertices.buffer[source];
        return buffer == null ? vertices.pointer[source] : GlBuffers.readable(buffer) + vertices.pointer[source];
    }

    private static void convertArray(int group, GlVertexArray vertices, int source, int shaderType, int first, int count, boolean indexed) {
        int stride = vertices.stride[source];
        long from = data(vertices, source);
        if (vertices.divisor[source] != 0 || indexed && count == 0) {
            first = 0;
            count = (int) ((vertices.buffer[source].size - vertices.pointer[source]) / stride);
        }
        long target = Ring.alloc(count * 16L, 16);
        for (int i = 0; i < count; i++) {
            convertElement(from + (long) (first + i) * stride, target + i * 16L, vertices.size[source], vertices.type[source], vertices.normalized[source], shaderType != 0);
        }
        groupBuffer[group] = null;
        groupVk[group] = Ring.buffer;
        groupBase[group] = Ring.offset;
        groupStride[group] = 16;
        groupDivisor[group] = vertices.divisor[source];
        groupSpan[group] = 16;
    }

    private static void convertElement(long from, long to, int size, int type, boolean normalized, boolean integer) {
        for (int c = 0; c < 4; c++) {
            double value = c == 3 ? 1 : 0;
            if (c < size) {
                double scale = 1;
                switch (type) {
                    case GL11C.GL_DOUBLE -> value = memGetDouble(from + c * 8L);
                    case GL11C.GL_FLOAT -> value = memGetFloat(from + c * 4L);
                    case GL30C.GL_HALF_FLOAT -> value = Float.float16ToFloat(memGetShort(from + c * 2L));
                    case GL11C.GL_INT -> {
                        value = memGetInt(from + c * 4L);
                        scale = Integer.MAX_VALUE;
                    }
                    case GL11C.GL_UNSIGNED_INT -> {
                        value = memGetInt(from + c * 4L) & 0xFFFFFFFFL;
                        scale = 0xFFFFFFFFL;
                    }
                    case GL11C.GL_SHORT -> {
                        value = memGetShort(from + c * 2L);
                        scale = Short.MAX_VALUE;
                    }
                    case GL11C.GL_UNSIGNED_SHORT -> {
                        value = memGetShort(from + c * 2L) & 0xFFFF;
                        scale = 0xFFFF;
                    }
                    case GL11C.GL_BYTE -> {
                        value = memGetByte(from + c);
                        scale = Byte.MAX_VALUE;
                    }
                    default -> {
                        value = memGetByte(from + c) & 0xFF;
                        scale = 0xFF;
                    }
                }
                if (normalized) value = Math.max(value / scale, -1);
            }
            if (integer) memPutInt(to + c * 4L, (int) (long) value);
            else memPutFloat(to + c * 4L, (float) value);
        }
    }

    private static int topologyClass(int mode) {
        return switch (mode) {
            case GL11C.GL_POINTS -> Pipelines.POINTS;
            case GL11C.GL_LINES, GL11C.GL_LINE_LOOP, GL11C.GL_LINE_STRIP -> Pipelines.LINES;
            default -> Pipelines.TRIANGLES;
        };
    }

    private static int listTopology(int mode) {
        return switch (mode) {
            case GL11C.GL_POINTS -> VK12.VK_PRIMITIVE_TOPOLOGY_POINT_LIST;
            case GL11C.GL_LINES -> VK12.VK_PRIMITIVE_TOPOLOGY_LINE_LIST;
            case GL11C.GL_LINE_STRIP, GL11C.GL_LINE_LOOP -> VK12.VK_PRIMITIVE_TOPOLOGY_LINE_STRIP;
            case GL11C.GL_TRIANGLE_STRIP, GL11.GL_QUAD_STRIP -> VK12.VK_PRIMITIVE_TOPOLOGY_TRIANGLE_STRIP;
            default -> VK12.VK_PRIMITIVE_TOPOLOGY_TRIANGLE_LIST;
        };
    }

    private static void topology(int topology) {
        if (topology == boundTopology && !pipelineStale) return;
        boundTopology = topology;
        if (!Vk.extendedDynamicState) {
            pipelineStale = false;
            bindPipeline(Frames.cmd, Pipelines.intern(Pipelines.packRaster(topology, cull(), front(), depthTest(), stencilTest())));
            return;
        }
        EXTExtendedDynamicState.vkCmdSetPrimitiveTopologyEXT(Frames.cmd, topology);
    }

    private static void bindIndices(long buffer, long offset, int type) {
        if (buffer == boundIndexBuffer && offset == boundIndexOffset && type == boundIndexType) return;
        boundIndexBuffer = buffer;
        boundIndexOffset = offset;
        boundIndexType = type;
        VK12.vkCmdBindIndexBuffer(Frames.cmd, buffer, offset, type);
    }

    private static int indexSize(int type) {
        return type == GL11C.GL_UNSIGNED_BYTE ? 1 : type == GL11C.GL_UNSIGNED_SHORT ? 2 : 4;
    }

    private static int indexType(int size) {
        return size == 1 ? EXTIndexTypeUint8.VK_INDEX_TYPE_UINT8_EXT : size == 2 ? VK12.VK_INDEX_TYPE_UINT16 : VK12.VK_INDEX_TYPE_UINT32;
    }

    private static int index(long data, int size, int i) {
        return size == 1 ? memGetByte(data + i) & 0xFF : size == 2 ? memGetShort(data + i * 2L) & 0xFFFF : memGetInt(data + i * 4L);
    }

    private static void putTriangle(long at, int a, int b, int c) {
        memPutInt(at, a);
        memPutInt(at + 4, b);
        memPutInt(at + 8, c);
    }

    private static int rewriteIndices(int mode, int count, long data, int size) {
        switch (mode) {
            case GL11.GL_QUADS -> {
                topology(VK12.VK_PRIMITIVE_TOPOLOGY_TRIANGLE_LIST);
                int quads = count / 4;
                long out = Ring.alloc(quads * 24L + 4, 4);
                for (int i = 0; i < quads; i++) {
                    int a = index(data, size, i * 4), b = index(data, size, i * 4 + 1), c = index(data, size, i * 4 + 2), d = index(data, size, i * 4 + 3);
                    boolean flat = GlState.flatShade;
                    putTriangle(out + i * 24L, flat ? d : a, flat ? a : b, flat ? b : c);
                    putTriangle(out + i * 24L + 12, d, flat ? b : a, c);
                }
                return quads * 6;
            }
            case GL11C.GL_TRIANGLE_FAN, GL11.GL_POLYGON -> {
                if (count < 3) return 0;
                topology(VK12.VK_PRIMITIVE_TOPOLOGY_TRIANGLE_LIST);
                long out = Ring.alloc((count - 2) * 12L, 4);
                for (int i = 0; i < count - 2; i++) putTriangle(out + i * 12L, index(data, size, i + 2), index(data, size, 0), index(data, size, i + 1));
                return (count - 2) * 3;
            }
            case GL11C.GL_TRIANGLES, GL11C.GL_TRIANGLE_STRIP -> {
                boolean list = mode == GL11C.GL_TRIANGLES;
                boolean flat = flatTriangles(mode);
                int triangles = list ? count / 3 : count - 2;
                if (triangles <= 0) return 0;
                topology(VK12.VK_PRIMITIVE_TOPOLOGY_TRIANGLE_LIST);
                long out = Ring.alloc(triangles * 12L, 4);
                for (int i = 0; i < triangles; i++) {
                    long at = out + i * 12L;
                    if (flat || !list) putFlatTriangle(at, mode, i);
                    else putTriangle(at, i * 3, i * 3 + 1, i * 3 + 2);
                    putTriangle(at, index(data, size, memGetInt(at)), index(data, size, memGetInt(at + 4)), index(data, size, memGetInt(at + 8)));
                }
                return triangles * 3;
            }
            default -> {
                if (flatLines(mode)) return putFlatLines(mode, count, data, size);
                topology(listTopology(mode));
                boolean loop = mode == GL11C.GL_LINE_LOOP;
                long out = Ring.alloc((count + 1) * 4L, 4);
                for (int i = 0; i < count; i++) memPutInt(out + i * 4L, index(data, size, i));
                if (loop) memPutInt(out + count * 4L, index(data, size, 0));
                return loop ? count + 1 : count;
            }
        }
    }

    /**
     * Both triangles share the diagonal 0-2, which is how GL drivers split quads; vanilla's smooth lighting expects it.
     * Flat quads split along 1-3 instead, since both halves then can start with vertex 3, whose color GL uses.
     */
    private static void bindQuadIndices(int vertices) {
        if (vertices <= SMALL_VERTICES) {
            boolean flat = GlState.flatShade && GlState.program == null;
            if (quadIndices == 0) {
                int quads = SMALL_VERTICES / 4;
                Memory.createBuffer(quads * 24L, true, false);
                quadIndices = Memory.handle;
                for (int i = 0; i < quads; i++) {
                    long at = Memory.mapped + i * 12L;
                    int v = i * 4;
                    memPutShort(at, (short) v);
                    memPutShort(at + 2, (short) (v + 1));
                    memPutShort(at + 4, (short) (v + 2));
                    memPutShort(at + 6, (short) (v + 3));
                    memPutShort(at + 8, (short) v);
                    memPutShort(at + 10, (short) (v + 2));
                    at += quads * 12L;
                    memPutShort(at, (short) (v + 3));
                    memPutShort(at + 2, (short) v);
                    memPutShort(at + 4, (short) (v + 1));
                    memPutShort(at + 6, (short) (v + 3));
                    memPutShort(at + 8, (short) (v + 1));
                    memPutShort(at + 10, (short) (v + 2));
                }
            }
            bindIndices(quadIndices, flat ? SMALL_VERTICES / 4 * 12L : 0, VK12.VK_INDEX_TYPE_UINT16);
            return;
        }
        if (vertices > bigQuadVertices) {
            if (bigQuadIndices != 0) Memory.destroyBuffer(bigQuadIndices, bigQuadAllocation);
            bigQuadVertices = Integer.highestOneBit(vertices - 1) << 1;
            Memory.createBuffer(bigQuadVertices * 6L, true, false);
            bigQuadIndices = Memory.handle;
            bigQuadAllocation = Memory.allocation;
            for (int i = 0; i < bigQuadVertices / 4; i++) {
                putTriangle(Memory.mapped + i * 24L, i * 4, i * 4 + 1, i * 4 + 2);
                putTriangle(Memory.mapped + i * 24L + 12, i * 4 + 3, i * 4, i * 4 + 2);
            }
        }
        bindIndices(bigQuadIndices, 0, VK12.VK_INDEX_TYPE_UINT32);
    }

    private static long stripIndices() {
        if (stripIndices == 0) {
            int strips = SMALL_VERTICES / 4;
            Memory.createBuffer(strips * 12L, true, false);
            stripIndices = Memory.handle;
            for (int i = 0; i < strips; i++) {
                long at = Memory.mapped + i * 12L;
                int v = i * 4;
                memPutShort(at, (short) v);
                memPutShort(at + 2, (short) (v + 1));
                memPutShort(at + 4, (short) (v + 2));
                memPutShort(at + 6, (short) (v + 2));
                memPutShort(at + 8, (short) (v + 1));
                memPutShort(at + 10, (short) (v + 3));
            }
        }
        return stripIndices;
    }

    private static long fanIndices() {
        if (fanIndices == 0) {
            Memory.createBuffer(SMALL_VERTICES * 6L, true, false);
            fanIndices = Memory.handle;
            for (int i = 0; i < SMALL_VERTICES - 2; i++) {
                memPutShort(Memory.mapped + i * 6L, (short) (i + 2));
                memPutShort(Memory.mapped + i * 6L + 2, (short) 0);
                memPutShort(Memory.mapped + i * 6L + 4, (short) (i + 1));
            }
        }
        return fanIndices;
    }

    public static void glDrawArrays(int mode, int first, int count) {
        if (GlLists.recording) {
            if (Trace.active && boxVertices(GlState.vertexArray, mode, first, count)) GlLists.recordLetters(LETTER_VERTICES, count / 4, VertexLayout.Draw.BOXES);
            else if (GlLists.recordArrays(GlState.vertexArray, mode, first, count)) return;
        }
        if (!boxes(GlState.vertexArray, mode, first, count)) arrays(GlState.vertexArray, mode, first, count, 1, 0);
    }

    public static void glDrawArraysInstanced(int mode, int first, int count, int instances) {
        arrays(GlState.vertexArray, mode, first, count, instances, 0);
    }

    public static void glDrawArraysInstancedBaseInstance(int mode, int first, int count, int instances, int baseInstance) {
        arrays(GlState.vertexArray, mode, first, count, instances, baseInstance);
    }

    public static void nglMultiDrawArrays(int mode, long firsts, long counts, int drawCount) {
        for (int i = 0; i < drawCount; i++) glDrawArrays(mode, memGetInt(firsts + i * 4L), memGetInt(counts + i * 4L));
    }

    public static void nglDrawElements(int mode, int count, int type, long indices) {
        if (GlLists.recording && GlLists.recordElements(GlState.vertexArray, mode, count, type, indices)) return;
        elements(GlState.vertexArray, mode, count, type, indices, 1, 0, 0);
    }

    public static void nglDrawRangeElements(int mode, int start, int end, int count, int type, long indices) {
        nglDrawElements(mode, count, type, indices);
    }

    public static void nglDrawElementsBaseVertex(int mode, int count, int type, long indices, int baseVertex) {
        elements(GlState.vertexArray, mode, count, type, indices, 1, baseVertex, 0);
    }

    public static void nglDrawRangeElementsBaseVertex(int mode, int start, int end, int count, int type, long indices, int baseVertex) {
        elements(GlState.vertexArray, mode, count, type, indices, 1, baseVertex, 0);
    }

    public static void nglDrawElementsInstanced(int mode, int count, int type, long indices, int instances) {
        elements(GlState.vertexArray, mode, count, type, indices, instances, 0, 0);
    }

    public static void nglDrawElementsInstancedBaseVertex(int mode, int count, int type, long indices, int instances, int baseVertex) {
        elements(GlState.vertexArray, mode, count, type, indices, instances, baseVertex, 0);
    }

    public static void nglDrawElementsInstancedBaseInstance(int mode, int count, int type, long indices, int instances, int baseInstance) {
        elements(GlState.vertexArray, mode, count, type, indices, instances, 0, baseInstance);
    }

    public static void nglDrawElementsInstancedBaseVertexBaseInstance(int mode, int count, int type, long indices, int instances, int baseVertex, int baseInstance) {
        elements(GlState.vertexArray, mode, count, type, indices, instances, baseVertex, baseInstance);
    }

    public static void nglMultiDrawElements(int mode, long counts, int type, long indices, int drawCount) {
        multiElements(mode, counts, type, indices, drawCount, 0);
    }

    public static void nglMultiDrawElementsBaseVertex(int mode, long counts, int type, long indices, int drawCount, long baseVertices) {
        multiElements(mode, counts, type, indices, drawCount, baseVertices);
    }

    public static void nglDrawArraysIndirect(int mode, long indirect) {
        nglMultiDrawArraysIndirect(mode, indirect, 1, 0);
    }

    public static void nglDrawElementsIndirect(int mode, int type, long indirect) {
        nglMultiDrawElementsIndirect(mode, type, indirect, 1, 0);
    }

    public static void nglMultiDrawArraysIndirect(int mode, long indirect, int drawCount, int stride) {
        GlBuffer buffer = GlState.drawIndirectBuffer;
        long at = buffer == null ? indirect : GlBuffers.readable(buffer) + indirect;
        for (int i = 0; i < drawCount; i++, at += stride == 0 ? 16 : stride) {
            arrays(GlState.vertexArray, mode, memGetInt(at + 8), memGetInt(at), memGetInt(at + 4), memGetInt(at + 12));
        }
    }

    public static void nglMultiDrawElementsIndirect(int mode, int type, long indirect, int drawCount, int stride) {
        GlBuffer buffer = GlState.drawIndirectBuffer;
        long at = buffer == null ? indirect : GlBuffers.readable(buffer) + indirect;
        int size = indexSize(type);
        for (int i = 0; i < drawCount; i++, at += stride == 0 ? 20 : stride) {
            elements(GlState.vertexArray, mode, memGetInt(at), type, (memGetInt(at + 8) & 0xFFFFFFFFL) * size, memGetInt(at + 4), memGetInt(at + 12), memGetInt(at + 16));
        }
    }
}
