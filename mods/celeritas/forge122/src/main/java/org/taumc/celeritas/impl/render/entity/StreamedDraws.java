package org.taumc.celeritas.impl.render.entity;

import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.WorldVertexBufferUploader;
import net.minecraft.client.renderer.vertex.VertexFormat;
import net.minecraft.client.renderer.vertex.VertexFormatElement;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;

public final class StreamedDraws {
    private final WorldVertexBufferUploader fallback = new WorldVertexBufferUploader();
    private int buffer;

    public void draw(BufferBuilder vertices) {
        VertexFormat format = vertices.getVertexFormat();
        if (!OpenGlHelper.vboSupported || !isSimple(format)) {
            this.fallback.draw(vertices);
            return;
        }
        if (this.buffer == 0) this.buffer = OpenGlHelper.glGenBuffers();
        OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, this.buffer);
        OpenGlHelper.glBufferData(OpenGlHelper.GL_ARRAY_BUFFER, vertices.getByteBuffer(), GL15.GL_STREAM_DRAW);
        int stride = format.getSize();
        for (int i = 0; i < format.getElementCount(); i++) {
            VertexFormatElement element = format.getElement(i);
            int type = element.getType().getGlConstant();
            int offset = format.getOffset(i);
            switch (element.getUsage()) {
                case POSITION:
                    GlStateManager.glVertexPointer(element.getElementCount(), type, stride, offset);
                    GlStateManager.glEnableClientState(GL11.GL_VERTEX_ARRAY);
                    break;
                case UV:
                    GlStateManager.glTexCoordPointer(element.getElementCount(), type, stride, offset);
                    GlStateManager.glEnableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
                    break;
                default:
                    GlStateManager.glColorPointer(element.getElementCount(), type, stride, offset);
                    GlStateManager.glEnableClientState(GL11.GL_COLOR_ARRAY);
            }
        }
        GlStateManager.glDrawArrays(vertices.getDrawMode(), 0, vertices.getVertexCount());
        for (VertexFormatElement element : format.getElements()) {
            switch (element.getUsage()) {
                case POSITION:
                    GlStateManager.glDisableClientState(GL11.GL_VERTEX_ARRAY);
                    break;
                case UV:
                    GlStateManager.glDisableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
                    break;
                default:
                    GlStateManager.glDisableClientState(GL11.GL_COLOR_ARRAY);
                    GlStateManager.resetColor();
            }
        }
        OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, 0);
        vertices.reset();
    }

    private static boolean isSimple(VertexFormat format) {
        for (VertexFormatElement element : format.getElements()) {
            switch (element.getUsage()) {
                case POSITION:
                case COLOR:
                    break;
                case UV:
                    if (element.getIndex() == 0) break;
                    return false;
                default:
                    return false;
            }
        }
        return true;
    }
}
