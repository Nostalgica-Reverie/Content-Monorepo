package net.nostalgica.reveritas.vulkan.gl;

import static org.lwjgl.system.MemoryUtil.memCopy;
import static org.lwjgl.system.MemoryUtil.memGetByte;
import static org.lwjgl.system.MemoryUtil.memGetInt;
import static org.lwjgl.system.MemoryUtil.memGetShort;
import static org.lwjgl.system.MemoryUtil.memPutByte;
import static org.lwjgl.system.MemoryUtil.memPutDouble;
import static org.lwjgl.system.MemoryUtil.memPutFloat;
import static org.lwjgl.system.MemoryUtil.memPutInt;
import static org.lwjgl.system.MemoryUtil.memPutLong;

import net.nostalgica.reveritas.vulkan.relay.Relay;
import net.nostalgica.reveritas.vulkan.vk.Frames;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL32C;

public final class RelayCalls {
    private static final int MAX_POLLS = 64;
    private static final int PAIR = 16;

    private static final double[] ANSWER = new double[16];
    private static final int[] sources = new int[Attr.COUNT], groupOf = new int[Attr.COUNT], groupStride = new int[Attr.COUNT];
    private static final long[] low = new long[Attr.COUNT], high = new long[Attr.COUNT], placed = new long[Attr.COUNT];
    private static int sourceCount, groupCount;
    private static long fences;
    private static int polls;
    private static long traces;
    private static int traceHead;
    private static int bufferName = RelayCommands.NAMES, buffersAsked;

    private RelayCalls() {
    }

    public static void glDrawArrays(int mode, int first, int count) {
        RelayArrays arrays = RelayState.arrays();
        int client = arrays.fromGame();
        if (count <= 0) client = 0;
        long bytes = client == 0 ? 0 : gather(arrays, client, count);
        if ((client & arrays.divided) != 0 || first < 0 && client != 0 || bytes > Relay.MAX_COPY) {
            Relay.waitFor("glDrawArrays");
            GlDraw.glDrawArrays(mode, first, count);
            return;
        }
        int table = 24 + sourceCount(client) * PAIR;
        long at = Relay.begin(RelayCommands.ARRAYS, table + (int) bytes);
        memPutInt(at + 8, mode);
        memPutInt(at + 12, first);
        memPutInt(at + 16, count);
        memPutInt(at + 20, sourceCount(client));
        if (client != 0) copy(arrays, at + 24, at + table, first, count);
        Relay.end();
    }

    private static int sourceCount(int client) {
        return client == 0 ? 0 : sourceCount;
    }

    private static long gather(RelayArrays arrays, int client, int count) {
        sourceCount = groupCount = 0;
        for (int left = client; left != 0; left &= left - 1) {
            int source = Integer.numberOfTrailingZeros(left), stride = arrays.stride[source], group = 0;
            long start = arrays.pointer[source], end = start + arrays.bytes[source];
            for (; group < groupCount; group++) {
                if (groupStride[group] != stride || Math.max(high[group], end) - Math.min(low[group], start) > stride) continue;
                low[group] = Math.min(low[group], start);
                high[group] = Math.max(high[group], end);
                break;
            }
            if (group == groupCount) {
                groupStride[groupCount] = stride;
                low[groupCount] = start;
                high[groupCount++] = end;
            }
            groupOf[sourceCount] = group;
            sources[sourceCount++] = source;
        }
        long total = 0;
        for (int i = 0; i < groupCount; i++) total += size(i, count);
        return total;
    }

    private static long size(int group, int count) {
        return (count - 1L) * groupStride[group] + high[group] - low[group] + 7 & -8;
    }

    private static void copy(RelayArrays arrays, long table, long data, int first, int count) {
        for (int i = 0; i < groupCount; i++) {
            long skipped = (long) first * groupStride[i];
            memCopy(low[i] + skipped, data, (count - 1L) * groupStride[i] + high[i] - low[i]);
            placed[i] = data - skipped - low[i];
            data += size(i, count);
        }
        for (int i = 0; i < sourceCount; i++, table += PAIR) {
            memPutInt(table, sources[i]);
            memPutLong(table + 8, arrays.pointer[sources[i]] + placed[groupOf[i]]);
        }
    }

    public static void nglMultiDrawArrays(int mode, long firsts, long counts, int drawCount) {
        for (int i = 0; i < drawCount; i++) glDrawArrays(mode, memGetInt(firsts + i * 4L), memGetInt(counts + i * 4L));
    }

    public static void nglDrawElements(int mode, int count, int type, long indices) {
        if (!elements(mode, count, type, indices, false, 0)) GlDraw.nglDrawElements(mode, count, type, indices);
    }

    public static void nglDrawRangeElements(int mode, int start, int end, int count, int type, long indices) {
        nglDrawElements(mode, count, type, indices);
    }

