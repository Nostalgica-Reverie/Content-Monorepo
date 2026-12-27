package net.nostalgica.benchmark;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.ScreenShotHelper;

import static net.nostalgica.benchmark.Benchmark.log;

final class TextBenchmarks extends GuiScreen {
    private static final int STRINGS = 20_000;
    private static final String SENTENCE = "The quick brown fox jumps over the lazy dog";
    private static final String[] SAMPLES = {
        SENTENCE,
        "\u00a7lBold \u00a7oitalic\u00a7r \u00a7nunder\u00a7r \u00a7mstrike\u00a7r \u00a7l\u00a7o\u00a7n\u00a7mall of them\u00a7r plain",
        "\u00a7a\u00a7nUnderlined \u00a7cred\u00a7r and \u00a7e\u00a7mstruck \u00a7b\u00a7loverlapping",
        "\u00a7z\u00a7 1234567890 !\"#$%&'()*+,-./:;<=>?@[]^_`{|}~ \u00a7",
        "\u00c0\u00e9\u00f1\u00fc\u00df \u2591\u2592\u2593\u2588 \u03b1\u03b2\u0393\u03c0 \u221a\u00b2\u25a0",
        "\u041f\u0440\u0438\u0432\u0435\u0442 \u4f60\u597d \u3053\u3093 mixed \u00a7lbold \u4e16\u754c\u00a7r \u00a7n\u041c\u0438\u0440",
    };

    private boolean captured;

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        Gui.drawRect(0, 0, width, height, 0xFF203040);
        FontRenderer font = Minecraft.getMinecraft().fontRenderer;
        GlStateManager.enableBlend();
        int y = 4;
        for (String sample : SAMPLES) {
            font.drawString(sample, 4, y, 0xFFFFFF, true);
            font.drawString(sample, 324.3F, y + 0.4F, 0x80FFAA00, false);
            y += 11;
        }
        StringBuilder colors = new StringBuilder();
        for (char code : "0123456789abcdef".toCharArray()) colors.append('\u00a7').append(code).append(code).append("Aa");
        font.drawString(colors.toString(), 4, y, 0xFFFFFF, true);
        font.drawSplitString(SENTENCE + " " + SENTENCE, 324, y, 150, 0xE0E0E0);
        y += 24;
        boolean unicode = font.getUnicodeFlag();
        font.setUnicodeFlag(true);
        for (String sample : SAMPLES) {
            font.drawString(sample, 4, y, 0xFFFFFF, true);
            y += 11;
        }
        font.setUnicodeFlag(unicode);
        for (float scale = 0.5F; scale < 4; scale *= 1.7F) {
            GlStateManager.pushMatrix();
            GlStateManager.translate(4, y, 0);
            GlStateManager.rotate(scale * 3, 0, 0, 1);
            GlStateManager.scale(scale, scale, 1);
            font.drawString(SAMPLES[1], 0, 0, 0x55FFFF, true);
            GlStateManager.popMatrix();
            y += 12 * scale;
        }
        Gui.drawRect(600, 340, 630, 350, 0xFFFFFFFF);
        if (!captured) {
            captured = true;
            Minecraft mc = Minecraft.getMinecraft();
            ScreenShotHelper.saveScreenshot(mc.gameDir, "benchmark-text-" + System.getProperty("keytrace.playtest") + ".png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
            for (int round = 0; round < 3; round++) {
                time("a sentence with shadow", SENTENCE);
                time("a short word with shadow", "Stone");
                time("mixed styles with shadow", SAMPLES[1]);
            }
        }
    }

    private void time(String name, String text) {
        FontRenderer font = Minecraft.getMinecraft().fontRenderer;
        long start = System.nanoTime();
        for (int i = 0; i < STRINGS; i++) font.drawString(text, 4, 330, 0xFFFFFF, true);
        long drawn = System.nanoTime() - start;
        start = System.nanoTime();
        int total = 0;
        for (int i = 0; i < STRINGS; i++) total += font.getStringWidth(text);
        log("draw " + name + " " + drawn / STRINGS + "ns, measure " + (System.nanoTime() - start) / STRINGS + "ns, width " + total / STRINGS);
    }
}
