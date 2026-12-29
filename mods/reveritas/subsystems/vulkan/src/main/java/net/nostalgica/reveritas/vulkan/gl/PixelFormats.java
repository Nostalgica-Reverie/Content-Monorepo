package net.nostalgica.reveritas.vulkan.gl;

import java.util.HashMap;
import org.lwjgl.opengl.ARBTextureFloat;
import org.lwjgl.opengl.EXTTextureCompressionS3TC;
import org.lwjgl.opengl.EXTTextureSRGB;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL14C;
import org.lwjgl.opengl.GL21;
import org.lwjgl.opengl.GL21C;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL31C;
import org.lwjgl.opengl.GL33C;
import org.lwjgl.opengl.GL41C;
import org.lwjgl.opengl.GL42C;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VK12;
import org.lwjgl.vulkan.VkFormatProperties;
import net.nostalgica.reveritas.vulkan.vk.Vk;

/** GL internal formats and client pixel formats in Vulkan terms. */
public final class PixelFormats {
    /** Planes, equal to VkImageAspectFlagBits. */
    static final int COLOR = 1, DEPTH = 2, STENCIL = 4;

    /** Component orders: one octal digit per component, 0..3 = RGBA, 4 = luminance, plus the count from bit 12 on. */
    static final int RGBA = order(0, 1, 2, 3), BGRA = order(2, 1, 0, 3), ABGR = order(3, 2, 1, 0);
    static final int RGB = order(0, 1, 2), BGR = order(2, 1, 0), RG = order(0, 1), RED = order(0);
    /** Swizzle that changes nothing, see {@link GlTexture#swizzle}. */
    static final int IDENTITY = swizzle(0, 1, 2, 3);
    private static final int ZERO = 4, ONE = 5;

    /**
     * How a GL internal format is stored and read.
     *
     * @param vk     format of the image. sRGB images are UNORM so that rendering, clears and copies stay raw as in GL.
     * @param view   format of the sampling view
     * @param base   GL base internal format
     * @param planes aspect bits
     * @param block  bytes per 4x4 block for compressed formats, else 0
     */
    public record Format(int internal, int vk, int view, int base, int planes, boolean integer, int block,
            int red, int green, int blue, int alpha, int depthBits, int stencilBits) {
        int texelBits() {
            return block != 0 ? block / 2 : red + green + blue + alpha + depthBits + stencilBits;
        }
    }

    private static final HashMap<Integer, Format> CACHE = new HashMap<>();
    private static final int[] FEATURES = new int[200];

    private PixelFormats() {
    }

    private static int order(int... components) {
        int packed = components.length << 12;
        for (int i = 0; i < components.length; i++) packed |= components[i] << i * 3;
        return packed;
    }

    static int count(int order) {
        return order >> 12;
    }

    static int swizzle(int r, int g, int b, int a) {
        return r | g << 3 | b << 6 | a << 9;
    }

    /** Optimal tiling features, 0 when the format cannot be used at all. */
    static int features(int vk) {
        int known = FEATURES[vk];
        if (known == 0) {
            try (MemoryStack stack = MemoryStack.stackPush()) {
                VkFormatProperties properties = VkFormatProperties.malloc(stack);
                VK12.vkGetPhysicalDeviceFormatProperties(Vk.physicalDevice, vk, properties);
                known = FEATURES[vk] = properties.optimalTilingFeatures() | 1 << 31;
            }
        }
        return known & Integer.MAX_VALUE;
    }

    static boolean renderable(Format format) {
        return (features(format.vk) & (VK12.VK_FORMAT_FEATURE_COLOR_ATTACHMENT_BIT | VK12.VK_FORMAT_FEATURE_DEPTH_STENCIL_ATTACHMENT_BIT)) != 0;
    }

    /** Null for enums that are not internal formats. */
    static Format of(int internal) {
        Format known = CACHE.get(internal);
        if (known == null) {
            known = create(internal);
            if (known != null) CACHE.put(internal, known);
        }
        return known;
    }

    private static Format color(int internal, int vk, int base, int r, int g, int b, int a) {
        return new Format(internal, vk, vk, base, COLOR, false, 0, r, g, b, a, 0, 0);
    }

