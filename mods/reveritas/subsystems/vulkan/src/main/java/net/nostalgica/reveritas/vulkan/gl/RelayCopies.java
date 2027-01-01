package net.nostalgica.reveritas.vulkan.gl;

import net.nostalgica.reveritas.vulkan.relay.Relay;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL11C;

public final class RelayCopies {
    private RelayCopies() {
    }

    public static int sized(long data, int count, int unit) {
        return data == 0 || count <= 0 ? 0 : fit((long) count * unit);
    }

    private static int fit(long bytes) {
        return bytes < 0 || bytes > Relay.MAX_COPY ? -1 : (int) bytes;
    }

    private static boolean unpacksBuffer() {
        RelayState.know(RelayState.ARRAYS);
        return RelayState.unpackBuffer != 0;
    }

    public static int compressed(int size, long pixels) {
        return unpacksBuffer() ? 0 : sized(pixels, size, 1);
    }

    private static int pixels(int width, int height, int depth, int format, int type, long pixels) {
        if (pixels == 0 || width <= 0 || height <= 0 || depth <= 0 || unpacksBuffer()) return 0;
        int order = PixelFormats.clientOrder(format), typeSize = PixelFormats.typeSize(type);
        if (order == 0 || typeSize == 0) return 0;
        RelayState.know(RelayState.STORE);
        int[] store = RelayState.store;
        int size = PixelFormats.pixelSize(order, type), alignment = store[PixelTransfer.ALIGNMENT];
        int length = store[PixelTransfer.ROW_LENGTH] > 0 ? store[PixelTransfer.ROW_LENGTH] : width;
        long row = (long) length * size + alignment - 1 & -alignment;
        long image = row * (store[PixelTransfer.IMAGE_HEIGHT] > 0 ? store[PixelTransfer.IMAGE_HEIGHT] : height);
        long skipped = (long) store[PixelTransfer.SKIP_PIXELS] * size + store[PixelTransfer.SKIP_ROWS] * row + store[PixelTransfer.SKIP_IMAGES] * image;
        if (depth == 1 && store[PixelTransfer.SKIP_IMAGES] != 0) return -1;
        return fit(skipped + image * (depth - 1) + row * (height - 1) + (long) width * size);
    }

    public static int nglTexImage1D(int target, int level, int internalFormat, int width, int border, int format, int type, long pixels) {
        return pixels(width, 1, 1, format, type, pixels);
    }

    public static int nglTexImage2D(int target, int level, int internalFormat, int width, int height, int border, int format, int type, long pixels) {
        return pixels(width, height, 1, format, type, pixels);
    }

    public static int nglTexImage3D(int target, int level, int internalFormat, int width, int height, int depth, int border, int format, int type, long pixels) {
        return pixels(width, height, depth, format, type, pixels);
    }

    public static int nglTexSubImage1D(int target, int level, int x, int width, int format, int type, long pixels) {
        return pixels(width, 1, 1, format, type, pixels);
    }

    public static int nglTexSubImage2D(int target, int level, int x, int y, int width, int height, int format, int type, long pixels) {
        return pixels(width, height, 1, format, type, pixels);
    }

    public static int nglTexSubImage3D(int target, int level, int x, int y, int z, int width, int height, int depth, int format, int type, long pixels) {
        return pixels(width, height, depth, format, type, pixels);
    }

    public static int nglTextureSubImage2D(int texture, int level, int x, int y, int width, int height, int format, int type, long pixels) {
        return pixels(width, height, 1, format, type, pixels);
    }

    public static int nglTextureSubImage2D(int texture, int target, int level, int x, int y, int width, int height, int format, int type, long pixels) {
        return pixels(width, height, 1, format, type, pixels);
    }

    public static int nglBufferData(int target, long size, long data, int usage) {
        return data == 0 ? 0 : fit(size);
    }

    public static int nglBufferSubData(int target, long offset, long size, long data) {
        return data == 0 || size <= 0 ? 0 : fit(size);
    }

    public static int nglBufferStorage(int target, long size, long data, int flags) {
        return data == 0 ? 0 : fit(size);
    }

