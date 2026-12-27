package org.taumc.celeritas.impl.model;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.embeddedt.embeddium.impl.model.item.ItemLayerMesher;

/**
 * The frames of an item layer's sprite, with the same opacity threshold as Forge's own item layer models.
 */
public final class SpriteLayerTexels implements ItemLayerMesher.LayerTexels {
    private final int width;
    private final int height;
    private final int[][] frames;

    public SpriteLayerTexels(TextureAtlasSprite sprite) {
        this.width = sprite.getIconWidth();
        this.height = sprite.getIconHeight();
        this.frames = new int[sprite.getFrameCount()][];
        for (int f = 0; f < this.frames.length; f++) {
            this.frames[f] = sprite.getFrameTextureData(f)[0];
        }
    }

    @Override
    public int width() {
        return this.width;
    }

    @Override
    public int height() {
        return this.height;
    }

    @Override
    public int frameCount() {
        return this.frames.length;
    }

    @Override
    public boolean isOpaque(int frame, int x, int y) {
        return (this.frames[frame][x + y * this.width] >>> 24) / 255f > 0.1f;
    }
}
