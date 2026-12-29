package net.nostalgica.reveritas.text;

import static org.taumc.celeritas.lwjgl.LWJGLServiceProvider.LWJGL;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodType;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import org.taumc.celeritas.core.VulkanLaunch;
import org.taumc.celeritas.impl.render.model.ModelQuads;

public final class SavedLines {
    private static final int MAX_LINES = 2048;
    private static final int LETTER_SIZE = 4 * 36;
    private static final int MAX_LETTERS = 512;
    private static final char SECTION = '\u00a7';
    private static final String[] KNOWN = {"net.nostalgica.reveritas.mixin.Letters_FontRenderer", "wily.legacy.mixin.client.FontRendererMixin"};

    private static final MethodHandle DRAW = find();
    private static final long SCRATCH = DRAW == null ? 0 : LWJGL.nmemAlignedAlloc(32, MAX_LETTERS * LETTER_SIZE);

    private static boolean checked, usable;
    @Nullable
    private static Line recording;
    private static int letters;
    private static boolean failed;
    private static float red, green, blue, alpha;

    private final Map<Line, Line> lines = new HashMap<>();
    private Line probe = new Line();

    private static MethodHandle find() {
        if ("false".equals(System.getProperty("reveritas.savedText")) || !VulkanLetters.isActive()) return null;
        return VulkanLaunch.find("drawLine", MethodType.methodType(void.class, long.class, int.class));
    }

    @Nullable
    public static SavedLines create(FontRenderer font) {
        return DRAW == null || font.getClass() != FontRenderer.class ? null : new SavedLines();
    }

    @Nullable
    public Line find(String text, boolean shadow, boolean unicode, float x, float y, float r, float g, float b, float a) {
        if (!checked) {
            checked = true;
            usable = ModelQuads.isVanilla(FontRenderer.class, KNOWN);
        }
        if (!usable || text.isEmpty()) return null;
        probe.set(text, shadow, unicode, x, y, r, g, b, a);
        Line line = lines.get(probe);
        if (line == null) {
            if (lines.size() >= MAX_LINES) dropUnused();
            lines.put(probe, probe);
            probe = new Line();
            return null;
        }
        line.used = true;
        if (line.isSaved) return line;
        if (line.isUnsavable) return null;
        if (hasMovingParts(text)) {
            line.isUnsavable = true;
            return null;
        }
        recording = line;
        letters = 0;
        failed = false;
        color(r, g, b, a);
        return null;
    }

    private static boolean hasMovingParts(String text) {
        for (int i = text.indexOf(SECTION); i >= 0 && i + 1 < text.length(); i = text.indexOf(SECTION, i + 2)) {
            char style = Character.toLowerCase(text.charAt(i + 1));
            if (style == 'k' || style == 'm' || style == 'n') return true;
        }
        return false;
    }

    private void dropUnused() {
        for (Iterator<Line> all = lines.values().iterator(); all.hasNext(); ) {
            Line line = all.next();
            if (!line.used) {
                line.free();
                all.remove();
            }
            line.used = false;
        }
        if (lines.size() > MAX_LINES / 2) clear();
    }

    public void clear() {
        for (Line line : lines.values()) line.free();
        lines.clear();
    }

    public static void color(float r, float g, float b, float a) {
        red = r;
        green = g;
        blue = b;
        alpha = a;
    }

    public static void texture(ResourceLocation texture) {
        if (recording == null) return;
        if (recording.texture == null) recording.texture = texture;
        else if (!recording.texture.equals(texture)) failed = true;
    }

    static void letter(long corners) {
        if (recording == null) return;
        if (letters == MAX_LETTERS) {
            failed = true;
            return;
        }
        long to = SCRATCH + (long) letters++ * LETTER_SIZE;
        for (int i = 0; i < 4; i++, to += 36, corners += 20) {
            for (int c = 0; c < 12; c += 4) LWJGL.memPutFloat(to + c, LWJGL.memGetFloat(corners + c));
            LWJGL.memPutFloat(to + 12, red);
            LWJGL.memPutFloat(to + 16, green);
            LWJGL.memPutFloat(to + 20, blue);
            LWJGL.memPutFloat(to + 24, alpha);
            LWJGL.memPutFloat(to + 28, LWJGL.memGetFloat(corners + 12));
            LWJGL.memPutFloat(to + 32, LWJGL.memGetFloat(corners + 16));
        }
    }

    public static void finish(float endX, boolean bold, boolean italic) {
        Line line = recording;
        if (line == null) return;
        recording = null;
        if (failed) {
            line.isUnsavable = true;
            return;
        }
        line.save(endX, bold, italic);
    }

    public static final class Line {
        private String text = "";
        private boolean shadow, unicode;
        private float x, y, r, g, b, a;
        private int hash;

        private boolean used = true, isSaved, isUnsavable;
        private long vertices;
        private int count;
        @Nullable
        public ResourceLocation texture;
        public float endX, endRed, endGreen, endBlue, endAlpha;
        public boolean endBold, endItalic;

        private void set(String text, boolean shadow, boolean unicode, float x, float y, float r, float g, float b, float a) {
            this.text = text;
            this.shadow = shadow;
            this.unicode = unicode;
            this.x = x;
            this.y = y;
            this.r = r;
            this.g = g;
            this.b = b;
            this.a = a;
            int hash = text.hashCode() * 31 + Float.floatToIntBits(x);
            hash = hash * 31 + Float.floatToIntBits(y);
            hash = hash * 31 + Float.floatToIntBits(r);
            hash = hash * 31 + Float.floatToIntBits(g);
            hash = hash * 31 + Float.floatToIntBits(b);
            hash = hash * 31 + Float.floatToIntBits(a);
            this.hash = hash * 4 + (shadow ? 2 : 0) + (unicode ? 1 : 0);
        }

        private void save(float endX, boolean bold, boolean italic) {
            this.endX = endX;
            endBold = bold;
            endItalic = italic;
            endRed = red;
            endGreen = green;
            endBlue = blue;
            endAlpha = alpha;
            count = letters;
            if (count > 0) {
                long size = (long) count * LETTER_SIZE;
                vertices = LWJGL.nmemAlignedAlloc(32, size);
                LWJGL.memCopy(SCRATCH, vertices, size);
            }
            isSaved = true;
        }

        private void free() {
            if (vertices != 0) LWJGL.nmemAlignedFree(vertices);
            vertices = 0;
        }

        public void draw() {
            if (count == 0) return;
            try {
                DRAW.invokeExact(vertices, count);
            } catch (Throwable e) {
                throw new IllegalStateException(e);
            }
        }

        @Override
        public int hashCode() {
            return hash;
        }

        @Override
        public boolean equals(Object other) {
            if (!(other instanceof Line)) return false;
            Line line = (Line) other;
            return hash == line.hash && shadow == line.shadow && unicode == line.unicode && x == line.x && y == line.y
                && r == line.r && g == line.g && b == line.b && a == line.a && text.equals(line.text);
        }
    }
}
