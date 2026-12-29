package org.embeddedt.embeddium.impl.render.chunk.shader;

import org.embeddedt.embeddium.impl.gl.tessellation.GlPrimitiveType;
import org.embeddedt.embeddium.impl.render.chunk.terrain.TerrainRenderPass;
import org.joml.Matrix4fc;

public interface ChunkShaderInterface {
    void setupState(TerrainRenderPass pass);
    default void restoreState() {}
    GlPrimitiveType getPrimitiveType();
    void setProjectionMatrix(Matrix4fc matrix);
    void setModelViewMatrix(Matrix4fc matrix);
    void setRegionOffset(float x, float y, float z);
    void setTextureSlot(ChunkShaderTextureSlot slot, int val);

    /**
     * @param loadTimes      {@link System#nanoTime()} at which each section of the region was first built, or 0 if
     *                       the section should not fade in
     * @param newestLoadTime the largest value in {@code loadTimes}, or any later time
     */
    default void setSectionFadeProgress(long timestamp, long[] loadTimes, long newestLoadTime) {

    }
}