    public static int nglCallLists(int count, int type, long lists) {
        int unit = switch (type) {
            case GL11C.GL_BYTE, GL11C.GL_UNSIGNED_BYTE -> 1;
            case GL11C.GL_SHORT, GL11C.GL_UNSIGNED_SHORT, GL11.GL_2_BYTES -> 2;
            case GL11.GL_3_BYTES -> 3;
            case GL11C.GL_INT, GL11C.GL_UNSIGNED_INT, GL11C.GL_FLOAT, GL11.GL_4_BYTES -> 4;
            default -> 0;
        };
        return sized(lists, count, unit);
    }

    private static int buffersOnly() {
        return RelayState.arrays().fromGame() == 0 ? 0 : -1;
    }

    private static int indexBuffersOnly() {
        RelayArrays arrays = RelayState.arrays();
        return arrays.fromGame() == 0 && arrays.elementBuffer != 0 ? 0 : -1;
    }

    private static int indirectBuffersOnly() {
        return buffersOnly() == 0 && RelayState.indirectBuffer != 0 ? 0 : -1;
    }

    public static int glArrayElement(int index) {
        return buffersOnly();
    }

    public static int glDrawArraysInstanced(int mode, int first, int count, int instances) {
        return buffersOnly();
    }

    public static int glDrawArraysInstancedBaseInstance(int mode, int first, int count, int instances, int baseInstance) {
        return buffersOnly();
    }

    public static int nglDrawElementsInstanced(int mode, int count, int type, long indices, int instances) {
        return indexBuffersOnly();
    }

    public static int nglDrawElementsInstancedBaseVertex(int mode, int count, int type, long indices, int instances, int baseVertex) {
        return indexBuffersOnly();
    }

    public static int nglDrawElementsInstancedBaseInstance(int mode, int count, int type, long indices, int instances, int baseInstance) {
        return indexBuffersOnly();
    }

    public static int nglDrawElementsInstancedBaseVertexBaseInstance(int mode, int count, int type, long indices, int instances, int baseVertex, int baseInstance) {
        return indexBuffersOnly();
    }

    public static int nglDrawArraysIndirect(int mode, long indirect) {
        return indirectBuffersOnly();
    }

    public static int nglDrawElementsIndirect(int mode, int type, long indirect) {
        return indirectBuffersOnly() == 0 ? indexBuffersOnly() : -1;
    }

    public static int nglMultiDrawArraysIndirect(int mode, long indirect, int drawCount, int stride) {
        return indirectBuffersOnly();
    }

    public static int nglMultiDrawElementsIndirect(int mode, int type, long indirect, int drawCount, int stride) {
        return indirectBuffersOnly() == 0 ? indexBuffersOnly() : -1;
    }

    public static int nglDebugMessageInsert(int source, int type, int id, int severity, int length, long message) {
        return 0;
    }

    public static int nglPushDebugGroup(int source, int id, int length, long message) {
        return 0;
    }

    public static int nglObjectLabel(int identifier, int name, int length, long label) {
        return 0;
    }

    public static int nglVertexPointer(int size, int type, int stride, long pointer) {
        return 0;
    }

    public static int nglNormalPointer(int type, int stride, long pointer) {
        return 0;
    }

    public static int nglColorPointer(int size, int type, int stride, long pointer) {
        return 0;
    }

    public static int nglSecondaryColorPointer(int size, int type, int stride, long pointer) {
        return 0;
    }

    public static int nglFogCoordPointer(int type, int stride, long pointer) {
        return 0;
    }

    public static int nglTexCoordPointer(int size, int type, int stride, long pointer) {
        return 0;
    }

    public static int nglVertexAttribPointer(int index, int size, int type, boolean normalized, int stride, long pointer) {
        return 0;
    }

    public static int nglVertexAttribIPointer(int index, int size, int type, int stride, long pointer) {
        return 0;
    }

    public static int nglEdgeFlagPointer(int stride, long pointer) {
        return 0;
    }

    public static int nglIndexPointer(int type, int stride, long pointer) {
        return 0;
    }
}