    private static Format integer(int internal, int vk, int base, int bits) {
        boolean g = base != GL11C.GL_RED, b = g && base != GL30C.GL_RG;
        return new Format(internal, vk, vk, base, COLOR, true, 0, bits, g ? bits : 0, b ? bits : 0, base == GL11C.GL_RGBA ? bits : 0, 0, 0);
    }

    private static Format srgb(int internal, int base) {
        return new Format(internal, VK12.VK_FORMAT_R8G8B8A8_UNORM, VK12.VK_FORMAT_R8G8B8A8_SRGB, base, COLOR, false, 0, 8, 8, 8, base == GL11C.GL_RGBA ? 8 : 0, 0, 0);
    }

    private static Format compressed(int internal, int vk, int base, int block) {
        if ((features(vk) & VK12.VK_FORMAT_FEATURE_SAMPLED_IMAGE_BIT) == 0) return null;
        return new Format(internal, vk, vk, base, COLOR, false, block, 8, 8, 8, base == GL11C.GL_RGBA ? 8 : 0, 0, 0);
    }

    // shortcut: every depth format is 32-bit float, use D24S8 where it exists if depth bandwidth shows up on desktop GPUs
    private static Format depth(int internal, int bits, boolean stencil) {
        int vk = stencil ? VK12.VK_FORMAT_D32_SFLOAT_S8_UINT : VK12.VK_FORMAT_D32_SFLOAT;
        return new Format(internal, vk, vk, stencil ? GL30C.GL_DEPTH_STENCIL : GL11C.GL_DEPTH_COMPONENT, stencil ? DEPTH | STENCIL : DEPTH, false, 0,
                0, 0, 0, 0, bits, stencil ? 8 : 0);
    }

