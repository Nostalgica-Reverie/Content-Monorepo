package net.nostalgica.reveritas.spark;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ResourceLocation;

public final class RecordedTags {
    private static final int MAX_TAGS = 2048;
    private static final Kind KIND = new Kind("name tags");
    private static final ResourceLocation LETTERS = new ResourceLocation("textures/font/ascii.png");
    private static final Runnable BORDER = RecordedTags::drawBorder;

    private static final Map<Tag, Tag> TAGS = new HashMap<>();
    private static Tag probe = new Tag();

    private static FontRenderer font;
    private static String text;
    private static float x, y, z;
    private static int shift;

    private RecordedTags() {
    }

    public static boolean canRecord(Entity entity, FontRenderer font) {
        return Recorder.isEnabled() && !Recorder.isRunning() && !(entity instanceof EntityPlayer) && font == Minecraft.getMinecraft().fontRenderer;
    }

    public static void draw(FontRenderer font, String text, float x, float y, float z, int shift, float yaw, float pitch, boolean frontal, boolean sneaking, Runnable original) {
        Tag tag = find(text, shift, (sneaking ? 1 : 0) | (frontal ? 2 : 0) | (NameTagBorder.isThick(x, y, z) ? 4 : 0));
        Minecraft.getMinecraft().getTextureManager().bindTexture(LETTERS);
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        GlStateManager.color(1, 1, 1, 1);
        long key = Recorder.key();
        int tick = tag.recording.tick();
        boolean replays = tag.recording.canReplay(key, tick);
        if (!replays && !tag.recording.canRecord(key, tick)) {
            original.run();
            return;
        }
        RecordedTags.font = font;
        RecordedTags.text = text;
        RecordedTags.x = x;
        RecordedTags.y = y;
        RecordedTags.z = z;
        RecordedTags.shift = shift;
        if (!replays) {
            tag.recording.start(key);
            try {
                original.run();
            } finally {
                tag.recording.stop(tick);
            }
            return;
        }
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, z);
        GlStateManager.rotate(-yaw, 0, 1, 0);
        GlStateManager.rotate((frontal ? -1 : 1) * pitch, 1, 0, 0);
        tag.recording.replay();
        GlStateManager.popMatrix();
    }

    public static void startBorder() {
        Recorder.startLive(BORDER);
    }

    public static void finishBorder() {
        Recorder.pause(false);
    }

    private static void drawBorder() {
        NameTagBorder.draw(font, text, x, y, z, shift);
    }

    private static Tag find(String text, int shift, int flags) {
        probe.set(text, shift, flags);
        Tag tag = TAGS.get(probe);
        if (tag == null) {
            if (TAGS.size() >= MAX_TAGS) dropUnused();
            tag = probe;
            TAGS.put(tag, tag);
            probe = new Tag();
        }
        tag.used = true;
        return tag;
    }

    private static void dropUnused() {
        boolean all = true;
        for (Tag tag : TAGS.values()) all &= tag.used;
        for (Iterator<Tag> tags = TAGS.values().iterator(); tags.hasNext(); ) {
            Tag tag = tags.next();
            if (all || !tag.used) {
                tag.recording.free();
                tags.remove();
            }
            tag.used = false;
        }
    }

    private static final class Tag {
        private final Recorder.Recording recording = new Recorder.Recording(KIND);
        private String text = "";
        private int shift, flags;
        private boolean used;

        private void set(String text, int shift, int flags) {
            this.text = text;
            this.shift = shift;
            this.flags = flags;
        }

        @Override
        public int hashCode() {
            return (text.hashCode() * 31 + shift) * 31 + flags;
        }

        @Override
        public boolean equals(Object other) {
            if (!(other instanceof Tag)) return false;
            Tag tag = (Tag) other;
            return shift == tag.shift && flags == tag.flags && text.equals(tag.text);
        }
    }
}
