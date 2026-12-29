package net.nostalgica.reveritas.vulkan.gl;

import static org.lwjgl.system.MemoryUtil.memCopy;
import static org.lwjgl.system.MemoryUtil.memGetByte;
import static org.lwjgl.system.MemoryUtil.memGetInt;
import static org.lwjgl.system.MemoryUtil.memGetLong;
import static org.lwjgl.system.MemoryUtil.memGetShort;
import static org.lwjgl.system.MemoryUtil.memPutByte;
import static org.lwjgl.system.MemoryUtil.memPutInt;
import static org.lwjgl.system.MemoryUtil.memPutLong;
import static org.lwjgl.system.MemoryUtil.memPutShort;

import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.opengl.GL30C;

/** Copies pixel rectangles between memory layouts. A layout is a component order and a GL type, see {@link PixelFormats}. */
final class PixelConvert {
    private static final double[] PIXEL = new double[4];

    private PixelConvert() {
    }

    /**
     * @param opaque  read alpha as one, for RGB textures that live in RGBA images
     * @param integer keep integer values instead of mapping them to 0..1
     */
    static void convert(long source, int sourceOrder, int sourceType, boolean sourceSwap, long sourceRow, long sourceImage,
            long target, int targetOrder, int targetType, boolean targetSwap, long targetRow, long targetImage,
            int width, int height, int depth, boolean opaque, boolean integer) {
        int stored = storedOrder(sourceOrder), sourceBytes = byteOrder(stored, sourceType, sourceSwap);
        int targetBytes = byteOrder(targetOrder, targetType, targetSwap);
        int sourcePixel = PixelFormats.pixelSize(sourceOrder, sourceType);
        int targetPixel = PixelFormats.pixelSize(targetOrder, targetType);
        boolean same = sourceBytes != 0 ? sourceBytes == targetBytes
                : stored == targetOrder && sourceType == targetType && !sourceSwap && !targetSwap;
        // Alpha is the last byte of both common orders; everything else that must be opaque takes the general path.
        boolean copy = same && !opaque;
        boolean bytes4 = sourceBytes != 0 && targetBytes != 0 && PixelFormats.count(sourceBytes) == 4 && PixelFormats.count(targetBytes) == 4
                && lastIsAlpha(sourceBytes) && lastIsAlpha(targetBytes);
        boolean bytes3to4 = sourceBytes != 0 && targetBytes != 0 && PixelFormats.count(sourceBytes) == 3 && lastIsAlpha(targetBytes) && PixelFormats.count(targetBytes) == 4;
        boolean bytes4to3 = sourceBytes != 0 && targetBytes != 0 && PixelFormats.count(targetBytes) == 3 && lastIsAlpha(sourceBytes) && PixelFormats.count(sourceBytes) == 4;
        long rowBytes = (long) width * sourcePixel;
        if (copy && sourceRow == rowBytes && targetRow == rowBytes && (depth == 1 || sourceImage == rowBytes * height && targetImage == sourceImage)) {
            memCopy(source, target, rowBytes * height * depth);
            return;
        }
        boolean swapRedBlue = (sourceBytes & 7) != (targetBytes & 7);
        for (int z = 0; z < depth; z++) {
            for (int y = 0; y < height; y++) {
                long from = source + z * sourceImage + y * sourceRow, to = target + z * targetImage + y * targetRow;
                if (copy) memCopy(from, to, rowBytes);
                else if (bytes4) bytes4(from, to, width, swapRedBlue, opaque);
                else if (bytes3to4) bytes3to4(from, to, width, swapRedBlue);
                else if (bytes4to3) bytes4to3(from, to, width, swapRedBlue);
                else general(from, sourceOrder, sourceType, sourceSwap, sourcePixel, to, targetOrder, targetType, targetSwap, targetPixel, width, opaque, integer);
            }
        }
    }

    /** The order a client layout is written in: luminance fills red, green and blue alike, so its bytes are the red ones. */
    private static int storedOrder(int order) {
        return (order & 7) == 4 ? order & ~7 : order;
    }

    private static boolean lastIsAlpha(int order) {
        return (order >> 9 & 7) == 3;
    }

