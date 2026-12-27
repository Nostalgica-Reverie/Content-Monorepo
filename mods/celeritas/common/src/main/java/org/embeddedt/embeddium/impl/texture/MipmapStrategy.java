package org.embeddedt.embeddium.impl.texture;

import org.embeddedt.embeddium.api.util.ColorARGB;
import org.embeddedt.embeddium.impl.render.chunk.sprite.SpriteTransparencyLevel;
import org.embeddedt.embeddium.impl.util.color.ColorSRGB;
import org.jetbrains.annotations.Nullable;

import java.nio.IntBuffer;

/**
 * How a block sprite's holes are filled and its mip levels are built, after 26.1's mipmap strategies.
 *
 * <p>Holes are fully transparent pixels. They have no color of their own, but mipmap filtering still samples them, so
 * whatever color an image editor saved there (usually black) would leak into the visible texels.</p>
 *
 * <p>Pixels are packed ints with alpha in the top byte. The other three channels are treated alike, so both ARGB and
 * ABGR layouts work.</p>
 */
public enum MipmapStrategy {
    /**
     * Holes take the alpha-weighted average color of the visible pixels. Mip levels come from the loader's own
     * generator, with its blend function replaced by {@link #blend}.
     */
    DEFAULT {
        @Override
        protected int fillColor(IntBuffer pixels, int width, int height) {
            float x = 0.0f, y = 0.0f, z = 0.0f;
            float totalWeight = 0.0f;

            for (int i = 0; i < width * height; i++) {
                int color = pixels.get(i);
                float weight = alpha(color);

                if (weight > 0.0f) {
                    x += ColorSRGB.srgbToLinear(color >> 16 & 0xFF) * weight;
                    y += ColorSRGB.srgbToLinear(color >> 8 & 0xFF) * weight;
                    z += ColorSRGB.srgbToLinear(color & 0xFF) * weight;
                    totalWeight += weight;
                }
            }

            return ColorSRGB.linearToSrgb(x / totalWeight) << 16 | ColorSRGB.linearToSrgb(y / totalWeight) << 8
                    | ColorSRGB.linearToSrgb(z / totalWeight);
        }
    },
    /**
     * 26.1's {@code dark_cutout}: holes take three quarters of the darkest visible color and count as black when
     * averaging, so foliage darkens with distance, and alpha is rescaled towards the coverage level 0 has at the cutout
     * alpha test.
     */
    FOLIAGE {
        @Override
        protected int fillColor(IntBuffer pixels, int width, int height) {
            int darkest = 0;
            int minBrightness = Integer.MAX_VALUE;

            // Column-major, so ties between equally dark texels pick the same one as vanilla.
            for (int x = 0; x < width; x++) {
                for (int y = 0; y < height; y++) {
                    int color = pixels.get(y * width + x);

                    if (alpha(color) != 0) {
                        int brightness = (color >> 16 & 0xFF) + (color >> 8 & 0xFF) + (color & 0xFF);

                        if (brightness < minBrightness) {
                            minBrightness = brightness;
                            darkest = color;
                        }
                    }
                }
            }

            return (3 * (darkest >> 16 & 0xFF) / 4) << 16 | (3 * (darkest >> 8 & 0xFF) / 4) << 8 | (3 * (darkest & 0xFF) / 4);
        }

        @Override
        public int @Nullable [][] generate(int[] base, int width, int height, int levels) {
            if (levels <= 0 || (width >> levels) == 0 || (height >> levels) == 0) {
                return null;
            }

            float targetCoverage = coverage(base, width, height, 1.0f);

            int[][] result = new int[levels + 1][];
            result[0] = base;

            for (int level = 1; level <= levels; level++) {
                int[] prev = level == 1 ? base : result[level - 1];
                int prevWidth = width >> (level - 1);
                int levelWidth = width >> level;
                int levelHeight = height >> level;
                int[] pixels = new int[levelWidth * levelHeight];

                for (int y = 0; y < levelHeight; y++) {
                    for (int x = 0; x < levelWidth; x++) {
                        int i = (y * 2) * prevWidth + (x * 2);
                        pixels[y * levelWidth + x] = darkenedAverage(prev[i], prev[i + 1], prev[i + prevWidth], prev[i + prevWidth + 1]);
                    }
                }

                scaleAlphaToCoverage(pixels, levelWidth, levelHeight, targetCoverage);
                result[level] = pixels;
            }

            return result;
        }
    };

    /**
     * Must match the alpha cutoff of the cutout terrain materials.
     */
    private static final float ALPHA_CUTOFF = 0.5f;

    private static final int SCALE_SEARCH_STEPS = 5;
    private static final float MAX_ALPHA_SCALE = 4.0f;
    private static final float ALPHA_BIAS = 0.025f;

