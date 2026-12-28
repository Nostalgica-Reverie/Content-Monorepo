package creepereater.l4jaddons.client.features.toasts;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import wily.factoryapi.FactoryAPI;

public final class SmoothToastShapes implements AutoCloseable {
   private static final int SCALE = 4;
   private static final int SAMPLES = 4;
   private final Minecraft minecraft = Minecraft.getInstance();
   private final Map<CapKey, Sprite> caps = new HashMap<>();
   private final Map<FullKey, Sprite> fullShapes = new HashMap<>();
   private final String pathPrefix = "dynamic/toast_shape_" + Integer.toHexString(System.identityHashCode(this)) + "/";
   private int nextId;

   public void roundRect(GuiGraphicsExtractor graphics, int x, int y, int width, int height, int radius, int color) {
      if (width <= 0 || height <= 0) {
         return;
      }

      int safeRadius = Math.max(0, Math.min(radius, Math.min(width, height) / 2));
      if (safeRadius == 0) {
         graphics.fill(x, y, x + width, y + height, color);
         return;
      }

      if (width <= safeRadius * 2) {
         Sprite sprite = this.full(width, height, safeRadius);
         this.blit(graphics, sprite, x, y, width, height, color);
         return;
      }

      this.blit(graphics, this.cap(height, safeRadius, false), x, y, safeRadius, height, color);
      graphics.fill(x + safeRadius, y, x + width - safeRadius, y + height, color);
      this.blit(graphics, this.cap(height, safeRadius, true), x + width - safeRadius, y, safeRadius, height, color);
   }

   public void capsule(GuiGraphicsExtractor graphics, int x, int y, int width, int height, int color) {
      this.roundRect(graphics, x, y, width, height, height / 2, color);
   }

   @Override
   public void close() {
      this.caps.values().forEach(sprite -> this.minecraft.getTextureManager().release(sprite.id));
      this.fullShapes.values().forEach(sprite -> this.minecraft.getTextureManager().release(sprite.id));
      this.caps.clear();
      this.fullShapes.clear();
   }

   private Sprite cap(int height, int radius, boolean right) {
      CapKey key = new CapKey(height, radius, right);
      Sprite cached = this.caps.get(key);
      if (cached != null) {
         return cached;
      }

      Sprite sprite = this.register(this.capMask(key));
      this.caps.put(key, sprite);
      return sprite;
   }

   private Sprite full(int width, int height, int radius) {
      FullKey key = new FullKey(width, height, radius);
      Sprite cached = this.fullShapes.get(key);
      if (cached != null) {
         return cached;
      }

      Sprite sprite = this.register(this.fullMask(key));
      this.fullShapes.put(key, sprite);
      return sprite;
   }

   private Sprite register(NativeImage mask) {
      Identifier id = FactoryAPI.createLocation("l4jaddons", this.pathPrefix + this.nextId++);
      //? if >=1.21.11 {
      DynamicTexture texture = new DynamicTexture(() -> "l4jaddons_toast_shape", mask);
      //?} else {
      /*DynamicTexture texture = new DynamicTexture(mask);
      *///?}
      this.minecraft.getTextureManager().register(id, texture);
      return new Sprite(id, mask.getWidth(), mask.getHeight());
   }

   private NativeImage capMask(CapKey key) {
      int radius = key.radius * SCALE;
      int height = key.height * SCALE;
      NativeImage image = new NativeImage(radius, height, false);
      int offset = key.right ? radius : 0;
      this.fill(image, radius * 2, height, radius, offset);
      return image;
   }

   private NativeImage fullMask(FullKey key) {
      int width = key.width * SCALE;
      int height = key.height * SCALE;
      NativeImage image = new NativeImage(width, height, false);
      this.fill(image, width, height, key.radius * SCALE, 0);
      return image;
   }

   private void fill(NativeImage image, int shapeWidth, int shapeHeight, int radius, int offsetX) {
      for (int y = 0; y < image.getHeight(); y++) {
         for (int x = 0; x < image.getWidth(); x++) {
            int alpha = alpha(shapeWidth, shapeHeight, radius, x + offsetX, y);
            image.setPixel(x, y, alpha << 24 | 0xFFFFFF);
         }
      }
   }

   private void blit(GuiGraphicsExtractor graphics, Sprite sprite, int x, int y, int width, int height, int color) {
      graphics.blit(RenderPipelines.GUI_TEXTURED, sprite.id, x, y, 0.0F, 0.0F, width, height, sprite.width, sprite.height, sprite.width, sprite.height, color);
   }

   private static int alpha(int width, int height, int radius, int x, int y) {
      int inside = 0;

      for (int sampleY = 0; sampleY < SAMPLES; sampleY++) {
         double py = y + (sampleY + 0.5) / SAMPLES;

         for (int sampleX = 0; sampleX < SAMPLES; sampleX++) {
            double px = x + (sampleX + 0.5) / SAMPLES;
            if (contains(width, height, radius, px, py)) {
               inside++;
            }
         }
      }

      return Math.round(255.0F * inside / (SAMPLES * SAMPLES));
   }

   private static boolean contains(int width, int height, int radius, double x, double y) {
      if (x < 0.0 || y < 0.0 || x > width || y > height) {
         return false;
      }

      double cx = clamp(x, radius, width - radius);
      double cy = clamp(y, radius, height - radius);
      double dx = x - cx;
      double dy = y - cy;
      return dx * dx + dy * dy <= radius * radius;
   }

   private static double clamp(double value, double min, double max) {
      return Math.max(min, Math.min(max, value));
   }

   private record CapKey(int height, int radius, boolean right) {
   }

   private record FullKey(int width, int height, int radius) {
   }

   private record Sprite(Identifier id, int width, int height) {
   }
}