    /** Order of the bytes in memory when every component is one unsigned byte, else 0. */
    static int byteOrder(int order, int type, boolean swap) {
        if (type == GL11C.GL_UNSIGNED_BYTE) return order;
        if (PixelFormats.count(order) != 4 || type != GL12C.GL_UNSIGNED_INT_8_8_8_8 && type != GL12C.GL_UNSIGNED_INT_8_8_8_8_REV) return 0;
        if (type == GL12C.GL_UNSIGNED_INT_8_8_8_8_REV != swap) return order;
        return order & 0xF000 | (order & 7) << 9 | (order >> 3 & 7) << 6 | (order >> 6 & 7) << 3 | order >> 9 & 7;
    }

    private static void bytes4(long from, long to, int width, boolean swapRedBlue, boolean opaque) {
        long alpha = opaque ? 0xFF000000FF000000L : 0;
        int x = 0;
        if (swapRedBlue) {
            for (; x + 1 < width; x += 2) {
                long v = memGetLong(from + x * 4L);
                memPutLong(to + x * 4L, v & 0xFF00FF00FF00FF00L | (v & 0x000000FF000000FFL) << 16 | v >>> 16 & 0x000000FF000000FFL | alpha);
            }
            if (x < width) {
                int v = memGetInt(from + x * 4L);
                memPutInt(to + x * 4L, v & 0xFF00FF00 | (v & 255) << 16 | v >>> 16 & 255 | (int) alpha);
            }
        } else {
            for (; x < width; x++) memPutInt(to + x * 4L, memGetInt(from + x * 4L) | (int) alpha);
        }
    }

    private static void bytes3to4(long from, long to, int width, boolean swapRedBlue) {
        int first = swapRedBlue ? 16 : 0, last = 16 - first;
        for (int x = 0; x < width; x++, from += 3) {
            memPutInt(to + x * 4L, (memGetByte(from) & 255) << first | (memGetByte(from + 1) & 255) << 8 | (memGetByte(from + 2) & 255) << last | 0xFF000000);
        }
    }

    private static void bytes4to3(long from, long to, int width, boolean swapRedBlue) {
        int first = swapRedBlue ? 16 : 0, last = 16 - first;
        for (int x = 0; x < width; x++, to += 3) {
            int v = memGetInt(from + x * 4L);
            memPutByte(to, (byte) (v >> first));
            memPutByte(to + 1, (byte) (v >> 8));
            memPutByte(to + 2, (byte) (v >> last));
        }
    }

    private static void general(long from, int sourceOrder, int sourceType, boolean sourceSwap, int sourcePixel,
            long to, int targetOrder, int targetType, boolean targetSwap, int targetPixel, int width, boolean opaque, boolean integer) {
        for (int x = 0; x < width; x++) {
            decode(from + (long) x * sourcePixel, sourceOrder, sourceType, sourceSwap, integer);
            if (opaque) PIXEL[3] = 1;
            encode(to + (long) x * targetPixel, targetOrder, targetType, targetSwap, integer);
        }
    }

    /** Bit widths of the fields of a packed type in component order, from the first component on. */
    private static int fields(int type) {
        return switch (type) {
            case GL12C.GL_UNSIGNED_BYTE_3_3_2, GL12C.GL_UNSIGNED_BYTE_2_3_3_REV -> 0x0233;
            case GL12C.GL_UNSIGNED_SHORT_5_6_5, GL12C.GL_UNSIGNED_SHORT_5_6_5_REV -> 0x0565;
            case GL12C.GL_UNSIGNED_SHORT_4_4_4_4, GL12C.GL_UNSIGNED_SHORT_4_4_4_4_REV -> 0x4444;
            case GL12C.GL_UNSIGNED_SHORT_5_5_5_1, GL12C.GL_UNSIGNED_SHORT_1_5_5_5_REV -> 0x1555;
            case GL12C.GL_UNSIGNED_INT_8_8_8_8, GL12C.GL_UNSIGNED_INT_8_8_8_8_REV -> 0x8888;
            case GL12C.GL_UNSIGNED_INT_10_10_10_2, GL12C.GL_UNSIGNED_INT_2_10_10_10_REV -> 0x2AAA;
            default -> 0;
        };
    }