    /**
     * @param path the block sprite's path, with or without the folders before its file name
     */
    public static MipmapStrategy choose(String path, SpriteTransparencyLevel transparency) {
        // Partially transparent textures are blended rather than alpha tested, so their alpha must not be rescaled.
        boolean foliage = transparency == SpriteTransparencyLevel.TRANSPARENT
                && path.substring(path.lastIndexOf('/') + 1).contains("leaves");

        return foliage ? FOLIAGE : DEFAULT;
    }

    /**
     * {@return the color for holes, with alpha 0} Only called on images with at least one visible pixel.
     */
    protected abstract int fillColor(IntBuffer pixels, int width, int height);

    /**
     * Replaces the color of every fully transparent pixel. Images with no holes or no visible pixels are left alone.
     */
    public void fillHoles(IntBuffer pixels, int width, int height) {
        boolean hasHole = false, hasVisible = false;

        for (int i = 0; i < width * height; i++) {
            if (alpha(pixels.get(i)) == 0) {
                hasHole = true;
            } else {
                hasVisible = true;
            }
        }

        if (!hasHole || !hasVisible) {
            return;
        }

        int fill = this.fillColor(pixels, width, height);

        for (int i = 0; i < width * height; i++) {
            if (alpha(pixels.get(i)) == 0) {
                pixels.put(i, fill);
            }
        }
    }

    /**
     * Builds the mip levels of {@code base}, whose holes should already be filled by {@link #fillHoles}.
     *
     * @return the levels, with {@code base} at index 0, or null if the loader's own generator should be used
     */
    public int @Nullable [][] generate(int[] base, int width, int height, int levels) {
        return null;
    }

    /**
     * Downsamples a 2x2 block for {@link #DEFAULT}, in place of the loader's blend function.
     *
     * <p>Color combines ideas from vanilla Minecraft, blending in linear color space, with ideas from OptiFine, weighting
     * by alpha. Unlike OptiFine it doesn't lose brightness, and unlike vanilla's plain average it doesn't give cutout
     * textures dark, opaque fringes.</p>
     *
     * <p>Alpha is averaged in linear space and converted back to sRGB, as vanilla's generators before 26.1 do. That
     * raises texels next to holes enough for thin features, like iron bars, to survive the 0.5 alpha test at a
     * distance.</p>
     *
     * <p>Color blending is ported from Iris's <a href="https://github.com/IrisShaders/Iris/blob/41095ac23ea0add664afd1b85c414d1f1ed94066/src/main/java/net/coderbot/iris/mixin/bettermipmaps/MixinMipmapGenerator.java">MixinMipmapGenerator</a>.</p>
     */
    public static int blend(int c00, int c10, int c01, int c11) {
        // Horizontally, then vertically, which suits grass side overlays best.
        int color = weightedAverageColor(weightedAverageColor(c00, c10), weightedAverageColor(c01, c11));
        float alpha = (ColorSRGB.srgbToLinear(alpha(c00)) + ColorSRGB.srgbToLinear(alpha(c10))
                + ColorSRGB.srgbToLinear(alpha(c01)) + ColorSRGB.srgbToLinear(alpha(c11))) / 4.0f;

        return ColorSRGB.linearToSrgb(alpha) << 24 | (color & 0x00FFFFFF);
    }

    private static int weightedAverageColor(int one, int two) {
        int alphaOne = ColorARGB.unpackAlpha(one);
        int alphaTwo = ColorARGB.unpackAlpha(two);

        if (alphaOne == alphaTwo) {
            return averageRgb(one, two, alphaOne);
        }

        // If one of our pixels is fully transparent, it has no color, so take the other pixel's color as-is.
        if (alphaOne == 0) {
            return (two & 0x00FFFFFF) | ((alphaTwo >> 1) << 24);
        }

        if (alphaTwo == 0) {
            return (one & 0x00FFFFFF) | ((alphaOne >> 1) << 24);
        }

        float scale = 1.0f / (alphaOne + alphaTwo);
        float relativeWeightOne = alphaOne * scale;
        float relativeWeightTwo = alphaTwo * scale;

        float linearR = ColorSRGB.srgbToLinear(ColorARGB.unpackRed(one)) * relativeWeightOne
                + ColorSRGB.srgbToLinear(ColorARGB.unpackRed(two)) * relativeWeightTwo;
        float linearG = ColorSRGB.srgbToLinear(ColorARGB.unpackGreen(one)) * relativeWeightOne
                + ColorSRGB.srgbToLinear(ColorARGB.unpackGreen(two)) * relativeWeightTwo;
        float linearB = ColorSRGB.srgbToLinear(ColorARGB.unpackBlue(one)) * relativeWeightOne
                + ColorSRGB.srgbToLinear(ColorARGB.unpackBlue(two)) * relativeWeightTwo;

        return ColorSRGB.linearToSrgb(linearR, linearG, linearB, (alphaOne + alphaTwo) >> 1);
    }