    private static Format create(int f) {
        int rgba = GL11C.GL_RGBA, rgb = GL11C.GL_RGB, rg = GL30C.GL_RG, red = GL11C.GL_RED;
        return switch (f) {
            case 4, GL11C.GL_RGBA, GL11C.GL_RGBA8, GL12C.GL_BGRA, GL13C.GL_COMPRESSED_RGBA, GL11C.GL_RGBA2, GL11C.GL_RGBA4, GL11C.GL_RGB5_A1 ->
                color(f, VK12.VK_FORMAT_R8G8B8A8_UNORM, rgba, 8, 8, 8, 8);
            case 3, GL11C.GL_RGB, GL11C.GL_RGB8, GL12C.GL_BGR, GL13C.GL_COMPRESSED_RGB, GL11C.GL_RGB4, GL11C.GL_RGB5, GL11C.GL_R3_G3_B2, GL41C.GL_RGB565 ->
                color(f, VK12.VK_FORMAT_R8G8B8A8_UNORM, rgb, 8, 8, 8, 0);
            case GL21C.GL_SRGB_ALPHA, GL21C.GL_SRGB8_ALPHA8, GL21C.GL_COMPRESSED_SRGB_ALPHA -> srgb(f, rgba);
            case GL21C.GL_SRGB, GL21C.GL_SRGB8, GL21C.GL_COMPRESSED_SRGB -> srgb(f, rgb);
            case GL11C.GL_RGB10_A2 -> color(f, VK12.VK_FORMAT_A2B10G10R10_UNORM_PACK32, rgba, 10, 10, 10, 2);
            case GL11C.GL_RGB10 -> color(f, VK12.VK_FORMAT_A2B10G10R10_UNORM_PACK32, rgb, 10, 10, 10, 0);
            case GL33C.GL_RGB10_A2UI -> new Format(f, VK12.VK_FORMAT_A2B10G10R10_UINT_PACK32, VK12.VK_FORMAT_A2B10G10R10_UINT_PACK32, rgba, COLOR, true, 0, 10, 10, 10, 2, 0, 0);
            case GL11C.GL_RGBA16, GL11C.GL_RGBA12 -> color(f, VK12.VK_FORMAT_R16G16B16A16_UNORM, rgba, 16, 16, 16, 16);
            case GL11C.GL_RGB16, GL11C.GL_RGB12 -> color(f, VK12.VK_FORMAT_R16G16B16A16_UNORM, rgb, 16, 16, 16, 0);
            case GL30C.GL_RGBA16F -> color(f, VK12.VK_FORMAT_R16G16B16A16_SFLOAT, rgba, 16, 16, 16, 16);
            case GL30C.GL_RGB16F -> color(f, VK12.VK_FORMAT_R16G16B16A16_SFLOAT, rgb, 16, 16, 16, 0);
            case GL30C.GL_RGBA32F -> color(f, VK12.VK_FORMAT_R32G32B32A32_SFLOAT, rgba, 32, 32, 32, 32);
            case GL30C.GL_RGB32F -> color(f, VK12.VK_FORMAT_R32G32B32A32_SFLOAT, rgb, 32, 32, 32, 0);
            case GL30C.GL_R11F_G11F_B10F -> color(f, VK12.VK_FORMAT_B10G11R11_UFLOAT_PACK32, rgb, 11, 11, 10, 0);
            case GL30C.GL_RGB9_E5 -> color(f, VK12.VK_FORMAT_E5B9G9R9_UFLOAT_PACK32, rgb, 9, 9, 9, 0);
            case GL31C.GL_RGBA8_SNORM -> color(f, VK12.VK_FORMAT_R8G8B8A8_SNORM, rgba, 8, 8, 8, 8);
            case GL31C.GL_RGB8_SNORM -> color(f, VK12.VK_FORMAT_R8G8B8A8_SNORM, rgb, 8, 8, 8, 0);
            case GL31C.GL_RGBA16_SNORM -> color(f, VK12.VK_FORMAT_R16G16B16A16_SNORM, rgba, 16, 16, 16, 16);
            case GL31C.GL_RGB16_SNORM -> color(f, VK12.VK_FORMAT_R16G16B16A16_SNORM, rgb, 16, 16, 16, 0);
            case GL11C.GL_RED, GL30C.GL_R8, GL30C.GL_COMPRESSED_RED -> color(f, VK12.VK_FORMAT_R8_UNORM, red, 8, 0, 0, 0);
            case GL30C.GL_R16 -> color(f, VK12.VK_FORMAT_R16_UNORM, red, 16, 0, 0, 0);
            case GL30C.GL_R16F -> color(f, VK12.VK_FORMAT_R16_SFLOAT, red, 16, 0, 0, 0);
            case GL30C.GL_R32F -> color(f, VK12.VK_FORMAT_R32_SFLOAT, red, 32, 0, 0, 0);
            case GL31C.GL_R8_SNORM -> color(f, VK12.VK_FORMAT_R8_SNORM, red, 8, 0, 0, 0);
            case GL31C.GL_R16_SNORM -> color(f, VK12.VK_FORMAT_R16_SNORM, red, 16, 0, 0, 0);
            case GL30C.GL_RG, GL30C.GL_RG8, GL30C.GL_COMPRESSED_RG -> color(f, VK12.VK_FORMAT_R8G8_UNORM, rg, 8, 8, 0, 0);
            case GL30C.GL_RG16 -> color(f, VK12.VK_FORMAT_R16G16_UNORM, rg, 16, 16, 0, 0);
            case GL30C.GL_RG16F -> color(f, VK12.VK_FORMAT_R16G16_SFLOAT, rg, 16, 16, 0, 0);
            case GL30C.GL_RG32F -> color(f, VK12.VK_FORMAT_R32G32_SFLOAT, rg, 32, 32, 0, 0);
            case GL31C.GL_RG8_SNORM -> color(f, VK12.VK_FORMAT_R8G8_SNORM, rg, 8, 8, 0, 0);
            case GL31C.GL_RG16_SNORM -> color(f, VK12.VK_FORMAT_R16G16_SNORM, rg, 16, 16, 0, 0);
            case 1, GL11.GL_LUMINANCE, GL11.GL_LUMINANCE8, GL11.GL_LUMINANCE4, GL13.GL_COMPRESSED_LUMINANCE, GL21.GL_SLUMINANCE, GL21.GL_SLUMINANCE8 ->
                color(f, VK12.VK_FORMAT_R8_UNORM, GL11.GL_LUMINANCE, 8, 0, 0, 0);
            case GL11.GL_LUMINANCE12, GL11.GL_LUMINANCE16 -> color(f, VK12.VK_FORMAT_R16_UNORM, GL11.GL_LUMINANCE, 16, 0, 0, 0);
            case ARBTextureFloat.GL_LUMINANCE16F_ARB -> color(f, VK12.VK_FORMAT_R16_SFLOAT, GL11.GL_LUMINANCE, 16, 0, 0, 0);
            case ARBTextureFloat.GL_LUMINANCE32F_ARB -> color(f, VK12.VK_FORMAT_R32_SFLOAT, GL11.GL_LUMINANCE, 32, 0, 0, 0);
            case GL11C.GL_ALPHA, GL11.GL_ALPHA8, GL11.GL_ALPHA4, GL13.GL_COMPRESSED_ALPHA -> color(f, VK12.VK_FORMAT_R8_UNORM, GL11C.GL_ALPHA, 0, 0, 0, 8);
            case GL11.GL_ALPHA12, GL11.GL_ALPHA16 -> color(f, VK12.VK_FORMAT_R16_UNORM, GL11C.GL_ALPHA, 0, 0, 0, 16);
            case ARBTextureFloat.GL_ALPHA16F_ARB -> color(f, VK12.VK_FORMAT_R16_SFLOAT, GL11C.GL_ALPHA, 0, 0, 0, 16);
            case ARBTextureFloat.GL_ALPHA32F_ARB -> color(f, VK12.VK_FORMAT_R32_SFLOAT, GL11C.GL_ALPHA, 0, 0, 0, 32);
            case GL11.GL_INTENSITY, GL11.GL_INTENSITY8, GL11.GL_INTENSITY4, GL13.GL_COMPRESSED_INTENSITY -> color(f, VK12.VK_FORMAT_R8_UNORM, GL11.GL_INTENSITY, 8, 0, 0, 0);
            case GL11.GL_INTENSITY12, GL11.GL_INTENSITY16 -> color(f, VK12.VK_FORMAT_R16_UNORM, GL11.GL_INTENSITY, 16, 0, 0, 0);
            case ARBTextureFloat.GL_INTENSITY16F_ARB -> color(f, VK12.VK_FORMAT_R16_SFLOAT, GL11.GL_INTENSITY, 16, 0, 0, 0);
            case ARBTextureFloat.GL_INTENSITY32F_ARB -> color(f, VK12.VK_FORMAT_R32_SFLOAT, GL11.GL_INTENSITY, 32, 0, 0, 0);
            case 2, GL11.GL_LUMINANCE_ALPHA, GL11.GL_LUMINANCE8_ALPHA8, GL11.GL_LUMINANCE4_ALPHA4, GL11.GL_LUMINANCE6_ALPHA2, GL13.GL_COMPRESSED_LUMINANCE_ALPHA,
                    GL21.GL_SLUMINANCE_ALPHA, GL21.GL_SLUMINANCE8_ALPHA8 ->
                color(f, VK12.VK_FORMAT_R8G8_UNORM, GL11.GL_LUMINANCE_ALPHA, 8, 0, 0, 8);
            case GL11.GL_LUMINANCE12_ALPHA4, GL11.GL_LUMINANCE12_ALPHA12, GL11.GL_LUMINANCE16_ALPHA16 ->
                color(f, VK12.VK_FORMAT_R16G16_UNORM, GL11.GL_LUMINANCE_ALPHA, 16, 0, 0, 16);
            case ARBTextureFloat.GL_LUMINANCE_ALPHA16F_ARB -> color(f, VK12.VK_FORMAT_R16G16_SFLOAT, GL11.GL_LUMINANCE_ALPHA, 16, 0, 0, 16);
            case ARBTextureFloat.GL_LUMINANCE_ALPHA32F_ARB -> color(f, VK12.VK_FORMAT_R32G32_SFLOAT, GL11.GL_LUMINANCE_ALPHA, 32, 0, 0, 32);
            case GL30C.GL_R8UI -> integer(f, VK12.VK_FORMAT_R8_UINT, red, 8);
            case GL30C.GL_R8I -> integer(f, VK12.VK_FORMAT_R8_SINT, red, 8);
            case GL30C.GL_R16UI -> integer(f, VK12.VK_FORMAT_R16_UINT, red, 16);
            case GL30C.GL_R16I -> integer(f, VK12.VK_FORMAT_R16_SINT, red, 16);
            case GL30C.GL_R32UI -> integer(f, VK12.VK_FORMAT_R32_UINT, red, 32);
            case GL30C.GL_R32I -> integer(f, VK12.VK_FORMAT_R32_SINT, red, 32);
            case GL30C.GL_RG8UI -> integer(f, VK12.VK_FORMAT_R8G8_UINT, rg, 8);
            case GL30C.GL_RG8I -> integer(f, VK12.VK_FORMAT_R8G8_SINT, rg, 8);
            case GL30C.GL_RG16UI -> integer(f, VK12.VK_FORMAT_R16G16_UINT, rg, 16);
            case GL30C.GL_RG16I -> integer(f, VK12.VK_FORMAT_R16G16_SINT, rg, 16);
            case GL30C.GL_RG32UI -> integer(f, VK12.VK_FORMAT_R32G32_UINT, rg, 32);
            case GL30C.GL_RG32I -> integer(f, VK12.VK_FORMAT_R32G32_SINT, rg, 32);
            case GL30C.GL_RGBA8UI -> integer(f, VK12.VK_FORMAT_R8G8B8A8_UINT, rgba, 8);
            case GL30C.GL_RGBA8I -> integer(f, VK12.VK_FORMAT_R8G8B8A8_SINT, rgba, 8);
            case GL30C.GL_RGBA16UI -> integer(f, VK12.VK_FORMAT_R16G16B16A16_UINT, rgba, 16);
            case GL30C.GL_RGBA16I -> integer(f, VK12.VK_FORMAT_R16G16B16A16_SINT, rgba, 16);
            case GL30C.GL_RGBA32UI -> integer(f, VK12.VK_FORMAT_R32G32B32A32_UINT, rgba, 32);
            case GL30C.GL_RGBA32I -> integer(f, VK12.VK_FORMAT_R32G32B32A32_SINT, rgba, 32);
            case GL30C.GL_RGB8UI -> integer(f, VK12.VK_FORMAT_R8G8B8A8_UINT, rgb, 8);
            case GL30C.GL_RGB8I -> integer(f, VK12.VK_FORMAT_R8G8B8A8_SINT, rgb, 8);
            case GL30C.GL_RGB16UI -> integer(f, VK12.VK_FORMAT_R16G16B16A16_UINT, rgb, 16);
            case GL30C.GL_RGB16I -> integer(f, VK12.VK_FORMAT_R16G16B16A16_SINT, rgb, 16);
            case GL30C.GL_RGB32UI -> integer(f, VK12.VK_FORMAT_R32G32B32A32_UINT, rgb, 32);
            case GL30C.GL_RGB32I -> integer(f, VK12.VK_FORMAT_R32G32B32A32_SINT, rgb, 32);
            case GL14C.GL_DEPTH_COMPONENT16 -> depth(f, 16, false);
            case GL11C.GL_DEPTH_COMPONENT, GL14C.GL_DEPTH_COMPONENT24 -> depth(f, 24, false);
            case GL14C.GL_DEPTH_COMPONENT32, GL30C.GL_DEPTH_COMPONENT32F -> depth(f, 32, false);
            case GL30C.GL_DEPTH_STENCIL, GL30C.GL_DEPTH24_STENCIL8 -> depth(f, 24, true);
            case GL30C.GL_DEPTH32F_STENCIL8 -> depth(f, 32, true);
            case GL11C.GL_STENCIL_INDEX, GL30C.GL_STENCIL_INDEX1, GL30C.GL_STENCIL_INDEX4, GL30C.GL_STENCIL_INDEX8, GL30C.GL_STENCIL_INDEX16 -> depth(f, 0, true);
            case EXTTextureCompressionS3TC.GL_COMPRESSED_RGB_S3TC_DXT1_EXT -> compressed(f, VK12.VK_FORMAT_BC1_RGB_UNORM_BLOCK, rgb, 8);
            case EXTTextureCompressionS3TC.GL_COMPRESSED_RGBA_S3TC_DXT1_EXT -> compressed(f, VK12.VK_FORMAT_BC1_RGBA_UNORM_BLOCK, rgba, 8);
            case EXTTextureCompressionS3TC.GL_COMPRESSED_RGBA_S3TC_DXT3_EXT -> compressed(f, VK12.VK_FORMAT_BC2_UNORM_BLOCK, rgba, 16);
            case EXTTextureCompressionS3TC.GL_COMPRESSED_RGBA_S3TC_DXT5_EXT -> compressed(f, VK12.VK_FORMAT_BC3_UNORM_BLOCK, rgba, 16);
            case EXTTextureSRGB.GL_COMPRESSED_SRGB_S3TC_DXT1_EXT -> compressed(f, VK12.VK_FORMAT_BC1_RGB_SRGB_BLOCK, rgb, 8);
            case EXTTextureSRGB.GL_COMPRESSED_SRGB_ALPHA_S3TC_DXT1_EXT -> compressed(f, VK12.VK_FORMAT_BC1_RGBA_SRGB_BLOCK, rgba, 8);
            case EXTTextureSRGB.GL_COMPRESSED_SRGB_ALPHA_S3TC_DXT3_EXT -> compressed(f, VK12.VK_FORMAT_BC2_SRGB_BLOCK, rgba, 16);
            case EXTTextureSRGB.GL_COMPRESSED_SRGB_ALPHA_S3TC_DXT5_EXT -> compressed(f, VK12.VK_FORMAT_BC3_SRGB_BLOCK, rgba, 16);
            case GL30C.GL_COMPRESSED_RED_RGTC1 -> compressed(f, VK12.VK_FORMAT_BC4_UNORM_BLOCK, red, 8);
            case GL30C.GL_COMPRESSED_SIGNED_RED_RGTC1 -> compressed(f, VK12.VK_FORMAT_BC4_SNORM_BLOCK, red, 8);
            case GL30C.GL_COMPRESSED_RG_RGTC2 -> compressed(f, VK12.VK_FORMAT_BC5_UNORM_BLOCK, rg, 16);
            case GL30C.GL_COMPRESSED_SIGNED_RG_RGTC2 -> compressed(f, VK12.VK_FORMAT_BC5_SNORM_BLOCK, rg, 16);
            case GL42C.GL_COMPRESSED_RGBA_BPTC_UNORM -> compressed(f, VK12.VK_FORMAT_BC7_UNORM_BLOCK, rgba, 16);
            case GL42C.GL_COMPRESSED_SRGB_ALPHA_BPTC_UNORM -> compressed(f, VK12.VK_FORMAT_BC7_SRGB_BLOCK, rgba, 16);
            case GL42C.GL_COMPRESSED_RGB_BPTC_SIGNED_FLOAT -> compressed(f, VK12.VK_FORMAT_BC6H_SFLOAT_BLOCK, rgb, 16);
            case GL42C.GL_COMPRESSED_RGB_BPTC_UNSIGNED_FLOAT -> compressed(f, VK12.VK_FORMAT_BC6H_UFLOAT_BLOCK, rgb, 16);
            default -> null;
        };
    }

