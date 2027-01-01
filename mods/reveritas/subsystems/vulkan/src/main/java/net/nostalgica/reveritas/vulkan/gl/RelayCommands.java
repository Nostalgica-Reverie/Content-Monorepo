package net.nostalgica.reveritas.vulkan.gl;

import static org.lwjgl.system.MemoryUtil.memGetInt;
import static org.lwjgl.system.MemoryUtil.memGetLong;
import static org.lwjgl.system.MemoryUtil.nmemAllocChecked;

import java.util.concurrent.atomic.AtomicIntegerArray;
import java.util.concurrent.atomic.AtomicLongArray;
import net.nostalgica.reveritas.vulkan.relay.Relay;
import net.nostalgica.reveritas.vulkan.vk.Frames;

public final class RelayCommands {
    public static final int SKIP = 0, TASK = 1;
    static final int ARRAYS = 2, ELEMENTS = 3, MODEL = 4, ITEM = 5, LETTER = 6, LINE = 7, TAKE_LISTS = 8, TRACE_START = 9, TRACE_PAUSE = 10, TRACE_SPLIT = 11, TRACE_STOP = 12,
            FENCE = 13, BUFFER_NAMES = 14, CALL_LIST = 15, DELETE_LISTS = 16, MULTI_DRAW = 17;

    static final int FENCES = 1 << 12, TRACES = 1 << 16, NAMES = 64;
    static final AtomicLongArray SERIALS = new AtomicLongArray(FENCES);
    private static final AtomicLongArray HASHES = new AtomicLongArray(TRACES);
    static volatile long tracesDone;
    static final AtomicIntegerArray BUFFERS = new AtomicIntegerArray(NAMES * 2);
    static volatile int bufferBatches;

    private static final long NAME = nmemAllocChecked(NAMES * 4L);
    private static final int[] SOURCES = new int[Attr.COUNT];
    private static final long[] POINTERS = new long[Attr.COUNT];

    private RelayCommands() {
    }

    public static void run(int command, long at) {
        switch (command) {
            case SKIP -> {
            }
            case TASK -> ((Runnable) Relay.takeTask(memGetInt(at + 8))).run();
            case ARRAYS -> {
                int count = memGetInt(at + 20);
                GlVertexArray array = swapIn(at + 24, count);
                GlDraw.glDrawArrays(memGetInt(at + 8), memGetInt(at + 12), memGetInt(at + 16));
                swapOut(array, count);
            }
            case ELEMENTS -> {
                int count = memGetInt(at + 20), base = memGetInt(at + 24);
                GlVertexArray array = swapIn(at + 40, count);
                if (memGetInt(at + 28) == 0) GlDraw.nglDrawElements(memGetInt(at + 8), memGetInt(at + 12), memGetInt(at + 16), memGetLong(at + 32));
                else GlDraw.nglDrawElementsBaseVertex(memGetInt(at + 8), memGetInt(at + 12), memGetInt(at + 16), memGetLong(at + 32), base);
                swapOut(array, count);
            }
            case MODEL -> {
                int count = memGetInt(at + 8);
                if (!ModelParts.draw(at + 16, count)) ModelParts.drawSeparately(at + 16, count);
            }
            case ITEM -> ModelParts.item(memGetInt(at + 8), memGetInt(at + 12));
            case LETTER -> GlImmediate.letter(at + 8);
            case LINE -> GlImmediate.line(at + 16, memGetInt(at + 8));
            case TAKE_LISTS -> GlLists.take(memGetInt(at + 8), memGetInt(at + 12));
            case TRACE_START -> Trace.start(Trace.key(), memGetInt(at + 12) != 0, memGetInt(at + 8));
            case TRACE_PAUSE -> Trace.pause(memGetInt(at + 8) != 0);
            case TRACE_SPLIT -> Trace.split(memGetInt(at + 8));
            case TRACE_STOP -> {
                HASHES.set((int) tracesDone & TRACES - 1, Trace.stop());
                tracesDone++;
            }
            case FENCE -> SERIALS.set(memGetInt(at + 8), Frames.serial);
            case BUFFER_NAMES -> {
                GlBuffers.nglGenBuffers(NAMES, NAME);
                int first = (bufferBatches & 1) * NAMES;
                for (int i = 0; i < NAMES; i++) BUFFERS.set(first + i, memGetInt(NAME + i * 4L));
                bufferBatches++;
            }
            case CALL_LIST -> GlLists.glCallList(memGetInt(at + 8));
            case DELETE_LISTS -> GlLists.glDeleteLists(memGetInt(at + 8), memGetInt(at + 12));
            case MULTI_DRAW -> {
                int count = memGetInt(at + 16);
                long offsets = at + 32 + (count * 4 + 7 & -8);
                GlDraw.nglMultiDrawElementsBaseVertex(memGetInt(at + 8), at + 32, memGetInt(at + 12), offsets, count, memGetInt(at + 20) == 0 ? 0 : offsets + count * 8L);
            }
            default -> throw new IllegalStateException("Unknown command " + command);
        }
    }

    private static GlVertexArray swapIn(long at, int count) {
        GlVertexArray array = GlState.vertexArray;
        for (int i = 0; i < count; i++, at += 16) {
            int source = memGetInt(at);
            SOURCES[i] = source;
            POINTERS[i] = array.pointer[source];
            array.pointer[source] = memGetLong(at + 8);
        }
        return array;
    }

    private static void swapOut(GlVertexArray array, int count) {
        for (int i = 0; i < count; i++) array.pointer[SOURCES[i]] = POINTERS[i];
    }

    static long hash(long trace) {
        return tracesDone - trace > TRACES - 1 ? 0 : HASHES.get((int) trace & TRACES - 1);
    }
}
