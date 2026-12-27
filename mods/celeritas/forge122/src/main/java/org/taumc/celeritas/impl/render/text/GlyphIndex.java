package org.taumc.celeritas.impl.render.text;

import java.util.Arrays;

/** Remembers where each character is in the string {@code FontRenderer} searches for every character it draws or measures. */
public final class GlyphIndex {
    private static final int GLYPHS = 256;

    private static volatile GlyphIndex instance;

    private final String glyphs;
    private final short[] index = new short[Character.MAX_VALUE + 1];

    private GlyphIndex(String glyphs) {
        this.glyphs = glyphs;
        Arrays.fill(this.index, (short) -1);
        for (int i = glyphs.length() - 1; i >= 0; i--) {
            this.index[glyphs.charAt(i)] = (short) i;
        }
    }

    public static boolean isGlyphs(String text) {
        GlyphIndex current = instance;
        if (current != null) {
            return text == current.glyphs;
        }
        if (text.length() != GLYPHS) {
            return false;
        }
        instance = new GlyphIndex(text);
        return true;
    }

    public static int of(int character) {
        return instance.index[character];
    }
}