    /** Image format for the data the caller is going to upload: BGRA clients get a BGRA image, so uploads are plain copies. */
    static int preferred(Format format, int clientFormat) {
        if (format.vk == VK12.VK_FORMAT_R8G8B8A8_UNORM && (clientFormat == GL12C.GL_BGRA || clientFormat == GL12C.GL_BGR)) return VK12.VK_FORMAT_B8G8R8A8_UNORM;
        return format.vk;
    }

    static int viewFormat(GlTexture texture) {
        Format format = texture.format;
        if (texture.vkFormat == format.vk) return format.view;
        return format.view == format.vk ? texture.vkFormat : VK12.VK_FORMAT_B8G8R8A8_SRGB;
    }

    /** What sampling returns in RGBA before the user's swizzle. */
    static int formatSwizzle(GlTexture texture) {
        return switch (texture.format.base) {
            case GL11C.GL_RGB -> swizzle(0, 1, 2, ONE);
            case GL11.GL_LUMINANCE -> swizzle(0, 0, 0, ONE);
            case GL11C.GL_ALPHA -> swizzle(ZERO, ZERO, ZERO, 0);
            case GL11.GL_INTENSITY -> swizzle(0, 0, 0, 0);
            case GL11.GL_LUMINANCE_ALPHA -> swizzle(0, 0, 0, 1);
            case GL11C.GL_DEPTH_COMPONENT, GL30C.GL_DEPTH_STENCIL -> switch (texture.depthMode) {
                case GL11.GL_INTENSITY -> swizzle(0, 0, 0, 0);
                case GL11C.GL_ALPHA -> swizzle(ZERO, ZERO, ZERO, 0);
                case GL11C.GL_RED -> swizzle(0, ZERO, ZERO, ONE);
                default -> swizzle(0, 0, 0, ONE);
            };
            default -> IDENTITY;
        };
    }