    /** Whether the first component sits in the lowest bits. */
    private static boolean reversed(int type) {
        return switch (type) {
            case GL12C.GL_UNSIGNED_BYTE_2_3_3_REV, GL12C.GL_UNSIGNED_SHORT_5_6_5_REV, GL12C.GL_UNSIGNED_SHORT_4_4_4_4_REV,
                    GL12C.GL_UNSIGNED_SHORT_1_5_5_5_REV, GL12C.GL_UNSIGNED_INT_8_8_8_8_REV, GL12C.GL_UNSIGNED_INT_2_10_10_10_REV ->
                true;
            default -> false;
        };
    }

    private static int read(long at, int size, boolean swap) {
        return switch (size) {
            case 1 -> memGetByte(at) & 255;
            case 2 -> (swap ? Short.reverseBytes(memGetShort(at)) : memGetShort(at)) & 0xFFFF;
            default -> swap ? Integer.reverseBytes(memGetInt(at)) : memGetInt(at);
        };
    }

    private static void write(long at, int size, boolean swap, int value) {
        switch (size) {
            case 1 -> memPutByte(at, (byte) value);
            case 2 -> memPutShort(at, swap ? Short.reverseBytes((short) value) : (short) value);
            default -> memPutInt(at, swap ? Integer.reverseBytes(value) : value);
        }
    }

    private static void store(int component, double value) {
        if (component == 4) PIXEL[0] = PIXEL[1] = PIXEL[2] = value;
        else PIXEL[component] = value;
    }

    private static double load(int component) {
        return component == 4 ? PIXEL[0] + PIXEL[1] + PIXEL[2] : PIXEL[component];
    }

    private static void decode(long at, int order, int type, boolean swap, boolean integer) {
        PIXEL[0] = PIXEL[1] = PIXEL[2] = 0;
        PIXEL[3] = 1;
        int size = PixelFormats.typeSize(type), count = PixelFormats.count(order), fields = fields(type);
        if (fields != 0) {
            int bits = read(at, size, swap);
            int shift = reversed(type) ? 0 : size * 8;
            for (int i = 0; i < count; i++) {
                int width = fields >> i * 4 & 15;
                if (!reversed(type)) shift -= width;
                int mask = (1 << width) - 1;
                int value = bits >>> shift & mask;
                if (reversed(type)) shift += width;
                store(order >> i * 3 & 7, integer ? value : value / (double) mask);
            }
        } else if (type == GL30C.GL_UNSIGNED_INT_10F_11F_11F_REV) {
            int bits = read(at, 4, swap);
            PIXEL[0] = smallFloat(bits & 0x7FF, 6);
            PIXEL[1] = smallFloat(bits >>> 11 & 0x7FF, 6);
            PIXEL[2] = smallFloat(bits >>> 22, 5);
        } else if (type == GL30C.GL_UNSIGNED_INT_5_9_9_9_REV) {
            int bits = read(at, 4, swap);
            double scale = Math.scalb(1.0, (bits >>> 27) - 24);
            for (int i = 0; i < 3; i++) PIXEL[i] = (bits >>> i * 9 & 511) * scale;
        } else {
            for (int i = 0; i < count; i++) {
                int bits = read(at + (long) i * size, size, swap);
                store(order >> i * 3 & 7, switch (type) {
                    case GL11C.GL_BYTE -> integer ? (byte) bits : Math.max((byte) bits / 127.0, -1);
                    case GL11C.GL_UNSIGNED_SHORT -> integer ? bits : bits / 65535.0;
                    case GL11C.GL_SHORT -> integer ? (short) bits : Math.max((short) bits / 32767.0, -1);
                    case GL11C.GL_UNSIGNED_INT -> integer ? Integer.toUnsignedLong(bits) : Integer.toUnsignedLong(bits) / 4294967295.0;
                    case GL11C.GL_INT -> integer ? bits : Math.max(bits / 2147483647.0, -1);
                    case GL11C.GL_FLOAT -> Float.intBitsToFloat(bits);
                    case GL30C.GL_HALF_FLOAT -> Float.float16ToFloat((short) bits);
                    default -> integer ? bits : bits / 255.0;
                });
            }
        }
    }

