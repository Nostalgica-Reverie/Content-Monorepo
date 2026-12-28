package creepereater.l4jaddons.compat;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

public final class GuiCompat {
   private GuiCompat() {
   }

   public static void blit(GuiGraphics graphics, RenderPipelines pipeline, ResourceLocation texture, int x, int y, float u, float v, int width, int height, int sourceWidth, int sourceHeight, int textureWidth, int textureHeight) {
      blit(graphics, pipeline, texture, x, y, u, v, width, height, sourceWidth, sourceHeight, textureWidth, textureHeight, -1);
   }

   public static void blit(GuiGraphics graphics, RenderPipelines pipeline, ResourceLocation texture, int x, int y, float u, float v, int width, int height, int sourceWidth, int sourceHeight, int textureWidth, int textureHeight, int color) {
      RenderSystem.enableBlend();
      RenderSystem.defaultBlendFunc();
      graphics.setColor(ARGB.redFloat(color), ARGB.greenFloat(color), ARGB.blueFloat(color), ARGB.alphaFloat(color));
      graphics.blit(texture, x, y, width, height, u, v, sourceWidth, sourceHeight, textureWidth, textureHeight);
      graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
   }

   // Unlike newer versions, GuiGraphics ignores the pose when it clips
   public static void enableScissor(GuiGraphics graphics, int minX, int minY, int maxX, int maxY) {
      Vector3f min = graphics.pose().last().pose().transformPosition(minX, minY, 0.0F, new Vector3f());
      Vector3f max = graphics.pose().last().pose().transformPosition(maxX, maxY, 0.0F, new Vector3f());
      graphics.enableScissor(Mth.floor(min.x), Mth.floor(min.y), Mth.ceil(max.x), Mth.ceil(max.y));
   }

   // Screen.render also draws the background, which would cover what the screen drew before it
   public static void renderWidgets(net.minecraft.client.gui.screens.Screen screen, GuiGraphics graphics, int mouseX, int mouseY, float delta) {
      for (net.minecraft.client.gui.components.Renderable renderable : screen.renderables) {
         renderable.render(graphics, mouseX, mouseY, delta);
      }
   }
}
