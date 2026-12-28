package creepereater.l4jaddons.client.features.tu1sky;

import creepereater.l4jaddons.client.config.L4JAddonsConfig;
import creepereater.l4jaddons.config.Tweak;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector4f;

public final class Tu1Sky {
   public static final float CLOUD_HEIGHT = 108.0F;
   public static final int CLOUD_DISTANCE_BLOCKS = 224;
   private static final float TWO_PI = (float)(Math.PI * 2);
   private static final float SUNRISE_SPAN = 0.4F;
   private static final float SUNRISE_RED_BASE = 0.7F;
   private static final float SUNRISE_RED_RANGE = 0.3F;
   private static final float SUNRISE_GREEN_BASE = 0.2F;
   private static final float SUNRISE_GREEN_RANGE = 0.7F;
   private static final float SUNRISE_BLUE = 0.2F;
   private static final float FAR_FOG_BLEND = 1.0F - 0.70710677F;
   private static final float NORMAL_FOG_BLEND = 1.0F - 0.75983568F;
   private static final float SHORT_FOG_BLEND = 1.0F - 0.84089642F;
   private static final float DAY_LENGTH = 24000.0F;
   private static final int DAY_FOG_COLOR = 0xFFC0D8FF;
   private static final int TU1_SKY_COLOR = 0xFFC0C0FF;
   private static final float COLD_SKY_BLEND = 0.9F;
   private static final float TEMPERATE_SKY_BLEND = 0.55F;
   private static final float HOT_SKY_BLEND = 0.2F;
   private static final float COLD_BIOME_TEMP = 0.35F;
   private static final float HOT_BIOME_TEMP = 1.0F;
   private static final int BIOME_BLEND_RADIUS = 12;
   private static final int BIOME_BLEND_STEP = 4;
   private static final float SKY_HUE = 0.62222224F;
   private static final float SKY_HUE_TEMP_SHIFT = 0.05F;
   private static final float SKY_SATURATION = 0.5F;
   private static final float SKY_SATURATION_TEMP_SHIFT = 0.1F;
   private static final float SKY_TEMPERATURE_SCALE = 3.0F;

   private Tu1Sky() {
   }

   public static boolean isOverworld(ClientLevel level) {
      return level.dimension() == Level.OVERWORLD;
   }

   public static boolean enabled(ClientLevel level) {
      return level != null && L4JAddonsConfig.isEnabled(Tweak.TU1_SKY) && isOverworld(level);
   }

   public static boolean enabled() {
      return L4JAddonsConfig.isEnabled(Tweak.TU1_SKY);
   }

   public static int skyColor(ClientLevel level, Vec3 pos, float tick) {
      int color = betaSkyColor(level, pos);
      color = ARGB.scaleRGB(color, dayBrightness(level, tick));
      float rain = level.getRainLevel(tick);
      if (rain > 0.0F) {
         color = ARGB.srgbLerp(rain * 0.75F, color, ARGB.scaleRGB(ARGB.greyscale(color), 0.6F));
      }

      float thunder = level.getThunderLevel(tick);
      if (thunder > 0.0F) {
         color = ARGB.srgbLerp(thunder * 0.75F, color, ARGB.scaleRGB(ARGB.greyscale(color), 0.2F));
      }

      return color;
   }

   private static int betaSkyColor(ClientLevel level, Vec3 pos) {
      int x = Mth.floor(pos.x);
      int y = Mth.floor(pos.y);
      int z = Mth.floor(pos.z);
      BlockPos.MutableBlockPos samplePos = new BlockPos.MutableBlockPos();
      float red = 0.0F;
      float green = 0.0F;
      float blue = 0.0F;
      float temp = 0.0F;
      float rawTemp = 0.0F;
      int samples = 0;

      for (int offsetX = -BIOME_BLEND_RADIUS; offsetX <= BIOME_BLEND_RADIUS; offsetX += BIOME_BLEND_STEP) {
         for (int offsetZ = -BIOME_BLEND_RADIUS; offsetZ <= BIOME_BLEND_RADIUS; offsetZ += BIOME_BLEND_STEP) {
            float sampleRawTemp = rawBiomeTemp(level, samplePos.set(x + offsetX, y, z + offsetZ));
            float sampleTemp = betaSkyTemp(sampleRawTemp);
            int color = betaSkyColor(sampleTemp);
            red += ARGB.redFloat(color);
            green += ARGB.greenFloat(color);
            blue += ARGB.blueFloat(color);
            temp += sampleTemp;
            rawTemp += sampleRawTemp;
            samples++;
         }
      }

      int color = ARGB.colorFromFloat(1.0F, red / samples, green / samples, blue / samples);
      return ARGB.srgbLerp(skyTintBlend(rawTemp / samples, temp / samples), color, TU1_SKY_COLOR);
   }

   private static float rawBiomeTemp(ClientLevel level, BlockPos pos) {
      return level.getBiome(pos).value().getBaseTemperature();
   }

   private static float betaSkyTemp(float temp) {
      return Mth.clamp(temp / SKY_TEMPERATURE_SCALE, -1.0F, 1.0F);
   }

   private static int betaSkyColor(float temp) {
      return ARGB.opaque(Mth.hsvToRgb(SKY_HUE - temp * SKY_HUE_TEMP_SHIFT, SKY_SATURATION + temp * SKY_SATURATION_TEMP_SHIFT, 1.0F));
   }