    public static void nglDrawElementsBaseVertex(int mode, int count, int type, long indices, int baseVertex) {
        if (!elements(mode, count, type, indices, true, baseVertex)) GlDraw.nglDrawElementsBaseVertex(mode, count, type, indices, baseVertex);
    }

    public static void nglDrawRangeElementsBaseVertex(int mode, int start, int end, int count, int type, long indices, int baseVertex) {
        nglDrawElementsBaseVertex(mode, count, type, indices, baseVertex);
    }

    private static int indexSize(int type) {
        return type == GL11C.GL_UNSIGNED_BYTE ? 1 : type == GL11C.GL_UNSIGNED_SHORT ? 2 : type == GL11C.GL_UNSIGNED_INT ? 4 : 0;
    }

    private static boolean elements(int mode, int count, int type, long indices, boolean based, int baseVertex) {
        RelayArrays arrays = RelayState.arrays();
        int client = count <= 0 ? 0 : arrays.fromGame(), size = indexSize(type);
        boolean ownIndices = arrays.elementBuffer == 0 && indices != 0 && count > 0;
        long indexBytes = ownIndices ? (long) count * size + 7 & -8 : 0, bytes = 0;
        int first = 0, vertices = 0;
        boolean waits = size == 0 || indexBytes > Relay.MAX_COPY || client != 0 && (!ownIndices || RelayState.restarts || (client & arrays.divided) != 0);
        if (!waits && client != 0) {
            int min = Integer.MAX_VALUE, max = 0;
            for (int i = 0; i < count; i++) {
                int index = size == 1 ? memGetByte(indices + i) & 0xFF : size == 2 ? memGetShort(indices + i * 2L) & 0xFFFF : memGetInt(indices + i * 4L);
                min = Math.min(min, index);
                max = Math.max(max, index);
            }
            first = min + baseVertex;
            vertices = max - min + 1;
            waits = min < 0 || first < 0 || vertices <= 0;
            if (!waits) bytes = gather(arrays, client, vertices);
        }
        if (waits || indexBytes + bytes > Relay.MAX_COPY) {
            Relay.waitFor("glDrawElements");
            return false;
        }
        int table = 40 + sourceCount(client) * PAIR;
        long at = Relay.begin(RelayCommands.ELEMENTS, table + (int) (indexBytes + bytes));
        memPutInt(at + 8, mode);
        memPutInt(at + 12, count);
        memPutInt(at + 16, type);
        memPutInt(at + 20, sourceCount(client));
        memPutInt(at + 24, baseVertex);
        memPutInt(at + 28, based ? 1 : 0);
        Relay.putCopy(at + 32, indices, at + table, ownIndices ? count * size : 0);
        if (client != 0) copy(arrays, at + 40, at + table + indexBytes, first, vertices);
        Relay.end();
        return true;
    }

    public static boolean glIsEnabled(int cap) {
        int known = RelayState.isEnabled(cap);
        if (known >= 0) return known != 0;
        Relay.waitFor("glIsEnabled");
        return GlFixed.glIsEnabled(cap);
    }

    public static void nglGetFloatv(int name, long out) {
        float[] matrix = RelayState.matrix(name);
        if (matrix != null) {
            for (int i = 0; i < 16; i++) memPutFloat(out + i * 4L, matrix[i]);
            return;
        }
        int count = Math.abs(RelayState.get(name, ANSWER));
        for (int i = 0; i < count; i++) memPutFloat(out + i * 4L, (float) ANSWER[i]);
        if (count != 0) return;
        Relay.waitFor("glGetFloat");
        GlGet.nglGetFloatv(name, out);
    }

    public static void nglGetDoublev(int name, long out) {
        float[] matrix = RelayState.matrix(name);
        int count = matrix != null ? 16 : Math.abs(RelayState.get(name, ANSWER));
        for (int i = 0; i < count; i++) memPutDouble(out + i * 8L, matrix != null ? matrix[i] : ANSWER[i]);
        if (count != 0) return;
        Relay.waitFor("glGetDouble");
        GlGet.nglGetDoublev(name, out);
    }

    public static void nglGetIntegerv(int name, long out) {
        int count = RelayState.get(name, ANSWER);
        for (int i = 0; i < Math.abs(count); i++) memPutInt(out + i * 4L, (int) GlGet.integer(ANSWER[i], count < 0));
        if (count != 0) return;
        Relay.waitFor("glGetInteger");
        GlGet.nglGetIntegerv(name, out);
    }

    public static void nglGetBooleanv(int name, long out) {
        int count = Math.abs(RelayState.get(name, ANSWER));
        for (int i = 0; i < count; i++) memPutByte(out + i, (byte) (ANSWER[i] != 0 ? 1 : 0));
        if (count != 0) return;
        Relay.waitFor("glGetBoolean");
        GlGet.nglGetBooleanv(name, out);
    }