    private static int unsigned(double value, double max, boolean integer) {
        return (int) (long) (integer ? Math.clamp(value, 0, max) : Math.floor(Math.clamp(value, 0, 1) * max + 0.5));
    }

    private static int signed(double value, double max, boolean integer) {
        return (int) (integer ? Math.clamp(value, -max - 1, max) : Math.rint(Math.clamp(value, -1, 1) * max));
    }

    private static void encode(long at, int order, int type, boolean swap, boolean integer) {
        int size = PixelFormats.typeSize(type), count = PixelFormats.count(order), fields = fields(type);
        if (fields != 0) {
            int bits = 0, shift = reversed(type) ? 0 : size * 8;
            for (int i = 0; i < count; i++) {
                int width = fields >> i * 4 & 15;
                if (!reversed(type)) shift -= width;
                bits |= unsigned(load(order >> i * 3 & 7), (1 << width) - 1, integer) << shift;
                if (reversed(type)) shift += width;
            }
            write(at, size, swap, bits);
        } else if (type == GL30C.GL_UNSIGNED_INT_10F_11F_11F_REV) {
            write(at, 4, swap, toSmallFloat(PIXEL[0], 6) | toSmallFloat(PIXEL[1], 6) << 11 | toSmallFloat(PIXEL[2], 5) << 22);
        } else if (type == GL30C.GL_UNSIGNED_INT_5_9_9_9_REV) {
            write(at, 4, swap, toSharedExponent());
        } else {
            for (int i = 0; i < count; i++) {
                double value = load(order >> i * 3 & 7);
                write(at + (long) i * size, size, swap, switch (type) {
                    case GL11C.GL_BYTE -> signed(value, 127, integer);
                    case GL11C.GL_UNSIGNED_SHORT -> unsigned(value, 65535, integer);
                    case GL11C.GL_SHORT -> signed(value, 32767, integer);
                    case GL11C.GL_UNSIGNED_INT -> unsigned(value, 4294967295.0, integer);
                    case GL11C.GL_INT -> signed(value, 2147483647, integer);
                    case GL11C.GL_FLOAT -> Float.floatToRawIntBits((float) value);
                    case GL30C.GL_HALF_FLOAT -> Float.floatToFloat16((float) value);
                    default -> unsigned(value, 255, integer);
                });
            }
        }
    }

    /** Unsigned float with 5 exponent bits: same exponent range as a half float, fewer mantissa bits. */
    private static double smallFloat(int bits, int mantissa) {
        return Float.float16ToFloat((short) (bits << 10 - mantissa));
    }

    private static int toSmallFloat(double value, int mantissa) {
        if (!(value > 0)) return 0;
        int drop = 10 - mantissa;
        int half = Float.floatToFloat16((float) value) & 0x7FFF;
        return half >= 0x7C00 ? 0x1F << mantissa : Math.min(half + (1 << drop - 1) >> drop, (0x1F << mantissa) - 1);
    }

    private static int toSharedExponent() {
        double max = 0;
        for (int i = 0; i < 3; i++) max = Math.max(max, Math.clamp(PIXEL[i], 0, 65408));
        int exponent = Math.max(-16, max == 0 ? -16 : Math.getExponent(max)) + 16;
        if (Math.floor(max / Math.scalb(1.0, exponent - 24) + 0.5) == 512) exponent++;
        double scale = Math.scalb(1.0, exponent - 24);
        int bits = exponent << 27;
        for (int i = 0; i < 3; i++) bits |= (int) Math.floor(Math.clamp(PIXEL[i], 0, 65408) / scale + 0.5) << i * 9;
        return bits;
    }

    /** One client pixel as four raw 32-bit values for a Vulkan clear: floats, or integers for integer formats. */
    static void clearValue(long pixel, int format, int type, boolean integer, int[] out) {
        decode(pixel, PixelFormats.clientOrder(format), type, false, integer);
        for (int i = 0; i < 4; i++) out[i] = integer ? (int) (long) PIXEL[i] : Float.floatToRawIntBits((float) PIXEL[i]);
    }
}