   private static float skyTintBlend(float rawTemp, float betaTemp) {
      if (rawTemp <= COLD_BIOME_TEMP) {
         return COLD_SKY_BLEND;
      }

      if (rawTemp >= HOT_BIOME_TEMP) {
         return HOT_SKY_BLEND;
      }

      float t = (rawTemp - COLD_BIOME_TEMP) / (HOT_BIOME_TEMP - COLD_BIOME_TEMP);
      float blend = Mth.lerp(t, COLD_SKY_BLEND, TEMPERATE_SKY_BLEND);
      return Mth.clamp(blend - Math.max(0.0F, betaTemp) * 0.1F, HOT_SKY_BLEND, COLD_SKY_BLEND);
   }

   public static int cloudColor(ClientLevel level, float tick) {
      int color = -1;
      float rain = level.getRainLevel(tick);
      if (rain > 0.0F) {
         color = ARGB.srgbLerp(rain * 0.95F, color, ARGB.scaleRGB(ARGB.greyscale(color), 0.6F));
      }

      float day = dayBrightness(level, tick);
      color = ARGB.scaleRGB(color, day * 0.9F + 0.1F, day * 0.9F + 0.1F, day * 0.85F + 0.15F);
      float thunder = level.getThunderLevel(tick);
      if (thunder > 0.0F) {
         color = ARGB.srgbLerp(thunder * 0.95F, color, ARGB.scaleRGB(ARGB.greyscale(color), 0.2F));
      }

      return color;
   }

   public static float starBrightness(ClientLevel level, float tick) {
      float value = 1.0F - (Mth.cos(timeOfDay(level, tick) * TWO_PI) * 2.0F + 0.75F);
      value = Mth.clamp(value, 0.0F, 1.0F);
      return value * value * 0.5F;
   }

   public static int sunriseColor(ClientLevel level, float tick) {
      return sunriseColor(timeOfDay(level, tick));
   }

   public static int sunriseColor(float angle) {
      float value = Mth.cos(angle * TWO_PI);
      if (value < -SUNRISE_SPAN || value > SUNRISE_SPAN) {
         return 0;
      }

      float t = value / SUNRISE_SPAN * 0.5F + 0.5F;
      float alpha = 1.0F - (1.0F - Mth.sin(t * (float)Math.PI)) * 0.99F;
      alpha *= alpha;
      float red = t * SUNRISE_RED_RANGE + SUNRISE_RED_BASE;
      float green = t * t * SUNRISE_GREEN_RANGE + SUNRISE_GREEN_BASE;
      float blue = SUNRISE_BLUE;
      return ARGB.colorFromFloat(alpha, red, green, blue);
   }

   public static Vector4f fogColor(ClientLevel level, Camera camera, FogType fogType, int renderDistance, float tick) {
      if (fogType == FogType.WATER) {
         return new Vector4f(0.02F, 0.02F, 0.2F, 1.0F);
      }

      if (fogType == FogType.LAVA) {
         return new Vector4f(0.6F, 0.1F, 0.0F, 1.0F);
      }

      Vec3 cameraPos = camera.position();
      int color = lerpColor(skyBlend(renderDistance), baseFogColor(level, tick), skyColor(level, cameraPos, tick));
      float rain = level.getRainLevel(tick);
      if (rain > 0.0F) {
         color = ARGB.scaleRGB(color, 1.0F - rain * 0.5F, 1.0F - rain * 0.5F, 1.0F - rain * 0.4F);
      }

      float thunder = level.getThunderLevel(tick);
      if (thunder > 0.0F) {
         color = ARGB.scaleRGB(color, 1.0F - thunder * 0.5F);
      }

      return new Vector4f(ARGB.redFloat(color), ARGB.greenFloat(color), ARGB.blueFloat(color), 1.0F);
   }

   private static float skyBlend(int renderDistance) {
      if (renderDistance >= 16) {
         return FAR_FOG_BLEND;
      }

      if (renderDistance >= 12) {
         return NORMAL_FOG_BLEND;
      }

      return renderDistance >= 8 ? SHORT_FOG_BLEND : 0.0F;
   }

   private static int baseFogColor(ClientLevel level, float tick) {
      float day = dayBrightness(level, tick);
      int baseColor = ARGB.srgbLerp(0.8F, DAY_FOG_COLOR, TU1_SKY_COLOR);
      return ARGB.colorFromFloat(
         1.0F,
         ARGB.redFloat(baseColor) * (day * 0.94F + 0.06F),
         ARGB.greenFloat(baseColor) * (day * 0.94F + 0.06F),
         ARGB.blueFloat(baseColor) * (day * 0.91F + 0.09F)
      );
   }

   public static float dayBrightness(ClientLevel level, float tick) {
      return Mth.clamp(Mth.cos(timeOfDay(level, tick) * TWO_PI) * 2.0F + 0.5F, 0.0F, 1.0F);
   }

   private static float timeOfDay(ClientLevel level, float tick) {
      float time = rawTime(level, tick);
      float base = time;
      time = 1.0F - (Mth.cos(time * (float)Math.PI) + 1.0F) / 2.0F;
      return base + (time - base) / 3.0F;
   }

   private static float rawTime(ClientLevel level, float tick) {
      float time = ((level.getOverworldClockTime() % (long)DAY_LENGTH) + tick) / DAY_LENGTH - 0.25F;
      if (time < 0.0F) {
         time++;
      }

      if (time > 1.0F) {
         time--;
      }

      return time;
   }

   private static int lerpColor(float delta, int from, int to) {
      return ARGB.colorFromFloat(
         Mth.lerp(delta, ARGB.alphaFloat(from), ARGB.alphaFloat(to)),
         Mth.lerp(delta, ARGB.redFloat(from), ARGB.redFloat(to)),
         Mth.lerp(delta, ARGB.greenFloat(from), ARGB.greenFloat(to)),
         Mth.lerp(delta, ARGB.blueFloat(from), ARGB.blueFloat(to))
      );
   }
}