    public static int glGenLists(int range) {
        if (range <= 0) {
            Relay.waitFor("glGenLists");
            return GlLists.glGenLists(range);
        }
        int first = RelayState.takeLists(range);
        long at = Relay.begin(RelayCommands.TAKE_LISTS, 16);
        memPutInt(at + 8, first);
        memPutInt(at + 12, range);
        Relay.end();
        return first;
    }

    public static void nglGenBuffers(int count, long names) {
        for (int i = 0; i < count; i++) memPutInt(names + i * 4L, newBuffer());
    }

    private static int newBuffer() {
        if (bufferName == RelayCommands.NAMES) {
            if (buffersAsked == 0) askBuffers();
            if (RelayCommands.bufferBatches < buffersAsked) Relay.waitFor("glGenBuffers");
            bufferName = 0;
            askBuffers();
        }
        return RelayCommands.BUFFERS.get((buffersAsked & 1) * RelayCommands.NAMES + bufferName++);
    }

    private static void askBuffers() {
        buffersAsked++;
        Relay.begin(RelayCommands.BUFFER_NAMES, 8);
        Relay.end();
    }

    public static void glCallList(int list) {
        RelayState.Live live = RelayState.live(list);
        if (live == null) {
            call(list);
            return;
        }
        boolean recorded = RelayState.isRecording();
        Object before = RelayState.keep();
        for (; live != null; live = RelayState.live(list)) {
            call(list);
            if (recorded) {
                traceLive(live.part);
                tracePause(true);
            }
            live.enter();
            live.part.run();
            live.leave();
            if (recorded) tracePause(false);
            list = live.next;
        }
        call(list);
        RelayState.restore(before);
    }

    private static void call(int list) {
        RelayState.glCallList(list);
        command(RelayCommands.CALL_LIST, list);
    }

    public static void glDeleteLists(int first, int range) {
        for (int i = 0; i < range; i++) {
            RelayState.Live live = RelayState.dropLive(first + i);
            if (live != null) glDeleteLists(live.next, 1);
        }
        RelayState.glDeleteLists(first, range);
        long at = Relay.begin(RelayCommands.DELETE_LISTS, 16);
        memPutInt(at + 8, first);
        memPutInt(at + 12, range);
        Relay.end();
    }

    public static boolean drawModel(long parts, int count) {
        if (!RelayState.drawsPlainly() || !RelayState.movesModels() || count > ModelParts.POSES) return false;
        int bytes = count * ModelParts.STRIDE;
        long at = Relay.begin(RelayCommands.MODEL, 16 + bytes);
        memPutInt(at + 8, count);
        memCopy(parts, at + 16, bytes);
        Relay.end();
        return true;
    }

    public static boolean drawItem(int list, int color) {
        if (RelayState.listing || RelayState.begun || RelayState.live(list) != null) return false;
        long at = Relay.begin(RelayCommands.ITEM, 16);
        memPutInt(at + 8, list);
        memPutInt(at + 12, color);
        Relay.end();
        RelayState.glCallList(list);
        return true;
    }

    public static void drawLetter(long corners) {
        long at = Relay.begin(RelayCommands.LETTER, 8, 80);
        memCopy(corners, at + 8, 80);
        Relay.end();
    }

    public static void drawLine(long corners, int letters) {
        if (letters <= 0) return;
        if (letters * 4 > GlDraw.SMALL_VERTICES || !RelayState.keepsLetterColor()) RelayState.forgetColor();
        long bytes = letters * 4L * GlDraw.LETTERS.stride;
        if (bytes > Relay.MAX_COPY) {
            Relay.waitFor("text");
            GlImmediate.line(corners, letters);
            return;
        }
        long at = Relay.begin(RelayCommands.LINE, 16, (int) bytes);
        memPutInt(at + 8, letters);
        memCopy(corners, at + 16, bytes);
        Relay.end();
    }

    public static void multiDraw(int mode, long counts, int type, long indices, int drawCount, long baseVertices) {
        RelayArrays arrays = RelayState.arrays();
        long bytes = drawCount * 16L;
        if (drawCount <= 0 || arrays.fromGame() != 0 || arrays.elementBuffer == 0 || bytes > Relay.MAX_COPY) {
            Relay.waitFor("glMultiDrawElements");
            GlDraw.nglMultiDrawElementsBaseVertex(mode, counts, type, indices, drawCount, baseVertices);
            return;
        }
        int countBytes = drawCount * 4 + 7 & -8, offsetBytes = drawCount * 8;
        long at = Relay.begin(RelayCommands.MULTI_DRAW, 32, countBytes + offsetBytes + (baseVertices == 0 ? 0 : countBytes)), data = at + 32;
        memPutInt(at + 8, mode);
        memPutInt(at + 12, type);
        memPutInt(at + 16, drawCount);
        memPutInt(at + 20, baseVertices == 0 ? 0 : 1);
        memCopy(counts, data, drawCount * 4L);
        memCopy(indices, data + countBytes, offsetBytes);
        if (baseVertices != 0) memCopy(baseVertices, data + countBytes + offsetBytes, drawCount * 4L);
        Relay.end();
    }