    /** Applies {@code outer} to the result of {@code inner}. */
    static int compose(int outer, int inner) {
        int result = 0;
        for (int i = 0; i < 12; i += 3) {
            int source = outer >> i & 7;
            result |= (source < 4 ? inner >> source * 3 & 7 : source) << i;
        }
        return result;
    }

    /** Order of the RGBA values inside a texel of the image, for color images. */
    static int storageOrder(GlTexture texture) {
        return switch (texture.format.base) {
            case GL11C.GL_ALPHA -> order(3);
            case GL11.GL_LUMINANCE_ALPHA -> order(0, 3);
            case GL11C.GL_RED, GL11.GL_LUMINANCE, GL11.GL_INTENSITY -> RED;
            case GL30C.GL_RG -> RG;
            default -> texture.vkFormat == VK12.VK_FORMAT_B8G8R8A8_UNORM ? BGRA
                    : texture.vkFormat == VK12.VK_FORMAT_B10G11R11_UFLOAT_PACK32 || texture.vkFormat == VK12.VK_FORMAT_E5B9G9R9_UFLOAT_PACK32 ? RGB : RGBA;
        };
    }

    /** GL pixel type of the texels in a color image. */
    static int storageType(int vk) {
        return switch (vk) {
            case VK12.VK_FORMAT_R8_SNORM, VK12.VK_FORMAT_R8G8_SNORM, VK12.VK_FORMAT_R8G8B8A8_SNORM,
                    VK12.VK_FORMAT_R8_SINT, VK12.VK_FORMAT_R8G8_SINT, VK12.VK_FORMAT_R8G8B8A8_SINT ->
                GL11C.GL_BYTE;
            case VK12.VK_FORMAT_R16_UNORM, VK12.VK_FORMAT_R16G16_UNORM, VK12.VK_FORMAT_R16G16B16A16_UNORM,
                    VK12.VK_FORMAT_R16_UINT, VK12.VK_FORMAT_R16G16_UINT, VK12.VK_FORMAT_R16G16B16A16_UINT ->
                GL11C.GL_UNSIGNED_SHORT;
            case VK12.VK_FORMAT_R16_SNORM, VK12.VK_FORMAT_R16G16_SNORM, VK12.VK_FORMAT_R16G16B16A16_SNORM,
                    VK12.VK_FORMAT_R16_SINT, VK12.VK_FORMAT_R16G16_SINT, VK12.VK_FORMAT_R16G16B16A16_SINT ->
                GL11C.GL_SHORT;
            case VK12.VK_FORMAT_R16_SFLOAT, VK12.VK_FORMAT_R16G16_SFLOAT, VK12.VK_FORMAT_R16G16B16A16_SFLOAT -> GL30C.GL_HALF_FLOAT;
            case VK12.VK_FORMAT_R32_SFLOAT, VK12.VK_FORMAT_R32G32_SFLOAT, VK12.VK_FORMAT_R32G32B32A32_SFLOAT -> GL11C.GL_FLOAT;
            case VK12.VK_FORMAT_R32_UINT, VK12.VK_FORMAT_R32G32_UINT, VK12.VK_FORMAT_R32G32B32A32_UINT -> GL11C.GL_UNSIGNED_INT;
            case VK12.VK_FORMAT_R32_SINT, VK12.VK_FORMAT_R32G32_SINT, VK12.VK_FORMAT_R32G32B32A32_SINT -> GL11C.GL_INT;
            case VK12.VK_FORMAT_A2B10G10R10_UNORM_PACK32, VK12.VK_FORMAT_A2B10G10R10_UINT_PACK32 -> GL12C.GL_UNSIGNED_INT_2_10_10_10_REV;
            case VK12.VK_FORMAT_B10G11R11_UFLOAT_PACK32 -> GL30C.GL_UNSIGNED_INT_10F_11F_11F_REV;
            case VK12.VK_FORMAT_E5B9G9R9_UFLOAT_PACK32 -> GL30C.GL_UNSIGNED_INT_5_9_9_9_REV;
            default -> GL11C.GL_UNSIGNED_BYTE;
        };
    }