    private static int averageRgb(int a, int b, int alpha) {
        float ar = ColorSRGB.srgbToLinear(ColorARGB.unpackRed(a));
        float ag = ColorSRGB.srgbToLinear(ColorARGB.unpackGreen(a));
        float ab = ColorSRGB.srgbToLinear(ColorARGB.unpackBlue(a));

        float br = ColorSRGB.srgbToLinear(ColorARGB.unpackRed(b));
        float bg = ColorSRGB.srgbToLinear(ColorARGB.unpackGreen(b));
        float bb = ColorSRGB.srgbToLinear(ColorARGB.unpackBlue(b));

        return ColorSRGB.linearToSrgb((ar + br) * 0.5f, (ag + bg) * 0.5f, (ab + bb) * 0.5f, alpha);
    }

    // Averages every channel, alpha included, in linear space, with holes counting as zero.
    private static int darkenedAverage(int c00, int c10, int c01, int c11) {
        float a = 0.0f, x = 0.0f, y = 0.0f, z = 0.0f;

        for (int color : new int[] { c00, c10, c01, c11 }) {
            if (alpha(color) != 0) {
                a += ColorSRGB.srgbToLinear(alpha(color));
                x += ColorSRGB.srgbToLinear(color >> 16 & 0xFF);
                y += ColorSRGB.srgbToLinear(color >> 8 & 0xFF);
                z += ColorSRGB.srgbToLinear(color & 0xFF);
            }
        }

        return ColorSRGB.linearToSrgb(a / 4.0f) << 24 | ColorSRGB.linearToSrgb(x / 4.0f) << 16
                | ColorSRGB.linearToSrgb(y / 4.0f) << 8 | ColorSRGB.linearToSrgb(z / 4.0f);
    }

    /**
     * {@return the fraction of the image that passes the alpha test when sampled bilinearly, with alpha multiplied by
     * {@code alphaScale}, or NaN for an image less than 2 texels wide or tall}
     */
    private static float coverage(int[] pixels, int width, int height, float alphaScale) {
        float coverage = 0.0f;

        for (int y = 0; y < height - 1; y++) {
            for (int x = 0; x < width - 1; x++) {
                int i = y * width + x;
                float a00 = clampAlpha(pixels[i], alphaScale);
                float a10 = clampAlpha(pixels[i + 1], alphaScale);
                float a01 = clampAlpha(pixels[i + width], alphaScale);
                float a11 = clampAlpha(pixels[i + width + 1], alphaScale);
                float texelCoverage = 0.0f;

                for (int sy = 0; sy < 4; sy++) {
                    float fy = (sy + 0.5f) / 4.0f;

                    for (int sx = 0; sx < 4; sx++) {
                        float fx = (sx + 0.5f) / 4.0f;
                        float alpha = a00 * (1.0f - fx) * (1.0f - fy) + a10 * fx * (1.0f - fy)
                                + a01 * (1.0f - fx) * fy + a11 * fx * fy;

                        if (alpha > ALPHA_CUTOFF) {
                            texelCoverage++;
                        }
                    }
                }

                coverage += texelCoverage / 16.0f;
            }
        }

        return coverage / ((width - 1) * (height - 1));
    }

    private static void scaleAlphaToCoverage(int[] pixels, int width, int height, float targetCoverage) {
        float low = 0.0f, high = MAX_ALPHA_SCALE;
        float scale = 1.0f;
        float bestScale = 1.0f, bestError = Float.MAX_VALUE;

        // A NaN coverage, from a level too small to measure, leaves the scale at 1.
        for (int step = 0; step < SCALE_SEARCH_STEPS; step++) {
            float coverage = coverage(pixels, width, height, scale);
            float error = Math.abs(coverage - targetCoverage);

            if (error < bestError) {
                bestError = error;
                bestScale = scale;
            }

            if (coverage < targetCoverage) {
                low = scale;
            } else if (coverage > targetCoverage) {
                high = scale;
            } else {
                break;
            }

            scale = (low + high) * 0.5f;
        }

        for (int i = 0; i < pixels.length; i++) {
            float alpha = Math.min(Math.max(alpha(pixels[i]) / 255.0f * bestScale + ALPHA_BIAS, 0.0f), 1.0f);
            pixels[i] = (int) Math.floor(alpha * 255.0f) << 24 | (pixels[i] & 0x00FFFFFF);
        }
    }

    private static float clampAlpha(int color, float scale) {
        return Math.min(Math.max(alpha(color) / 255.0f * scale, 0.0f), 1.0f);
    }

    private static int alpha(int color) {
        return color >>> 24;
    }
}