    public static void nglMultiDrawElements(int mode, long counts, int type, long indices, int drawCount) {
        multiDraw(mode, counts, type, indices, drawCount, 0);
    }

    public static void nglMultiDrawElementsBaseVertex(int mode, long counts, int type, long indices, int drawCount, long baseVertices) {
        multiDraw(mode, counts, type, indices, drawCount, baseVertices);
    }

    public static long traceKey() {
        return RelayState.key();
    }

    public static void traceStart(boolean keep) {
        traceHead = keep ? glGenLists(1) : 0;
        long at = Relay.begin(RelayCommands.TRACE_START, 16);
        memPutInt(at + 8, traceHead);
        memPutInt(at + 12, keep ? 1 : 0);
        Relay.end();
        RelayState.startTrace(traceHead);
    }

    private static void command(int command, int value) {
        long at = Relay.begin(command, 16);
        memPutInt(at + 8, value);
        Relay.end();
    }

    public static void tracePause(boolean paused) {
        command(RelayCommands.TRACE_PAUSE, paused ? 1 : 0);
        RelayState.pauseTrace(paused);
    }

    public static void traceLive(Runnable part) {
        if (!RelayState.isTracing()) return;
        int next = traceHead == 0 ? 0 : glGenLists(1);
        command(RelayCommands.TRACE_SPLIT, next);
        RelayState.splitTrace(part, next);
    }

    public static void traceStop() {
        Relay.begin(RelayCommands.TRACE_STOP, 8);
        Relay.end();
        RelayState.stopTrace();
        traces++;
    }

    public static int traceList() {
        return traceHead;
    }

    public static long trace() {
        return traces - 1;
    }

    public static boolean isTraced(long trace) {
        return RelayCommands.tracesDone > trace;
    }

    public static long traceHash(long trace) {
        return RelayCommands.hash(trace);
    }

    public static long glFenceSync(int condition, int flags) {
        int slot = (int) fences++ & RelayCommands.FENCES - 1;
        RelayCommands.SERIALS.set(slot, 0);
        command(RelayCommands.FENCE, slot);
        return fences << 16 | slot + 1;
    }

    public static boolean nglIsSync(long handle) {
        return handle > 0 && (handle >> 16) <= fences;
    }

    public static void glDeleteSync(long handle) {
    }

    private static long serial(long handle) {
        if (fences - (handle >> 16) >= RelayCommands.FENCES) return 0;
        return RelayCommands.SERIALS.get((int) handle - 1 & RelayCommands.FENCES - 1);
    }

    private static boolean isOld(long handle) {
        return fences - (handle >> 16) >= RelayCommands.FENCES;
    }

    private static boolean isDone(long handle) {
        if (isOld(handle)) return true;
        long serial = serial(handle);
        if (serial != 0 && Frames.reached(serial)) {
            polls = 0;
            return true;
        }
        if (++polls < MAX_POLLS) return false;
        polls = 0;
        Relay.waitFor("fence");
        return GlSync.nglClientWaitSync(serial(handle), 0, 0) != GL32C.GL_TIMEOUT_EXPIRED;
    }

    public static int nglClientWaitSync(long handle, int flags, long timeout) {
        if (timeout == 0 || isOld(handle)) return isDone(handle) ? GL32C.GL_ALREADY_SIGNALED : GL32C.GL_TIMEOUT_EXPIRED;
        Relay.waitFor("glClientWaitSync");
        return GlSync.nglClientWaitSync(serial(handle), flags, timeout);
    }

    public static void nglWaitSync(long handle, int flags, long timeout) {
    }

    public static void nglGetSynciv(long handle, int name, int size, long length, long values) {
        int value = switch (name) {
            case GL32C.GL_OBJECT_TYPE -> GL32C.GL_SYNC_FENCE;
            case GL32C.GL_SYNC_STATUS -> isDone(handle) ? GL32C.GL_SIGNALED : GL32C.GL_UNSIGNALED;
            case GL32C.GL_SYNC_CONDITION -> GL32C.GL_SYNC_GPU_COMMANDS_COMPLETE;
            default -> 0;
        };
        if (size > 0) memPutInt(values, value);
        if (length != 0) memPutInt(length, 1);
    }
}