    /** Component order of a client format, 0 for unknown enums. Depth and stencil count as one red component. */
    static int clientOrder(int format) {
        return switch (format) {
            case GL11C.GL_RGBA, GL30C.GL_RGBA_INTEGER -> RGBA;
            case GL12C.GL_BGRA, GL30C.GL_BGRA_INTEGER -> BGRA;
            case GL11C.GL_RGB, GL30C.GL_RGB_INTEGER -> RGB;
            case GL12C.GL_BGR, GL30C.GL_BGR_INTEGER -> BGR;
            case GL11C.GL_RED, GL30C.GL_RED_INTEGER, GL11C.GL_DEPTH_COMPONENT, GL11C.GL_STENCIL_INDEX, GL11.GL_COLOR_INDEX -> RED;
            case GL30C.GL_RG, GL30C.GL_RG_INTEGER -> RG;
            case GL11C.GL_GREEN, GL30C.GL_GREEN_INTEGER -> order(1);
            case GL11C.GL_BLUE, GL30C.GL_BLUE_INTEGER -> order(2);
            case GL11C.GL_ALPHA, GL30.GL_ALPHA_INTEGER -> order(3);
            case GL11.GL_LUMINANCE, GL11.GL_INTENSITY -> order(4);
            case GL11.GL_LUMINANCE_ALPHA -> order(4, 3);
            case 0x8000 -> ABGR;
            case GL30C.GL_DEPTH_STENCIL -> RED;
            default -> 0;
        };
    }

