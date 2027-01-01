package net.nostalgica.reveritas.tweaks;

import java.nio.IntBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.texture.TextureUtil;
import net.minecraft.client.shader.Framebuffer;
import org.lwjgl.opengl.GL11;

public final class FrameSwap {
    private static int spare = -1, width, height, filter;

    private FrameSwap() {
    }

    public static boolean swap(int wantedWidth, int wantedHeight) {
        Framebuffer frame = Minecraft.getMinecraft().getFramebuffer();
        if (!OpenGlHelper.isFramebufferEnabled() || frame == null || frame.framebufferObject <= 0) return false;
        if (frame.framebufferTextureWidth != wantedWidth || frame.framebufferTextureHeight != wantedHeight) return false;
        if (spare == -1 || width != wantedWidth || height != wantedHeight || filter != frame.framebufferFilter) prepare(frame);
        int finished = frame.framebufferTexture;
        frame.bindFramebuffer(false);
        OpenGlHelper.glFramebufferTexture2D(OpenGlHelper.GL_FRAMEBUFFER, OpenGlHelper.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, spare, 0);
        frame.framebufferTexture = spare;
        spare = finished;
        GlStateManager.bindTexture(finished);
        return true;
    }

    private static void prepare(Framebuffer frame) {
        if (spare == -1) spare = TextureUtil.glGenTextures();
        width = frame.framebufferTextureWidth;
        height = frame.framebufferTextureHeight;
        filter = frame.framebufferFilter;
        GlStateManager.bindTexture(spare);
        GlStateManager.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, filter);
        GlStateManager.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, filter);
        GlStateManager.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_CLAMP);
        GlStateManager.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL11.GL_CLAMP);
        GlStateManager.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, width, height, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (IntBuffer) null);
    }
}
