package creepereater.l4jaddons.client.features.sharedkeyboard;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import wily.factoryapi.FactoryAPI;

public final class SmoothIconRenderer implements AutoCloseable {
   private static final int DEFAULT_TEXTURE_SCALE = 4;
   private final Minecraft minecraft = Minecraft.getInstance();
   private final Map<Identifier, NativeImage> sources = new HashMap<>();
   private final Map<IconKey, IconSprite> sprites = new HashMap<>();
   private final int textureScale;
   private final String pathPrefix;
   private int nextId;

   public SmoothIconRenderer() {
      this(DEFAULT_TEXTURE_SCALE);
   }

   public SmoothIconRenderer(int textureScale) {
      this.textureScale = Math.max(1, textureScale);
      this.pathPrefix = "dynamic/keyboard_icon_" + this.textureScale + "_" + Integer.toHexString(System.identityHashCode(this)) + "/";
   }

   public void preload(Identifier texture) {
      this.source(texture);
   }

   public void preload(Identifier texture, int width, int height) {
      this.sprite(texture, width, height);
   }

   public void draw(GuiGraphicsExtractor graphics, Identifier texture, int x, int y, int width, int height) {
      IconSprite sprite = this.sprite(texture, width, height);
      graphics.blit(
         RenderPipelines.GUI_TEXTURED,
         sprite.id,
         x,
         y,
         0.0F,
         0.0F,
         width,
         height,
         sprite.width,
         sprite.height,
         sprite.width,
         sprite.height
      );
   }

   @Override
   public void close() {
      this.sprites.values().forEach(sprite -> this.minecraft.getTextureManager().release(sprite.id));
      this.sprites.clear();
      this.sources.values().forEach(NativeImage::close);
      this.sources.clear();
   }

   private IconSprite sprite(Identifier texture, int width, int height) {
      IconKey key = new IconKey(texture, Math.max(1, width), Math.max(1, height));
      IconSprite cached = this.sprites.get(key);
      if (cached != null) {
         return cached;
      }

      NativeImage source = this.source(texture);
      int scaledWidth = Math.max(1, key.width * this.textureScale);
      int scaledHeight = Math.max(1, key.height * this.textureScale);
      NativeImage scaled = this.scale(source, scaledWidth, scaledHeight);
      Identifier id = FactoryAPI.createLocation("l4jaddons", this.pathPrefix + this.nextId++);
      //? if >=1.21.11 {
      DynamicTexture dynamicTexture = new DynamicTexture(() -> "l4jaddons_keyboard_icon", scaled);
      //?} else {
      /*DynamicTexture dynamicTexture = new DynamicTexture(scaled);
      *///?}
      this.minecraft.getTextureManager().register(id, dynamicTexture);
      IconSprite sprite = new IconSprite(id, scaledWidth, scaledHeight);
      this.sprites.put(key, sprite);
      return sprite;
   }

   private NativeImage source(Identifier texture) {
      NativeImage cached = this.sources.get(texture);
      if (cached != null) {
         return cached;
      }

      try (InputStream stream = this.minecraft.getResourceManager().open(texture)) {
         NativeImage source = NativeImage.read(stream);
         this.sources.put(texture, source);
         return source;
      } catch (IOException ex) {
         throw new IllegalStateException("Failed to load icon: " + texture, ex);
      }
   }

   private NativeImage scale(NativeImage source, int width, int height) {
      NativeImage image = new NativeImage(width, height, false);
      double scaleX = source.getWidth() / (double)width;
      double scaleY = source.getHeight() / (double)height;

      for (int y = 0; y < height; y++) {
         double sourceY = clamp((y + 0.5) * scaleY - 0.5, 0.0, source.getHeight() - 1.0);
         int y0 = (int)Math.floor(sourceY);
         int y1 = Math.min(source.getHeight() - 1, y0 + 1);
         double fy = sourceY - y0;

         for (int x = 0; x < width; x++) {
            double sourceX = clamp((x + 0.5) * scaleX - 0.5, 0.0, source.getWidth() - 1.0);
            int x0 = (int)Math.floor(sourceX);
            int x1 = Math.min(source.getWidth() - 1, x0 + 1);
            image.setPixel(x, y, sample(source, x0, y0, x1, y1, sourceX - x0, fy));
         }
      }

      return image;
   }

   private static int sample(NativeImage image, int x0, int y0, int x1, int y1, double fx, double fy) {
      int p00 = image.getPixel(x0, y0);
      int p10 = image.getPixel(x1, y0);
      int p01 = image.getPixel(x0, y1);
      int p11 = image.getPixel(x1, y1);
      double w00 = (1.0 - fx) * (1.0 - fy);
      double w10 = fx * (1.0 - fy);
      double w01 = (1.0 - fx) * fy;
      double w11 = fx * fy;
      double a00 = alpha(p00);
      double a10 = alpha(p10);
      double a01 = alpha(p01);
      double a11 = alpha(p11);
      double alpha = a00 * w00 + a10 * w10 + a01 * w01 + a11 * w11;
      double red = red(p00) * a00 * w00 + red(p10) * a10 * w10 + red(p01) * a01 * w01 + red(p11) * a11 * w11;
      double green = green(p00) * a00 * w00 + green(p10) * a10 * w10 + green(p01) * a01 * w01 + green(p11) * a11 * w11;
      double blue = blue(p00) * a00 * w00 + blue(p10) * a10 * w10 + blue(p01) * a01 * w01 + blue(p11) * a11 * w11;

      if (alpha <= 0.0) {
         return 0;
      }
      return argb(alpha, red / alpha, green / alpha, blue / alpha);
   }

   private static double clamp(double value, double min, double max) {
      return Math.max(min, Math.min(max, value));
   }

   private static int argb(double a, double r, double g, double b) {
      return channel(a) << 24 | channel(r) << 16 | channel(g) << 8 | channel(b);
   }

   private static int channel(double value) {
      return Math.max(0, Math.min(255, (int)Math.round(value)));
   }

   private static int alpha(int pixel) {
      return pixel >>> 24 & 0xFF;
   }

   private static int red(int pixel) {
      return pixel >>> 16 & 0xFF;
   }

   private static int green(int pixel) {
      return pixel >>> 8 & 0xFF;
   }

   private static int blue(int pixel) {
      return pixel & 0xFF;
   }

   private record IconKey(Identifier texture, int width, int height) {
   }

   private record IconSprite(Identifier id, int width, int height) {
   }
}

