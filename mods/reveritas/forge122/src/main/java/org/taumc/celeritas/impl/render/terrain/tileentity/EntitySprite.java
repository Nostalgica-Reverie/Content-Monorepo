package org.taumc.celeritas.impl.render.terrain.tileentity;

import com.google.common.collect.Lists;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.texture.TextureUtil;
import net.minecraft.client.resources.IResource;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.MathHelper;
import org.taumc.celeritas.CeleritasVintage;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.function.Function;

final class EntitySprite extends TextureAtlasSprite {
    private static final int MOST_MIPMAPS = 16;

    private float usedWidth, usedHeight;
    private boolean loaded;

    private EntitySprite(String name) {
        super(name);
    }

    static EntitySprite add(TextureMap atlas, String name) {
        EntitySprite sprite = new EntitySprite("minecraft:entity/" + name);
        return atlas.setTextureEntry(sprite) ? sprite : null;
    }

    static EntitySprite[] addColors(TextureMap atlas, String prefix) {
        EntitySprite[] sprites = new EntitySprite[EnumDyeColor.values().length];
        for (EnumDyeColor color : EnumDyeColor.values()) {
            EntitySprite sprite = add(atlas, prefix + color.getDyeColorName());
            if (sprite == null) {
                return null;
            }
            sprites[color.getMetadata()] = sprite;
        }
        return sprites;
    }

    boolean isLoaded() {
        return this.loaded;
    }

    float u(float u) {
        return this.getMinU() + (this.getMaxU() - this.getMinU()) * u * this.usedWidth;
    }

    float v(float v) {
        return this.getMinV() + (this.getMaxV() - this.getMinV()) * v * this.usedHeight;
    }

    @Override
    public boolean hasCustomLoader(IResourceManager manager, ResourceLocation location) {
        return true;
    }

    @Override
    public boolean load(IResourceManager manager, ResourceLocation location, Function<ResourceLocation, TextureAtlasSprite> getter) {
        try (IResource resource = manager.getResource(location)) {
            BufferedImage image = TextureUtil.readBufferedImage(resource.getInputStream());
            int size = MathHelper.smallestEncompassingPowerOfTwo(Math.max(image.getWidth(), image.getHeight()));
            int[][] levels = new int[MOST_MIPMAPS][];
            levels[0] = image.getRGB(0, 0, image.getWidth(), image.getHeight(), new int[size * size], 0, size);
            this.width = this.height = size;
            this.usedWidth = (float) image.getWidth() / size;
            this.usedHeight = (float) image.getHeight() / size;
            this.setFramesTextureData(Lists.<int[][]>newArrayList(levels));
            this.loaded = true;
        } catch (IOException | RuntimeException e) {
            CeleritasVintage.logger().warn("Can't build {} into the terrain", location, e);
        }
        return !this.loaded;
    }
}