    static boolean clientInteger(int format) {
        return format >= GL30C.GL_RED_INTEGER && format <= GL30C.GL_BGRA_INTEGER || format == GL30C.GL_RG_INTEGER;
    }

    /** Bytes of one component, or of the whole pixel for packed types. 0 for unknown enums. */
    static int typeSize(int type) {
        return switch (type) {
            case GL11C.GL_UNSIGNED_BYTE, GL11C.GL_BYTE, GL12C.GL_UNSIGNED_BYTE_3_3_2, GL12C.GL_UNSIGNED_BYTE_2_3_3_REV -> 1;
            case GL11C.GL_UNSIGNED_SHORT, GL11C.GL_SHORT, GL30C.GL_HALF_FLOAT, GL12C.GL_UNSIGNED_SHORT_5_6_5, GL12C.GL_UNSIGNED_SHORT_5_6_5_REV,
                    GL12C.GL_UNSIGNED_SHORT_4_4_4_4, GL12C.GL_UNSIGNED_SHORT_4_4_4_4_REV, GL12C.GL_UNSIGNED_SHORT_5_5_5_1, GL12C.GL_UNSIGNED_SHORT_1_5_5_5_REV ->
                2;
            case GL11C.GL_UNSIGNED_INT, GL11C.GL_INT, GL11C.GL_FLOAT, GL12C.GL_UNSIGNED_INT_8_8_8_8, GL12C.GL_UNSIGNED_INT_8_8_8_8_REV,
                    GL12C.GL_UNSIGNED_INT_10_10_10_2, GL12C.GL_UNSIGNED_INT_2_10_10_10_REV, GL30C.GL_UNSIGNED_INT_24_8,
                    GL30C.GL_UNSIGNED_INT_10F_11F_11F_REV, GL30C.GL_UNSIGNED_INT_5_9_9_9_REV ->
                4;
            case GL30C.GL_FLOAT_32_UNSIGNED_INT_24_8_REV -> 8;
            default -> 0;
        };
    }

    static boolean packed(int type) {
        return switch (type) {
            case GL11C.GL_UNSIGNED_BYTE, GL11C.GL_BYTE, GL11C.GL_UNSIGNED_SHORT, GL11C.GL_SHORT, GL30C.GL_HALF_FLOAT,
                    GL11C.GL_UNSIGNED_INT, GL11C.GL_INT, GL11C.GL_FLOAT ->
                false;
            default -> true;
        };
    }

    static int pixelSize(int order, int type) {
        return packed(type) ? typeSize(type) : typeSize(type) * count(order);
    }

    /** Bytes per texel of a color image. */
    static int texelSize(GlTexture texture) {
        return pixelSize(storageOrder(texture), storageType(texture.vkFormat));
    }

    static long compressedSize(Format format, int width, int height, int depth) {
        return (long) ((width + 3) / 4) * ((height + 3) / 4) * depth * format.block;
    }
}
