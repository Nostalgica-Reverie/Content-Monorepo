package creepereater.l4jaddons.compat;

import net.minecraft.util.FastColor.ARGB32;
import net.minecraft.util.Mth;

public final class ARGB {
   private ARGB() {
   }

   public static float alphaFloat(int color) {
      return ARGB32.alpha(color) / 255.0F;
   }

   public static float redFloat(int color) {
      return ARGB32.red(color) / 255.0F;
   }

   public static float greenFloat(int color) {
      return ARGB32.green(color) / 255.0F;
   }

   public static float blueFloat(int color) {
      return ARGB32.blue(color) / 255.0F;
   }

   public static int opaque(int color) {
      return ARGB32.opaque(color);
   }

   public static int colorFromFloat(float alpha, float red, float green, float blue) {
      return ARGB32.colorFromFloat(alpha, red, green, blue);
   }

   public static int scaleRGB(int color, float scale) {
      return scaleRGB(color, scale, scale, scale);
   }

   public static int scaleRGB(int color, float red, float green, float blue) {
      return ARGB32.color(ARGB32.alpha(color), scale(ARGB32.red(color), red), scale(ARGB32.green(color), green), scale(ARGB32.blue(color), blue));
   }

   public static int greyscale(int color) {
      int grey = (int)(ARGB32.red(color) * 0.3F + ARGB32.green(color) * 0.59F + ARGB32.blue(color) * 0.11F);
      return ARGB32.color(ARGB32.alpha(color), grey, grey, grey);
   }

   public static int srgbLerp(float delta, int from, int to) {
      return ARGB32.lerp(delta, from, to);
   }

   private static int scale(int channel, float scale) {
      return Mth.clamp((int)(channel * scale), 0, 255);
   }
}
