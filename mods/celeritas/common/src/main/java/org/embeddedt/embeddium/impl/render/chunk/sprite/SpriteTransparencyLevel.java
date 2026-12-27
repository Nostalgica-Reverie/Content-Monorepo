package org.embeddedt.embeddium.impl.render.chunk.sprite;

import java.nio.IntBuffer;

public enum SpriteTransparencyLevel {
    OPAQUE,
    TRANSPARENT,
    TRANSLUCENT;

    /**
     * {@return whichever level has a higher ordinal, i.e. requires a better render pass}
     */
    public SpriteTransparencyLevel chooseNextLevel(SpriteTransparencyLevel level) {
        return level.ordinal() >= this.ordinal() ? level : this;
    }

    public static SpriteTransparencyLevel of(boolean hasTransparent, boolean hasTranslucent) {
        return hasTranslucent ? TRANSLUCENT : hasTransparent ? TRANSPARENT : OPAQUE;
    }

    /**
     * @param pixels packed colors with alpha in the top byte
     */
    public static SpriteTransparencyLevel of(IntBuffer pixels, int pixelCount) {
        boolean hasTransparent = false, hasTranslucent = false;

        for (int i = 0; i < pixelCount; i++) {
            int alpha = pixels.get(i) >>> 24;

            if (alpha == 0) {
                hasTransparent = true;
            } else if (alpha < 255) {
                hasTranslucent = true;
            }
        }

        return of(hasTransparent, hasTranslucent);
    }

    public interface Holder {
        SpriteTransparencyLevel embeddium$getTransparencyLevel();

        static SpriteTransparencyLevel getTransparencyLevel(Object o) {
            return ((Holder)o).embeddium$getTransparencyLevel();
        }
    }
}
